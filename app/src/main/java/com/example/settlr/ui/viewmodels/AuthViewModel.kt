package com.example.settlr.ui.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.settlr.data.local.AuthSessionPreferences
import com.example.settlr.data.local.PersistedAuthSession
import com.example.settlr.data.local.SessionStore
import com.example.settlr.data.local.computeExpiresAtEpochMs
import com.example.settlr.data.local.isAccessTokenExpired
import com.example.settlr.data.remote.ApiClient
import com.example.settlr.data.remote.AuthApiService
import com.example.settlr.data.remote.EmailForUsernameRequest
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.SupabaseAuthResponse
import com.example.settlr.data.remote.SupabaseLoginRequest
import com.example.settlr.data.remote.SupabaseRefreshTokenRequest
import com.example.settlr.data.remote.SupabaseSignUpRequest
import com.example.settlr.data.remote.SupabaseUser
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
    val isServerConnected: Boolean? = null,
    val isSessionRestored: Boolean = false
)

/**
 * Manages user authentication (login, registration, and persistent session state) with Supabase.
 */
class AuthViewModel(
    private val apiService: AuthApiService = ApiClient.authApiService,
    private val sessionStore: SessionStore? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private val gson = Gson()

    init {
        restoreSavedSession()
    }

    private fun restoreSavedSession() {
        val saved = sessionStore?.load() ?: return
        val userId = saved.user.id ?: return
        SessionManager.setSession(saved.accessToken, userId)
        _uiState.update {
            it.copy(
                authenticatedUser = saved.user,
                token = saved.accessToken,
                isSessionRestored = true
            )
        }

        val refreshToken = saved.refreshToken
        if (!refreshToken.isNullOrBlank() && isAccessTokenExpired(saved.expiresAtEpochMs)) {
            refreshSavedSession(refreshToken = refreshToken, fallbackUser = saved.user)
        }
    }

    private fun refreshSavedSession(refreshToken: String, fallbackUser: SupabaseUser) {
        viewModelScope.launch {
            try {
                val response = apiService.refreshToken(SupabaseRefreshTokenRequest(refreshToken))
                if (response.isSuccessful && response.body() != null) {
                    val authResponse = response.body()!!
                    val effectiveUser = authResponse.getEffectiveUser() ?: fallbackUser
                    persistAuthenticatedSession(
                        authResponse = authResponse,
                        user = effectiveUser,
                        fallbackRefreshToken = refreshToken
                    )
                    _uiState.update {
                        it.copy(
                            authenticatedUser = effectiveUser,
                            token = authResponse.accessToken ?: it.token
                        )
                    }
                } else if (response.code() in listOf(400, 401, 403)) {
                    // Refresh token revoked or expired — clear stored session cleanly
                    logout()
                }
            } catch (_: Exception) {
                // Keep restored local session when offline so user is not signed out unnecessarily
            }
        }
    }

    private fun persistAuthenticatedSession(
        authResponse: SupabaseAuthResponse,
        user: SupabaseUser?,
        fallbackRefreshToken: String? = null
    ) {
        val accessToken = authResponse.accessToken
        SessionManager.setSession(accessToken, user?.id)
        if (!accessToken.isNullOrBlank() && user != null && !user.id.isNullOrBlank()) {
            sessionStore?.save(
                PersistedAuthSession(
                    accessToken = accessToken,
                    refreshToken = authResponse.refreshToken ?: fallbackRefreshToken,
                    expiresAtEpochMs = computeExpiresAtEpochMs(authResponse.expiresIn),
                    user = user
                )
            )
        }
    }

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

        if (_uiState.value.isLoading) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            try {
                // If user entered a username instead of an email, look up the email first
                val resolvedEmail = if (!identifier.contains("@")) {
                    resolveEmailFromUsername(identifier.trim()) ?: run {
                        // Same message as wrong password, so usernames cannot be probed
                        _uiState.update {
                            it.copy(isLoading = false, errorMessage = INVALID_CREDENTIALS_MESSAGE)
                        }
                        return@launch
                    }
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

                    // Save session so subsequent requests and app restarts stay authenticated
                    persistAuthenticatedSession(authResponse, user)

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            successMessage = "Zalogowano pomyślnie. Witaj $userName!",
                            authenticatedUser = user,
                            token = authResponse.accessToken,
                            isServerConnected = true,
                            isSessionRestored = false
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

        if (_uiState.value.isLoading) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            try {
                // The public.users row is created by the on_auth_user_created trigger from this metadata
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

                    // No access token means email confirmation is required before the first login
                    val needsConfirmation = authResponse.accessToken.isNullOrBlank()

                    // Save session if the user is immediately authenticated (no email confirmation)
                    if (!needsConfirmation) {
                        persistAuthenticatedSession(authResponse, user)
                    }

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            successMessage = if (needsConfirmation) {
                                "Konto utworzone. Potwierdź adres e-mail, klikając link w wiadomości, a potem zaloguj się."
                            } else {
                                "Konto zostało pomyślnie utworzone!"
                            },
                            authenticatedUser = if (needsConfirmation) null else user,
                            token = authResponse.accessToken,
                            isServerConnected = true,
                            isSessionRestored = false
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
     * Clears the current user session and logs out.
     */
    fun logout() {
        SessionManager.clear()
        sessionStore?.clear()
        _uiState.update {
            it.copy(
                authenticatedUser = null,
                token = null,
                successMessage = null,
                errorMessage = null,
                isSessionRestored = false
            )
        }
    }

    /**
     * Looks up the login email for a username via the public.email_for_username RPC.
     * Returns null when the username does not exist; network errors propagate to the caller.
     */
    private suspend fun resolveEmailFromUsername(username: String): String? {
        val response = apiService.emailForUsername(EmailForUsernameRequest(username))
        return if (response.isSuccessful) response.body() else null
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
                INVALID_CREDENTIALS_MESSAGE
            message.contains("Email not confirmed", ignoreCase = true) ->
                "Adres e-mail nie został jeszcze potwierdzony. Kliknij link w wiadomości od nas."
            message.contains("User already registered", ignoreCase = true) ->
                "Użytkownik z tym adresem e-mail jest już zarejestrowany"
            message.contains("Password should be at least", ignoreCase = true) ->
                "Hasło musi mieć minimum 6 znaków"
            message.contains("rate limit", ignoreCase = true) || message.contains("over_email_send_rate_limit", ignoreCase = true) ->
                "Przekroczono limit wysyłania wiadomości e-mail. Spróbuj ponownie za chwilę."
            message.contains("is invalid", ignoreCase = true) || message.contains("email_address_invalid", ignoreCase = true) ->
                "Podany adres e-mail jest nieprawidłowy"
            else -> message
        }
    }

    companion object {
        private const val INVALID_CREDENTIALS_MESSAGE = "Nieprawidłowy adres e-mail/login lub hasło"

        fun provideFactory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AuthViewModel(
                        sessionStore = AuthSessionPreferences.createStore(appContext)
                    ) as T
                }
            }
        }
    }
}
