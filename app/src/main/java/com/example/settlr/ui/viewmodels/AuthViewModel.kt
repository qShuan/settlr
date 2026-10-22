package com.example.settlr.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.settlr.data.remote.ApiClient
import com.example.settlr.data.remote.AuthApiService
import com.example.settlr.data.remote.SupabaseAuthResponse
import com.example.settlr.data.remote.SupabaseLoginRequest
import com.example.settlr.data.remote.SupabaseSignUpRequest
import com.example.settlr.data.remote.SupabaseUser
import com.example.settlr.data.remote.UserRowDto
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val authenticatedUser: SupabaseUser? = null,
    val token: String? = null,
    val isServerConnected: Boolean? = null
)

class AuthViewModel(
    private val apiService: AuthApiService = ApiClient.authApiService
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private val gson = Gson()

    fun checkServerHealth() {
        viewModelScope.launch {
            try {
                val response = apiService.healthCheck()
                _uiState.update {
                    it.copy(isServerConnected = response.isSuccessful)
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isServerConnected = false) }
            }
        }
    }

    fun login(identifier: String, password: String) {
        if (identifier.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Wprowadź login/e-mail oraz hasło") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            try {
                // If the user has provided a username (without the @ symbol),
                // we attempt to find the associated email address in the `users` table
                val resolvedEmail = if (!identifier.contains("@")) {
                    resolveEmailFromUsername(identifier.trim()) ?: identifier.trim()
                } else {
                    identifier.trim()
                }

                val response = apiService.login(
                    SupabaseLoginRequest(email = resolvedEmail, password = password)
                )

                if (response.isSuccessful && response.body() != null) {
                    val authResponse = response.body()!!
                    val user = authResponse.getEffectiveUser()
                    val userName = user?.username ?: user?.email ?: "Użytkowniku"

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            successMessage = "Zalogowano pomyślnie. Witaj $userName!",
                            authenticatedUser = user,
                            token = authResponse.accessToken,
                            isServerConnected = true
                        )
                    }
                } else {
                    val errorBody = response.errorBody()?.string()
                    val errorMsg = parseErrorMessage(errorBody) ?: "Błąd logowania (kod ${response.code()})"
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = translateSupabaseError(errorMsg),
                            isServerConnected = true
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Błąd połączenia z Supabase: ${e.localizedMessage ?: "sprawdź połączenie z Internetem"}",
                        isServerConnected = false
                    )
                }
            }
        }
    }

    fun register(username: String, email: String, password: String) {
        val cleanUsername = username.trim()
        val cleanEmail = email.trim()

        if (cleanUsername.isBlank() || cleanEmail.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Wszystkie pola są wymagane") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            try {
                val metadata = mapOf(
                    "username" to cleanUsername,
                    "display_name" to cleanUsername
                )

                val response = apiService.signUp(
                    SupabaseSignUpRequest(
                        email = cleanEmail,
                        password = password,
                        data = metadata
                    )
                )

                if (response.isSuccessful && response.body() != null) {
                    val authResponse = response.body()!!
                    val user = authResponse.getEffectiveUser()

                    // If we have an access_token, we can automatically save the profile to public.users
                    if (!authResponse.accessToken.isNullOrBlank() && user?.id != null) {
                        try {
                            apiService.createPublicUserProfile(
                                userBearerToken = "Bearer ${authResponse.accessToken}",
                                userRow = UserRowDto(
                                    id = user.id,
                                    username = cleanUsername,
                                    email = cleanEmail,
                                    displayName = cleanUsername
                                )
                            )
                        } catch (_: Exception) {
                            // Ignore if the table already has a trigger in the database
                        }
                    }

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            successMessage = "Konto zostało pomyślnie utworzone w Supabase!",
                            authenticatedUser = user,
                            token = authResponse.accessToken,
                            isServerConnected = true
                        )
                    }
                } else {
                    val errorBody = response.errorBody()?.string()
                    val errorMsg = parseErrorMessage(errorBody) ?: "Błąd rejestracji (kod ${response.code()})"
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = translateSupabaseError(errorMsg),
                            isServerConnected = true
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Błąd połączenia z Supabase: ${e.localizedMessage ?: "sprawdź połączenie z Internetem"}",
                        isServerConnected = false
                    )
                }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, successMessage = null) }
    }

    private suspend fun resolveEmailFromUsername(username: String): String? {
        return try {
            val response = apiService.findUserByUsername(usernameFilter = "eq.$username")
            if (response.isSuccessful && !response.body().isNullOrEmpty()) {
                response.body()!!.first().email
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun parseErrorMessage(errorJson: String?): String? {
        if (errorJson.isNullOrBlank()) return null
        return try {
            val authResponse = gson.fromJson(errorJson, SupabaseAuthResponse::class.java)
            authResponse.getErrorMessage()
        } catch (_: Exception) {
            null
        }
    }

    private fun translateSupabaseError(message: String): String {
        return when {
            message.contains("Invalid login credentials", ignoreCase = true) ->
                "Nieprawidłowy adres e-mail/login lub hasło"
            message.contains("Email not confirmed", ignoreCase = true) ->
                "Adres e-mail nie został jeszcze potwierdzony (wyłącz opcję 'Confirm email' w panelu Supabase, aby logować się od razu)"
            message.contains("User already registered", ignoreCase = true) ->
                "Użytkownik z tym adresem e-mail jest już zarejestrowany"
            message.contains("Password should be at least", ignoreCase = true) ->
                "Hasło musi mieć minimum 6 znaków"
            else -> message
        }
    }
}