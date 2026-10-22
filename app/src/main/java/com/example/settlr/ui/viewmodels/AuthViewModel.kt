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

/**
 * UI state for the authentication screen.
 * Holds loading status, error/success messages, and the logged-in user session.
 */
data class AuthUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val authenticatedUser: SupabaseUser? = null,
    val token: String? = null,
    val isServerConnected: Boolean? = null
)

/**
 * Manages user authentication (login, registration, and session state) with Supabase.
 */
class AuthViewModel(
    private val apiService: AuthApiService = ApiClient.authApiService
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private val gson = Gson()

    /**
     * Checks if the Supabase server is reachable and updates [AuthUiState.isServerConnected].
     */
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

    /**
     * Logs in the user with an email or username.
     * If a username is given, [resolveEmailFromUsername] finds the matching email first.
     */
    fun login(identifier: String, password: String) {
        if (identifier.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Wprowadź login/e-mail oraz hasło") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            try {
                // If user entered a username instead of an email, look up the email first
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

    /**
     * Signs up a new user with Supabase and saves their profile into the public users table.
     */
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

                    // If we got an access token, save profile row in public.users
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
                            // Ignored if there's already a database trigger handling this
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

    /**
     * Clears error and success messages from the screen.
     */
    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, successMessage = null) }
    }

    /**
     * Looks up the user's email address by username from the public users table.
     */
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

    /**
     * Extracts a readable error message from Supabase's JSON error response.
     */
    private fun parseErrorMessage(errorJson: String?): String? {
        if (errorJson.isNullOrBlank()) return null
        return try {
            val authResponse = gson.fromJson(errorJson, SupabaseAuthResponse::class.java)
            authResponse.getErrorMessage()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Translates common Supabase errors into user-friendly Polish messages.
     */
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
            message.contains("rate limit", ignoreCase = true) || message.contains("over_email_send_rate_limit", ignoreCase = true) ->
                "Przekroczono limit wysyłania e-maili w Supabase (odczekaj chwilę lub wyłącz 'Confirm email' w panelu)"
            message.contains("is invalid", ignoreCase = true) || message.contains("email_address_invalid", ignoreCase = true) ->
                "Podany adres e-mail jest nieprawidłowy lub należy do zablokowanej domeny testowej (użyj prawdziwego adresu e-mail)"
            else -> message
        }
    }
}