package com.example.settlr.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.settlr.data.model.GroupDashboardState
import com.example.settlr.data.remote.CreateGroupRequest
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.repository.GroupRepository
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
    private val repository: GroupRepository = GroupRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(GroupUiState())
    val uiState: StateFlow<GroupUiState> = _uiState.asStateFlow()

    /**
     * Fetches all groups the current user belongs to from Supabase.
     */
    fun loadGroups() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = repository.getGroups()
            result.fold(
                onSuccess = { groups ->
                    _uiState.update {
                        it.copy(isLoading = false, groups = groups)
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Nie udało się pobrać grup: ${error.localizedMessage ?: "nieznany błąd"}"
                        )
                    }
                }
            )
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
                description = description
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

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
