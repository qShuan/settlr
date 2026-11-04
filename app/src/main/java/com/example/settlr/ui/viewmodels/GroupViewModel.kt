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
 * UI state for the groups feature (list + create).
 */
data class GroupUiState(
    val isLoading: Boolean = false,
    val isCreatingGroup: Boolean = false,
    val groups: List<GroupDashboardState> = emptyList(),
    val errorMessage: String? = null,
    val groupCreatedSuccessfully: Boolean = false
)

/**
 * ViewModel responsible for loading and creating billing groups.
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
     * Creates a new billing group.
     *
     * @param name        The group name (required, must not be blank).
     * @param description Optional description (defaults to "" if null/blank to satisfy NOT NULL constraint).
     * @param emoji       Emoji icon chosen by the user (prepended to name for storage).
     * @param currency    Currency code (default "PLN").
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

            // Prepend the emoji to the name so it can be extracted later by the repository mapper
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
                    // Reload all groups to get fresh member counts and consistent state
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
     * Resets the [GroupUiState.groupCreatedSuccessfully] flag after the UI has consumed it.
     */
    fun consumeGroupCreatedEvent() {
        _uiState.update { it.copy(groupCreatedSuccessfully = false) }
    }

    /**
     * Clears the current error message.
     */
    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
