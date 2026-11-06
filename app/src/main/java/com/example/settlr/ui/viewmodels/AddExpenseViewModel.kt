package com.example.settlr.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.settlr.data.model.DEFAULT_EXPENSE_CATEGORY
import com.example.settlr.data.model.EXPENSE_CATEGORIES
import com.example.settlr.data.model.ExpenseShare
import com.example.settlr.data.model.ExpenseSplitCalculator
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.MAX_EXPENSE_CENTS
import com.example.settlr.data.model.MAX_EXPENSE_TITLE_LENGTH
import com.example.settlr.data.model.NewExpense
import com.example.settlr.data.model.SplitError
import com.example.settlr.data.model.SplitInput
import com.example.settlr.data.model.SplitMethod
import com.example.settlr.data.model.SplitResult
import com.example.settlr.data.model.formatMoney
import com.example.settlr.data.model.parseAmountToCents
import com.example.settlr.data.model.parseDecimalInput
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.repository.ExpenseRepository
import com.example.settlr.data.repository.GroupRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal

/** A group member in the split section, with the raw text typed for each split method. */
data class ParticipantInput(
    val userId: String,
    val name: String,
    val initials: String,
    val isSelected: Boolean = true,
    val exactAmount: String = "",
    val percent: String = "",
    val weight: String = "1"
)

data class AddExpenseUiState(
    val group: GroupDashboardState? = null,
    val isLoadingMembers: Boolean = false,
    val title: String = "",
    val amountText: String = "",
    val description: String = "",
    val category: String = DEFAULT_EXPENSE_CATEGORY,
    val payerId: String? = null,
    val splitMethod: SplitMethod = SplitMethod.EQUAL,
    val participants: List<ParticipantInput> = emptyList(),
    /** Computed shares for the current input; empty while the amount or split is invalid. */
    val preview: List<ExpenseShare> = emptyList(),
    val amountError: String? = null,
    val splitError: String? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    /** One-shot event: the expense was saved. Reset with [AddExpenseViewModel.consumeSaved]. */
    val isSaved: Boolean = false
) {
    val canSubmit: Boolean
        get() = !isSaving && group != null && payerId != null && title.isNotBlank() &&
            title.trim().length <= MAX_EXPENSE_TITLE_LENGTH && preview.isNotEmpty() &&
            amountError == null && splitError == null
}

/**
 * Form logic for registering an expense in a group: who paid, how much and how it is split
 * (equally, exact amounts, percentages or weights). Shows a live split preview and saves via [ExpenseRepository].
 */
class AddExpenseViewModel(
    private val groupRepository: GroupRepository = GroupRepository(),
    private val expenseRepository: ExpenseRepository = ExpenseRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddExpenseUiState())
    val uiState: StateFlow<AddExpenseUiState> = _uiState.asStateFlow()

    private var membersJob: Job? = null

    /** Opens a fresh form for [group] and loads its members. */
    fun start(group: GroupDashboardState) {
        membersJob?.cancel()
        _uiState.value = AddExpenseUiState(group = group, isLoadingMembers = true)
        membersJob = viewModelScope.launch {
            groupRepository.getGroupMembersDetailed(group.id).fold(
                onSuccess = { members ->
                    val currentUserId = SessionManager.currentUserId
                    val participants = members.map { ParticipantInput(it.userId, it.name, it.initials) }
                    val payer = participants.firstOrNull { it.userId == currentUserId } ?: participants.firstOrNull()
                    updateForm { it.copy(isLoadingMembers = false, participants = participants, payerId = payer?.userId) }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoadingMembers = false,
                            errorMessage = error.message ?: "Nie udało się pobrać uczestników grupy"
                        )
                    }
                }
            )
        }
    }

    fun onTitleChange(value: String) = updateForm { it.copy(title = value) }

    fun onAmountChange(value: String) = updateForm { it.copy(amountText = value) }

    fun onDescriptionChange(value: String) = updateForm { it.copy(description = value) }

    fun onCategorySelected(category: String) {
        if (category in EXPENSE_CATEGORIES) updateForm { it.copy(category = category) }
    }

    fun onPayerSelected(userId: String) {
        if (_uiState.value.participants.any { it.userId == userId }) updateForm { it.copy(payerId = userId) }
    }

    fun onSplitMethodSelected(method: SplitMethod) = updateForm { it.copy(splitMethod = method) }

    fun onParticipantToggled(userId: String) = updateParticipant(userId) { it.copy(isSelected = !it.isSelected) }

    fun onExactAmountChange(userId: String, value: String) = updateParticipant(userId) { it.copy(exactAmount = value) }

    fun onPercentChange(userId: String, value: String) = updateParticipant(userId) { it.copy(percent = value) }

    fun onWeightChange(userId: String, value: String) = updateParticipant(userId) { it.copy(weight = value) }

    fun submit() {
        val state = _uiState.value
        if (state.isSaving) return

        val group = state.group
        val title = state.title.trim()
        val amountCents = parseAmountToCents(state.amountText)
        val validationError = when {
            group == null || state.isLoadingMembers -> "Nie wybrano grupy"
            title.isBlank() -> "Podaj nazwę wydatku"
            title.length > MAX_EXPENSE_TITLE_LENGTH -> "Nazwa wydatku może mieć maksymalnie $MAX_EXPENSE_TITLE_LENGTH znaków"
            amountCents == null || amountCents <= 0 -> "Podaj kwotę większą od zera"
            state.amountError != null -> state.amountError
            state.payerId == null -> "Wybierz, kto zapłacił"
            state.splitError != null -> state.splitError
            state.preview.isEmpty() -> "Wybierz co najmniej jedną osobę do podziału"
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(errorMessage = validationError) }
            return
        }

        val expense = NewExpense(
            groupId = group!!.id,
            title = title,
            description = state.description.trim(),
            amountCents = amountCents!!,
            currency = group.currency,
            paidBy = state.payerId!!,
            category = state.category,
            splitMethod = state.splitMethod,
            shares = state.preview
        )

        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            expenseRepository.createExpense(expense).fold(
                onSuccess = { _uiState.update { it.copy(isSaving = false, isSaved = true) } },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = "Nie udało się zapisać wydatku: ${error.message ?: "nieznany błąd"}"
                        )
                    }
                }
            )
        }
    }

    fun consumeSaved() = _uiState.update { it.copy(isSaved = false) }

    fun clearError() = _uiState.update { it.copy(errorMessage = null) }

    private fun updateParticipant(userId: String, change: (ParticipantInput) -> ParticipantInput) = updateForm { state ->
        state.copy(participants = state.participants.map { if (it.userId == userId) change(it) else it })
    }

    /** Applies a form change and recomputes amount validation and the split preview. */
    private fun updateForm(change: (AddExpenseUiState) -> AddExpenseUiState) {
        _uiState.update { recompute(change(it)) }
    }

    private fun recompute(state: AddExpenseUiState): AddExpenseUiState {
        val cents = parseAmountToCents(state.amountText)
        val amountError = when {
            state.amountText.isBlank() -> null
            cents == null -> "Podaj poprawną kwotę"
            cents > MAX_EXPENSE_CENTS -> "Kwota jest zbyt duża"
            else -> null
        }
        if (cents == null || cents <= 0 || amountError != null) {
            return state.copy(amountError = amountError, splitError = null, preview = emptyList())
        }

        val selected = state.participants.filter { it.isSelected }
        val input = when (state.splitMethod) {
            SplitMethod.EQUAL -> SplitInput.Equal(selected.map { it.userId })
            SplitMethod.EXACT -> SplitInput.Exact(
                parseEach(selected, { it.exactAmount }, ::parseAmountToCents, 0L) { "Nieprawidłowa kwota dla: ${it.name}" }
                    .getOrElse { return state.withSplitError(it.message) }
            )
            SplitMethod.PERCENT -> SplitInput.Percent(
                parseEach(selected, { it.percent }, { parseDecimalInput(it, 2) }, BigDecimal.ZERO) { "Nieprawidłowy procent dla: ${it.name}" }
                    .getOrElse { return state.withSplitError(it.message) }
            )
            SplitMethod.SHARES -> SplitInput.Shares(
                parseEach(selected, { it.weight }, { parseDecimalInput(it, 2) }, BigDecimal.ZERO) { "Nieprawidłowa waga dla: ${it.name}" }
                    .getOrElse { return state.withSplitError(it.message) }
            )
        }

        return when (val result = ExpenseSplitCalculator.split(cents, input)) {
            is SplitResult.Success -> state.copy(amountError = null, splitError = null, preview = result.shares)
            is SplitResult.Failure -> state.withSplitError(describe(result.error, state.group?.currency ?: "PLN"))
        }
    }

    private fun AddExpenseUiState.withSplitError(message: String?) =
        copy(amountError = null, splitError = message, preview = emptyList())

    /** Parses each participant's text; blank means [blankValue]. Fails on the first unparsable entry. */
    private fun <T> parseEach(
        participants: List<ParticipantInput>,
        text: (ParticipantInput) -> String,
        parse: (String) -> T?,
        blankValue: T,
        errorFor: (ParticipantInput) -> String
    ): Result<Map<String, T>> {
        val values = LinkedHashMap<String, T>()
        for (participant in participants) {
            val raw = text(participant)
            values[participant.userId] = if (raw.isBlank()) {
                blankValue
            } else {
                parse(raw) ?: return Result.failure(IllegalArgumentException(errorFor(participant)))
            }
        }
        return Result.success(values)
    }

    private fun describe(error: SplitError, currency: String): String = when (error) {
        SplitError.NoParticipants -> "Wybierz co najmniej jedną osobę do podziału"
        SplitError.ZeroTotalWeight -> "Suma wag musi być większa od zera"
        is SplitError.ExactSumMismatch ->
            "Suma kwot (${formatMoney(error.actualCents, currency)}) różni się od kwoty wydatku (${formatMoney(error.expectedCents, currency)})"
        is SplitError.PercentSumNot100 ->
            "Procenty sumują się do ${error.actual.stripTrailingZeros().toPlainString().replace('.', ',')}%, a powinny do 100%"
        SplitError.InvalidTotal -> "Podaj kwotę większą od zera"
        is SplitError.DuplicateParticipant, is SplitError.NegativeValue -> "Nieprawidłowy podział wydatku"
    }
}
