package com.example.settlr.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.model.currentEpochDay
import com.example.settlr.data.model.resolveMemberName
import com.example.settlr.data.remote.CreateGroupRequest
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.UserSearchResultDto
import com.example.settlr.data.remote.extractInitials
import com.example.settlr.data.remote.isCompleted
import com.example.settlr.data.repository.ExpenseRepository
import com.example.settlr.data.repository.GroupRepository
import com.example.settlr.data.repository.paidCents
import com.example.settlr.data.repository.withExpenses
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UI state for the groups feature (list + create + edit/delete/leave).
 */
data class GroupUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isCreatingGroup: Boolean = false,
    val isUpdatingGroup: Boolean = false,
    val isDeletingGroup: Boolean = false,
    val isLeavingGroup: Boolean = false,
    val groups: List<GroupDashboardState> = emptyList(),
    val errorMessage: String? = null,
    val groupCreatedSuccessfully: Boolean = false
)

/**
 * ViewModel responsible for loading, creating, updating, leaving and deleting billing groups.
 */
class GroupViewModel(
    private val repository: GroupRepository = GroupRepository(),
    private val expenseRepository: ExpenseRepository = ExpenseRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(GroupUiState())
    val uiState: StateFlow<GroupUiState> = _uiState.asStateFlow()

    private var loadGroupsJob: Job? = null

    /**
     * Fetches all groups the current user belongs to from Supabase.
     * @param silent if true, does not flip [GroupUiState.isLoading] to avoid UI flashes during background polling.
     * @param showRefreshing if true, shows the pull-to-refresh indicator while fetching.
     * @param force if true, restarts a load already running (it may have started before a change
     * the caller just made); otherwise a silent call leaves that load alone.
     */
    fun loadGroups(silent: Boolean = false, showRefreshing: Boolean = false, force: Boolean = false) {
        if (!force && silent && !showRefreshing && loadGroupsJob?.isActive == true) {
            return
        }
        loadGroupsJob?.cancel()
        loadGroupsJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = if (!silent) true else it.isLoading,
                    isRefreshing = if (showRefreshing) true else it.isRefreshing,
                    errorMessage = if (!silent) null else it.errorMessage
                )
            }
            val result = repository.getGroups()
            ensureActive()
            result.fold(
                onSuccess = { groups ->
                    val withExpenses = attachExpenses(groups)
                    ensureActive()
                    _uiState.update {
                        it.copy(isLoading = false, isRefreshing = false, groups = withExpenses)
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = if (!silent) {
                                "Nie udało się pobrać grup: ${error.localizedMessage ?: "nieznany błąd"}"
                            } else {
                                it.errorMessage
                            }
                        )
                    }
                }
            )
        }
    }

    /**
     * Loads expenses and settlements of [groups] and fills their totals, balances and expense lists.
     * Groups are still shown (without expenses) when expenses cannot be fetched; when only settlements
     * fail, balances are computed from expenses alone.
     */
    private suspend fun attachExpenses(groups: List<GroupDashboardState>): List<GroupDashboardState> {
        if (groups.isEmpty()) return groups
        val groupIds = groups.map { it.id }
        val expenses = expenseRepository.getExpenses(groupIds).getOrNull() ?: return groups
        // Pending settlements do not count in balances, but they lock the group's currency
        val (settlements, pendingSettlements) = expenseRepository.getAllSettlements(groupIds)
            .getOrDefault(emptyList())
            .partition { it.isCompleted }
        val groupsWithPending = pendingSettlements.mapTo(HashSet()) { it.groupId }
        val currentUserId = SessionManager.currentUserId
        val otherUsers = (
            expenses.flatMap { expense -> expense.paidCents().keys + expense.splits.orEmpty().map { it.userId } } +
                settlements.flatMap { listOf(it.fromUserId, it.toUserId) }
            ).distinct()
            .filter { it != currentUserId }
        val names = repository.getUserDisplayNames(otherUsers)
        val today = currentEpochDay()
        val expensesByGroup = expenses.groupBy { it.groupId }
        val settlementsByGroup = settlements.groupBy { it.groupId }
        return groups.map { group ->
            val resolvedMembers = group.members.map { m ->
                val memberName = resolveMemberName(
                    userId = m.userId,
                    currentUserId = currentUserId,
                    knownName = m.name,
                    displayNames = names
                )
                m.copy(
                    name = memberName,
                    initials = extractInitials(memberName)
                )
            }
            group.copy(members = resolvedMembers, hasPendingSettlements = group.id in groupsWithPending).withExpenses(
                expensesByGroup[group.id].orEmpty(), currentUserId, names, today,
                settlements = settlementsByGroup[group.id].orEmpty()
            )
        }
    }

    /**
     * Deletes an expense and reloads the groups. Runs in [viewModelScope], so closing the sheet or
     * rotating the screen while the request is in flight does not lose the result.
     */
    fun deleteExpense(expenseId: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val result = expenseRepository.deleteExpense(expenseId)
            if (result.isSuccess) loadGroups(silent = true, force = true)
            onResult(result)
        }
    }

    /**
     * Creates a new billing group in Supabase.
     */
    fun createGroup(
        name: String,
        description: String?,
        emoji: String,
        currency: String = "PLN"
    ) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Nazwa grupy nie może być pusta") }
            return
        }

        if (_uiState.value.isCreatingGroup) return

        viewModelScope.launch {
            _uiState.update { it.copy(isCreatingGroup = true, errorMessage = null, groupCreatedSuccessfully = false) }

            val fullName = "$emoji $trimmedName"

            val request = CreateGroupRequest(
                name = fullName,
                description = description?.trim() ?: "",
                currency = currency,
                createdBy = SessionManager.currentUserId
            )

            val result = repository.createGroup(request)
            result.fold(
                onSuccess = {
                    loadGroups()
                    _uiState.update {
                        it.copy(isCreatingGroup = false, groupCreatedSuccessfully = true)
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isCreatingGroup = false,
                            errorMessage = "Nie udało się utworzyć grupy: ${error.localizedMessage ?: "nieznany błąd"}"
                        )
                    }
                }
            )
        }
    }

    /**
     * Updates an existing billing group in Supabase.
     * The update is persisted only if accepted by the backend.
     */
    fun updateGroup(
        groupId: String,
        name: String,
        emoji: String = "🏔️",
        currency: String = "PLN",
        description: String? = null,
        simplifyDebts: Boolean? = null,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            val errorMsg = "Nazwa grupy nie może być pusta"
            _uiState.update { it.copy(errorMessage = errorMsg) }
            onError(errorMsg)
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingGroup = true, errorMessage = null) }

            val fullName = "$emoji $trimmedName"
            val result = repository.updateGroup(
                groupId = groupId,
                name = fullName,
                currency = currency,
                description = description,
                simplifyDebts = simplifyDebts
            )

            result.fold(
                onSuccess = {
                    loadGroups()
                    _uiState.update {
                        it.copy(isUpdatingGroup = false)
                    }
                    onSuccess()
                },
                onFailure = { error ->
                    val errorMsg = error.localizedMessage ?: "Nie udało się zaktualizować grupy w Supabase"
                    _uiState.update {
                        it.copy(
                            isUpdatingGroup = false,
                            errorMessage = errorMsg
                        )
                    }
                    onError(errorMsg)
                }
            )
        }
    }

    /**
     * Deletes a billing group in Supabase.
     * The deletion is persisted only if accepted by the backend.
     */
    fun deleteGroup(
        groupId: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isDeletingGroup = true, errorMessage = null) }

            val result = repository.deleteGroup(groupId)
            result.fold(
                onSuccess = {
                    loadGroups()
                    _uiState.update {
                        it.copy(isDeletingGroup = false)
                    }
                    onSuccess()
                },
                onFailure = { error ->
                    val errorMsg = error.localizedMessage ?: "Nie udało się usunąć grupy z Supabase"
                    _uiState.update {
                        it.copy(
                            isDeletingGroup = false,
                            errorMessage = errorMsg
                        )
                    }
                    onError(errorMsg)
                }
            )
        }
    }

    /**
     * Removes the current user from a group (leaves the group).
     * If the user is the sole member of the group (memberCount <= 1), the group
     * is deleted completely instead so that no empty orphan group remains.
     * The change is accepted only if confirmed by Supabase.
     */
    fun leaveGroup(
        groupId: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLeavingGroup = true, errorMessage = null) }

            val targetGroup = _uiState.value.groups.find { it.id == groupId }
            val isSoleMember = targetGroup == null || targetGroup.memberCount <= 1

            val result = if (isSoleMember) {
                repository.deleteGroup(groupId)
            } else {
                repository.leaveGroup(groupId)
            }

            result.fold(
                onSuccess = {
                    loadGroups()
                    _uiState.update {
                        it.copy(isLeavingGroup = false)
                    }
                    onSuccess()
                },
                onFailure = { error ->
                    val actionName = if (isSoleMember) "usunąć" else "opuścić"
                    val errorMsg = error.localizedMessage ?: "Nie udało się $actionName grupy w Supabase"
                    _uiState.update {
                        it.copy(
                            isLeavingGroup = false,
                            errorMessage = errorMsg
                        )
                    }
                    onError(errorMsg)
                }
            )
        }
    }

    fun consumeGroupCreatedEvent() {
        _uiState.update { it.copy(groupCreatedSuccessfully = false) }
    }

    /**
     * Joins a group using an invite link, code, or group ID.
     */
    fun joinGroup(
        groupIdOrLink: String,
        onSuccess: (GroupDashboardState) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            val result = repository.joinGroup(groupIdOrLink)
            result.fold(
                onSuccess = { group ->
                    loadGroups()
                    _uiState.update { it.copy(isLoading = false) }
                    onSuccess(group)
                },
                onFailure = { error ->
                    val errorMsg = error.localizedMessage ?: "Nie udało się dołączyć do grupy"
                    _uiState.update { it.copy(isLoading = false, errorMessage = errorMsg) }
                    onError(errorMsg)
                }
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    /**
     * Generates a new invite code for the given group (owner-only), invalidating the previous code.
     */
    fun regenerateInviteCode(
        groupId: String,
        onSuccess: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.regenerateInviteCode(groupId)
            result.fold(
                onSuccess = { newCode ->
                    loadGroups(silent = true)
                    onSuccess(newCode)
                },
                onFailure = { error ->
                    val errorMsg = error.localizedMessage ?: "Nie udało się zmienić kodu zaproszenia"
                    onError(errorMsg)
                }
            )
        }
    }

    /**
     * Revokes the group's invite code (owner-only) so it can no longer be used to join.
     */
    fun revokeInviteCode(
        groupId: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.revokeInviteCode(groupId)
            result.fold(
                onSuccess = {
                    loadGroups(silent = true)
                    onSuccess()
                },
                onFailure = { error ->
                    val errorMsg = error.localizedMessage ?: "Nie udało się unieważnić kodu zaproszenia"
                    onError(errorMsg)
                }
            )
        }
    }

    /**
     * Searches users in public.users by username or email.
     */
    fun searchUsers(
        query: String,
        onResult: (List<UserSearchResultDto>) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.searchUsers(query)
            result.fold(
                onSuccess = { users -> onResult(users) },
                onFailure = { onResult(emptyList()) }
            )
        }
    }

    /**
     * Adds an existing user to a group.
     */
    fun addParticipantToGroup(
        groupId: String,
        userId: String,
        role: String = "member",
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.addMemberToGroup(groupId, userId, role)
            result.fold(
                onSuccess = {
                    loadGroups()
                    onSuccess()
                },
                onFailure = { error ->
                    val errorMsg = error.localizedMessage ?: "Nie udało się dodać użytkownika do grupy"
                    onError(errorMsg)
                }
            )
        }
    }

    /**
     * Removes a participant from a group.
     */
    fun removeParticipantFromGroup(
        groupId: String,
        userId: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.removeMemberFromGroup(groupId, userId)
            result.fold(
                onSuccess = {
                    loadGroups(silent = true)
                    onSuccess()
                },
                onFailure = { error ->
                    val errorMsg = error.localizedMessage ?: "Nie udało się usunąć użytkownika z grupy"
                    onError(errorMsg)
                }
            )
        }
    }
}
