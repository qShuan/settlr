package com.example.settlr.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.settlr.data.model.currentEpochDay
import com.example.settlr.data.model.epochDayOfIsoDate
import com.example.settlr.data.model.isoDateOfEpochDay
import com.example.settlr.data.model.DEFAULT_EXPENSE_CATEGORY
import com.example.settlr.data.model.EXPENSE_CATEGORIES
import com.example.settlr.data.model.ExpenseItem
import com.example.settlr.data.model.ExpenseShare
import com.example.settlr.data.model.ExpenseSplitCalculator
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.GroupSplitRule
import com.example.settlr.data.model.MAX_EXPENSE_CENTS
import com.example.settlr.data.model.MAX_EXPENSE_TITLE_LENGTH
import com.example.settlr.data.model.NewExpense
import com.example.settlr.data.model.PayerShare
import com.example.settlr.data.model.SplitError
import com.example.settlr.data.model.SplitInput
import com.example.settlr.data.model.SplitMethod
import com.example.settlr.data.model.SplitResult
import com.example.settlr.data.model.GroupExpenseItem
import com.example.settlr.data.model.centsToDecimal
import com.example.settlr.data.model.formatMoney
import com.example.settlr.data.model.parseAmountToCents
import com.example.settlr.data.model.parseDecimalInput
import com.example.settlr.data.model.parseSignedAmountToCents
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

/** A group member in the payer and split sections, with the raw text typed for each rule. */
data class ParticipantInput(
    val userId: String,
    val name: String,
    val initials: String,
    val isSelected: Boolean = true,
    val exactAmount: String = "",
    val percent: String = "",
    val weight: String = "1",
    val adjustment: String = "",
    /** Several-payers mode: whether this person paid part of the expense, and how much. */
    val isPayer: Boolean = false,
    val paidAmount: String = ""
)

/** A receipt position typed in the itemized split. [key] identifies it across edits. */
data class ItemInput(
    val key: Int,
    val name: String = "",
    val amountText: String = "",
    val userIds: Set<String> = emptySet()
)

data class AddExpenseUiState(
    val group: GroupDashboardState? = null,
    val isLoadingMembers: Boolean = false,
    val title: String = "",
    val amountText: String = "",
    val description: String = "",
    val category: String = DEFAULT_EXPENSE_CATEGORY,
    /** Single payer; in several-payers mode see [ParticipantInput.isPayer]. */
    val payerId: String? = null,
    val isMultiPayer: Boolean = false,
    val splitMethod: SplitMethod = SplitMethod.EQUAL,
    val participants: List<ParticipantInput> = emptyList(),
    val items: List<ItemInput> = emptyList(),
    /** Computed shares for the current input; empty while the amount or split is invalid. */
    val preview: List<ExpenseShare> = emptyList(),
    /** Several-payers mode: validated payments; empty while invalid. */
    val payerPreview: List<PayerShare> = emptyList(),
    val amountError: String? = null,
    val payerError: String? = null,
    val splitError: String? = null,
    /** The group's stored default split, kept when it pre-filled this form. */
    val groupRule: GroupSplitRule? = null,
    val saveAsGroupDefault: Boolean = false,
    val isSaving: Boolean = false,
    /** Id of the expense being edited; null when adding a new one. */
    val editingExpenseId: String? = null,
    /** Day the expense happened (epoch day, device time zone); today unless the user picks another. */
    val expenseEpochDay: Long = currentEpochDay(),
    /** Edit mode: the expense's stored day, so an unchanged date is not sent again. */
    val originalExpenseEpochDay: Long? = null,
    /** Edit mode: lasting notice about people who left the group since the expense was added. */
    val editWarning: String? = null,
    /** Edit mode: someone who paid left the group, so the expense can only be deleted, not changed. */
    val isEditBlocked: Boolean = false,
    val errorMessage: String? = null,
    /** One-shot event: the expense was saved. Reset with [AddExpenseViewModel.consumeSaved]. */
    val isSaved: Boolean = false
) {
    val canSaveAsGroupDefault: Boolean
        get() = splitMethod.canBeGroupDefault

    /** The split still matches the group's default: same method, members and per-person values. */
    val groupDefaultApplied: Boolean
        get() {
            val rule = groupRule ?: return false
            if (splitMethod != rule.method) return false
            val selected = participants.filter { it.isSelected }
            if (selected.map { it.userId }.toSet() != rule.values.keys.intersect(participants.map { it.userId }.toSet())) return false
            val input: (ParticipantInput) -> String = when (rule.method) {
                SplitMethod.PERCENT -> { p -> p.percent }
                SplitMethod.SHARES -> { p -> p.weight }
                else -> return true
            }
            return selected.all { parseDecimalInput(input(it), 2)?.compareTo(rule.values.getValue(it.userId)) == 0 }
        }

    val canSubmit: Boolean
        get() = !isSaving && !isEditBlocked && group != null && payerId != null && title.isNotBlank() &&
            title.trim().length <= MAX_EXPENSE_TITLE_LENGTH && preview.isNotEmpty() &&
            amountError == null && splitError == null && payerError == null &&
            (!isMultiPayer || payerPreview.isNotEmpty())
}

/**
 * Form logic for registering an expense in a group: who paid (one person or several), how much and how it
 * is split (equally, exact amounts, percentages, weights, equal split with corrections or receipt items).
 * Pre-fills the group's default split and can store the current one as the new default.
 */
class AddExpenseViewModel(
    private val groupRepository: GroupRepository = GroupRepository(),
    private val expenseRepository: ExpenseRepository = ExpenseRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddExpenseUiState())
    val uiState: StateFlow<AddExpenseUiState> = _uiState.asStateFlow()

    private var membersJob: Job? = null
    private var nextItemKey = 1

    /** Opens a fresh form for [group], loads its members and applies the group's default split. */
    fun start(group: GroupDashboardState, excludedMemberIds: Set<String> = emptySet()) {
        membersJob?.cancel()
        nextItemKey = 1
        _uiState.value = AddExpenseUiState(group = group, isLoadingMembers = true)
        membersJob = viewModelScope.launch {
            val members = groupRepository.getGroupMembersDetailed(group.id).getOrElse { error ->
                _uiState.update {
                    it.copy(isLoadingMembers = false, errorMessage = error.message ?: "Nie udało się pobrać uczestników grupy")
                }
                return@launch
            }
            val currentUserId = SessionManager.currentUserId
            val participants = members.map {
                ParticipantInput(
                    userId = it.userId,
                    name = it.name,
                    initials = it.initials,
                    isSelected = it.userId !in excludedMemberIds
                )
            }
            val payer = participants.firstOrNull { it.userId == currentUserId } ?: participants.firstOrNull()
            // A missing or unreadable default rule must not block adding the expense
            val rule = expenseRepository.getGroupSplitRule(group.id).getOrNull()
            updateForm { state ->
                state.copy(isLoadingMembers = false, participants = participants, payerId = payer?.userId)
                    .withGroupRule(rule)
            }
        }
    }

    /** Opens the form pre-filled with [expense] of [group]; saving replaces that expense. */
    fun startEdit(group: GroupDashboardState, expense: GroupExpenseItem) {
        membersJob?.cancel()
        nextItemKey = 1
        _uiState.value = AddExpenseUiState(group = group, isLoadingMembers = true, editingExpenseId = expense.id)
        membersJob = viewModelScope.launch {
            val members = groupRepository.getGroupMembersDetailed(group.id).getOrElse { error ->
                _uiState.update {
                    it.copy(isLoadingMembers = false, errorMessage = error.message ?: "Nie udało się pobrać uczestników grupy")
                }
                return@launch
            }
            val shares = expense.shares.associateBy { it.userId }
            val paid = expense.payers.associate { it.userId to it.amountCents }
            val isMultiPayer = paid.size > 1
            val participants = members.map { member ->
                val share = shares[member.userId]
                ParticipantInput(
                    userId = member.userId,
                    name = member.name,
                    initials = member.initials,
                    isSelected = share != null,
                    exactAmount = share?.amountCents?.let(::centsToInput).orEmpty(),
                    percent = share?.sharePercent?.toInput().orEmpty(),
                    weight = share?.shareWeight?.toInput() ?: "1",
                    adjustment = share?.shareAdjustmentCents?.let(::centsToInput).orEmpty(),
                    isPayer = isMultiPayer && member.userId in paid,
                    paidAmount = if (isMultiPayer) paid[member.userId]?.let(::centsToInput).orEmpty() else ""
                )
            }
            val items = expense.receiptItems.map { item ->
                ItemInput(
                    key = nextItemKey++,
                    name = item.name,
                    amountText = centsToInput(item.amountCents),
                    userIds = item.userIds.toSet()
                )
            }
            val memberIds = members.mapTo(HashSet()) { it.userId }
            val formerPayers = (paid.keys + listOfNotNull(expense.paidById)).any { it !in memberIds }
            val formerSplitMembers = expense.shares.any { it.userId !in memberIds }
            val expenseDay = epochDayOfIsoDate(expense.expenseDate ?: expense.createdAt) ?: currentEpochDay()
            updateForm { state ->
                state.copy(
                    isLoadingMembers = false,
                    expenseEpochDay = expenseDay,
                    originalExpenseEpochDay = expenseDay,
                    title = expense.title,
                    amountText = centsToInput(expense.amountCents),
                    description = expense.description,
                    category = expense.category.takeIf { it in EXPENSE_CATEGORIES } ?: DEFAULT_EXPENSE_CATEGORY,
                    // Never hand the payment over to someone else silently
                    payerId = expense.paidById?.takeIf { it in memberIds },
                    isMultiPayer = isMultiPayer,
                    splitMethod = expense.splitMethod ?: SplitMethod.EXACT,
                    participants = participants,
                    items = items,
                    isEditBlocked = formerPayers,
                    editWarning = when {
                        formerPayers ->
                            "Osoba, która zapłaciła za ten wydatek, opuściła grupę. Nie można go edytować – możesz go tylko usunąć."
                        formerSplitMembers ->
                            "Wydatek obejmuje osoby, które opuściły grupę – zapisanie zmian usunie je z podziału."
                        else -> null
                    }
                )
            }
        }
    }

    fun onTitleChange(value: String) = updateForm { it.copy(title = value) }

    fun onAmountChange(value: String) = updateForm { it.copy(amountText = value) }

    fun onDescriptionChange(value: String) = updateForm { it.copy(description = value) }

    /** Sets the day the expense happened; future days are ignored (the picker doesn't offer them). */
    fun onExpenseDateChange(epochDay: Long) {
        if (epochDay > currentEpochDay()) return
        updateForm { it.copy(expenseEpochDay = epochDay) }
    }

    fun onCategorySelected(category: String) {
        if (category in EXPENSE_CATEGORIES) updateForm { it.copy(category = category) }
    }

    fun onPayerSelected(userId: String) {
        if (_uiState.value.participants.any { it.userId == userId }) updateForm { it.copy(payerId = userId) }
    }

    /** Switches between one payer and several payers; several starts with the current payer only. */
    fun onMultiplePayersToggled() = updateForm { state ->
        if (state.isMultiPayer) {
            state.copy(isMultiPayer = false)
        } else {
            state.copy(
                isMultiPayer = true,
                participants = state.participants.map { it.copy(isPayer = it.userId == state.payerId, paidAmount = "") }
            )
        }
    }

    fun onPayerToggled(userId: String) = updateParticipant(userId) { it.copy(isPayer = !it.isPayer) }

    fun onPayerAmountChange(userId: String, value: String) = updateParticipant(userId) { it.copy(paidAmount = value) }

    fun onSplitMethodSelected(method: SplitMethod) = updateForm { state ->
        val items = if (method == SplitMethod.ITEMIZED && state.items.isEmpty()) listOf(newItem(state)) else state.items
        state.copy(
            splitMethod = method,
            items = items,
            saveAsGroupDefault = state.saveAsGroupDefault && method.canBeGroupDefault
        )
    }

    fun onParticipantToggled(userId: String) = updateParticipant(userId) { it.copy(isSelected = !it.isSelected) }

    fun onExactAmountChange(userId: String, value: String) = updateParticipant(userId) { it.copy(exactAmount = value) }

    fun onPercentChange(userId: String, value: String) = updateParticipant(userId) { it.copy(percent = value) }

    fun onWeightChange(userId: String, value: String) = updateParticipant(userId) { it.copy(weight = value) }

    fun onAdjustmentChange(userId: String, value: String) = updateParticipant(userId) { it.copy(adjustment = value) }

    fun onItemAdded() = updateForm { it.copy(items = it.items + newItem(it)) }

    fun onItemRemoved(key: Int) = updateForm { state -> state.copy(items = state.items.filterNot { it.key == key }) }

    fun onItemNameChange(key: Int, value: String) = updateItem(key) { it.copy(name = value) }

    fun onItemAmountChange(key: Int, value: String) = updateItem(key) { it.copy(amountText = value) }

    fun onItemParticipantToggled(key: Int, userId: String) = updateItem(key) {
        it.copy(userIds = if (userId in it.userIds) it.userIds - userId else it.userIds + userId)
    }

    fun onSaveAsGroupDefaultToggled() {
        if (_uiState.value.canSaveAsGroupDefault) {
            _uiState.update { it.copy(saveAsGroupDefault = !it.saveAsGroupDefault) }
        }
    }

    fun submit() {
        val state = _uiState.value
        if (state.isSaving) return

        val group = state.group
        val title = state.title.trim()
        val amountCents = parseAmountToCents(state.amountText)
        val validationError = when {
            group == null || state.isLoadingMembers -> "Nie wybrano grupy"
            state.isEditBlocked -> state.editWarning
            title.isBlank() -> "Podaj nazwę wydatku"
            title.length > MAX_EXPENSE_TITLE_LENGTH -> "Nazwa wydatku może mieć maksymalnie $MAX_EXPENSE_TITLE_LENGTH znaków"
            amountCents == null || amountCents <= 0 -> "Podaj kwotę większą od zera"
            state.amountError != null -> state.amountError
            state.payerId == null -> "Wybierz, kto zapłacił"
            state.payerError != null -> state.payerError
            state.isMultiPayer && state.payerPreview.isEmpty() -> "Wybierz co najmniej jedną osobę, która zapłaciła"
            state.splitError != null -> state.splitError
            state.preview.isEmpty() -> "Wybierz co najmniej jedną osobę do podziału"
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(errorMessage = validationError) }
            return
        }

        val payers = if (state.isMultiPayer) state.payerPreview else emptyList()
        val expense = NewExpense(
            groupId = group!!.id,
            title = title,
            description = state.description.trim(),
            amountCents = amountCents!!,
            currency = group.currency,
            paidBy = payers.maxByOrNull { it.amountCents }?.userId ?: state.payerId!!,
            category = state.category,
            splitMethod = state.splitMethod,
            shares = state.preview,
            payers = payers,
            items = if (state.splitMethod == SplitMethod.ITEMIZED) parseItems(state).getOrNull().orEmpty() else emptyList(),
            // Only a date that differs from the default (today / the stored one) is sent
            expenseDate = isoDateOfEpochDay(state.expenseEpochDay)
                .takeIf { state.expenseEpochDay != (state.originalExpenseEpochDay ?: currentEpochDay()) }
        )
        val ruleToSave = if (state.saveAsGroupDefault) state.toGroupRule() else null

        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        val editingId = state.editingExpenseId
        viewModelScope.launch {
            val saved = if (editingId != null) {
                expenseRepository.updateExpense(editingId, expense)
            } else {
                expenseRepository.createExpense(expense).map { }
            }
            saved.fold(
                onSuccess = {
                    val ruleError = ruleToSave?.let { expenseRepository.saveGroupSplitRule(it).exceptionOrNull() }
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            isSaved = true,
                            errorMessage = ruleError?.let { error ->
                                "Wydatek zapisany, ale nie udało się zapisać domyślnego podziału: ${error.message ?: "nieznany błąd"}"
                            }
                        )
                    }
                },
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

    // ---------- state helpers ----------

    private fun newItem(state: AddExpenseUiState) = ItemInput(
        key = nextItemKey++,
        userIds = state.participants.filter { it.isSelected }.map { it.userId }.toSet()
    )

    private fun updateParticipant(userId: String, change: (ParticipantInput) -> ParticipantInput) = updateForm { state ->
        state.copy(participants = state.participants.map { if (it.userId == userId) change(it) else it })
    }

    private fun updateItem(key: Int, change: (ItemInput) -> ItemInput) = updateForm { state ->
        state.copy(items = state.items.map { if (it.key == key) change(it) else it })
    }

    /** Applies a form change and recomputes amount validation, payments and the split preview. */
    private fun updateForm(change: (AddExpenseUiState) -> AddExpenseUiState) {
        _uiState.update { recompute(change(it)) }
    }

    /** Pre-fills method and per-person values from the group's default; ignored when it covers no current member. */
    private fun AddExpenseUiState.withGroupRule(rule: GroupSplitRule?): AddExpenseUiState {
        if (rule == null || participants.none { it.userId in rule.values }) return this
        return copy(
            splitMethod = rule.method,
            groupRule = rule,
            participants = participants.map { person ->
                val value = rule.values[person.userId]
                when (rule.method) {
                    SplitMethod.PERCENT -> person.copy(isSelected = value != null, percent = value?.toInput() ?: person.percent)
                    SplitMethod.SHARES -> person.copy(isSelected = value != null, weight = value?.toInput() ?: person.weight)
                    else -> person.copy(isSelected = value != null)
                }
            }
        )
    }

    private fun AddExpenseUiState.toGroupRule(): GroupSplitRule? {
        val group = group ?: return null
        val values = when (splitMethod) {
            SplitMethod.EQUAL -> preview.associate { it.userId to BigDecimal.ONE }
            SplitMethod.PERCENT -> preview.associate { it.userId to (it.percent ?: return null) }
            SplitMethod.SHARES -> preview.associate { it.userId to (it.weight ?: return null) }
            else -> return null
        }
        return GroupSplitRule(group.id, splitMethod, values)
    }

    private fun BigDecimal.toInput(): String = stripTrailingZeros().toPlainString().replace('.', ',')

    private fun centsToInput(cents: Long): String = centsToDecimal(cents).toPlainString().replace('.', ',')

    // ---------- recomputation ----------

    private fun recompute(state: AddExpenseUiState): AddExpenseUiState {
        val cents = parseAmountToCents(state.amountText)
        val amountError = when {
            state.amountText.isBlank() -> null
            cents == null -> "Podaj poprawną kwotę"
            cents > MAX_EXPENSE_CENTS -> "Kwota jest zbyt duża"
            else -> null
        }
        if (cents == null || cents <= 0 || amountError != null) {
            return state.copy(
                amountError = amountError, splitError = null, preview = emptyList(),
                payerError = null, payerPreview = emptyList()
            )
        }
        val currency = state.group?.currency ?: "PLN"
        return state.copy(amountError = null).withPayers(cents, currency).withSplit(cents, currency)
    }

    private fun AddExpenseUiState.withPayers(cents: Long, currency: String): AddExpenseUiState {
        if (!isMultiPayer) return copy(payerError = null, payerPreview = emptyList())
        val payers = participants.filter { it.isPayer }
        if (payers.isEmpty()) {
            return copy(payerError = "Wybierz co najmniej jedną osobę, która zapłaciła", payerPreview = emptyList())
        }
        if (payers.size == 1) {
            return copy(payerError = null, payerPreview = listOf(PayerShare(payers.single().userId, cents)))
        }
        val amounts = parseEach(payers, { it.paidAmount }, ::parseAmountToCents, 0L) { "Nieprawidłowa kwota wpłaty dla: ${it.name}" }
            .getOrElse { return copy(payerError = it.message, payerPreview = emptyList()) }
        return when (val result = ExpenseSplitCalculator.validatePayers(cents, amounts)) {
            is SplitResult.Success -> copy(payerError = null, payerPreview = result.shares.map { PayerShare(it.userId, it.amountCents) })
            is SplitResult.Failure -> copy(
                payerError = when (val error = result.error) {
                    is SplitError.ExactSumMismatch ->
                        "Suma wpłat (${formatMoney(error.actualCents, currency)}) różni się od kwoty wydatku (${formatMoney(error.expectedCents, currency)})"
                    // Several payers are selected, but no amounts are typed yet
                    else -> "Wpisz, ile zapłaciła każda osoba (razem ${formatMoney(cents, currency)})"
                },
                payerPreview = emptyList()
            )
        }
    }

    private fun AddExpenseUiState.withSplit(cents: Long, currency: String): AddExpenseUiState {
        val selected = participants.filter { it.isSelected }
        val input = when (splitMethod) {
            SplitMethod.EQUAL -> SplitInput.Equal(selected.map { it.userId })
            SplitMethod.EXACT -> SplitInput.Exact(
                parseEach(selected, { it.exactAmount }, ::parseAmountToCents, 0L) { "Nieprawidłowa kwota dla: ${it.name}" }
                    .getOrElse { return withSplitError(it.message) }
            )
            SplitMethod.PERCENT -> SplitInput.Percent(
                parseEach(selected, { it.percent }, { parseDecimalInput(it, 2) }, BigDecimal.ZERO) { "Nieprawidłowy procent dla: ${it.name}" }
                    .getOrElse { return withSplitError(it.message) }
            )
            SplitMethod.SHARES -> SplitInput.Shares(
                parseEach(selected, { it.weight }, { parseDecimalInput(it, 2) }, BigDecimal.ZERO) { "Nieprawidłowa waga dla: ${it.name}" }
                    .getOrElse { return withSplitError(it.message) }
            )
            SplitMethod.ADJUSTMENT -> SplitInput.Adjusted(
                parseEach(selected, { it.adjustment }, ::parseSignedAmountToCents, 0L) { "Nieprawidłowa korekta dla: ${it.name}" }
                    .getOrElse { return withSplitError(it.message) }
            )
            SplitMethod.ITEMIZED -> SplitInput.Itemized(parseItems(this).getOrElse { return withSplitError(it.message) })
        }

        return when (val result = ExpenseSplitCalculator.split(cents, input)) {
            is SplitResult.Success -> copy(splitError = null, preview = result.shares)
            is SplitResult.Failure -> withSplitError(describe(result.error, currency))
        }
    }

    private fun AddExpenseUiState.withSplitError(message: String?) = copy(splitError = message, preview = emptyList())

    /** Items with parsed amounts; people listed in member order. Fails on the first item without a valid amount. */
    private fun parseItems(state: AddExpenseUiState): Result<List<ExpenseItem>> {
        val memberOrder = state.participants.map { it.userId }
        return Result.success(
            state.items.mapIndexed { index, item ->
                val cents = parseAmountToCents(item.amountText)?.takeIf { it > 0 }
                    ?: return Result.failure(IllegalArgumentException("Podaj poprawną kwotę pozycji ${itemLabel(state, index)}"))
                ExpenseItem(item.name.trim(), cents, memberOrder.filter { it in item.userIds })
            }
        )
    }

    private fun itemLabel(state: AddExpenseUiState, index: Int): String =
        state.items.getOrNull(index)?.name?.trim()?.takeIf { it.isNotEmpty() }?.let { "„$it”" } ?: "${index + 1}"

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

    private fun AddExpenseUiState.describe(error: SplitError, currency: String): String = when (error) {
        SplitError.NoParticipants -> "Wybierz co najmniej jedną osobę do podziału"
        SplitError.ZeroTotalWeight -> "Suma wag musi być większa od zera"
        is SplitError.ExactSumMismatch ->
            "Suma kwot (${formatMoney(error.actualCents, currency)}) różni się od kwoty wydatku (${formatMoney(error.expectedCents, currency)})"
        is SplitError.PercentSumNot100 ->
            "Procenty sumują się do ${error.actual.stripTrailingZeros().toPlainString().replace('.', ',')}%, a powinny do 100%"
        SplitError.InvalidTotal -> "Podaj kwotę większą od zera"
        is SplitError.NegativeShare ->
            "Korekty są zbyt duże: udział osoby ${participants.firstOrNull { it.userId == error.userId }?.name ?: "uczestnika"} byłby ujemny"
        SplitError.NoItems -> "Dodaj co najmniej jedną pozycję"
        is SplitError.InvalidItem -> "Podaj poprawną kwotę pozycji ${itemLabel(this, error.index)}"
        is SplitError.ItemWithoutParticipants -> "Pozycja ${itemLabel(this, error.index)} nie ma przypisanych osób"
        is SplitError.ItemsSumMismatch ->
            "Suma pozycji (${formatMoney(error.actualCents, currency)}) różni się od kwoty wydatku (${formatMoney(error.expectedCents, currency)})"
        is SplitError.DuplicateParticipant, is SplitError.NegativeValue -> "Nieprawidłowy podział wydatku"
    }
}
