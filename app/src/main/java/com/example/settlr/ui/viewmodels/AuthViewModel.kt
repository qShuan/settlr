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
import com.example.settlr.data.remote.ProfileApiService
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.SupabaseAuthResponse
import com.example.settlr.data.remote.SupabaseLoginRequest
import com.example.settlr.data.remote.SupabaseRefreshTokenRequest
import com.example.settlr.data.remote.SupabaseSignUpRequest
import com.example.settlr.data.remote.SupabaseUpdateUserRequest
import com.example.settlr.data.remote.SupabaseUser
import com.example.settlr.data.remote.UpdateAccountProfileRpcRequest
import com.example.settlr.data.remote.UpdateUserProfileRequest
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
    private val sessionStore: SessionStore? = null,
    private val profileApiService: ProfileApiService? = ApiClient.profileApiService
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private val gson = Gson()
    private val refreshMutex = Mutex()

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
            refreshSessionLocked(
                fallbackRefreshToken = refreshToken,
                fallbackUser = fallbackUser,
                logoutOnUnauthorized = true
            )
        }
    }

    /**
     * Serializes token refreshes with [refreshMutex] so startup restore and in-flight 401 retries
     * never consume a rotating refresh token twice.
     */
    private suspend fun refreshSessionLocked(
        fallbackRefreshToken: String? = null,
        fallbackUser: SupabaseUser? = _uiState.value.authenticatedUser,
        logoutOnUnauthorized: Boolean = false
    ): Boolean = refreshMutex.withLock {
        val latestSaved = sessionStore?.load()
        if (latestSaved != null && !isAccessTokenExpired(latestSaved.expiresAtEpochMs)) {
            SessionManager.setSession(latestSaved.accessToken, latestSaved.user.id)
            _uiState.update {
                it.copy(
                    authenticatedUser = latestSaved.user,
                    token = latestSaved.accessToken
                )
            }
            return@withLock true
        }

        val tokenToUse = latestSaved?.refreshToken ?: fallbackRefreshToken
        if (tokenToUse.isNullOrBlank()) return@withLock false

        return@withLock try {
            val response = apiService.refreshToken(SupabaseRefreshTokenRequest(tokenToUse))
            if (response.isSuccessful && response.body() != null) {
                val authResponse = response.body()!!
                val effectiveUser = authResponse.getEffectiveUser() ?: latestSaved?.user ?: fallbackUser
                persistAuthenticatedSession(
                    authResponse = authResponse,
                    user = effectiveUser,
                    fallbackRefreshToken = tokenToUse
                )
                _uiState.update {
                    it.copy(
                        authenticatedUser = effectiveUser,
                        token = authResponse.accessToken ?: it.token
                    )
                }
                true
            } else {
                val errorBody = response.errorBody()?.string()
                if (logoutOnUnauthorized && isInvalidRefreshTokenError(response.code(), errorBody)) {
                    // Refresh token revoked, already used, or expired — clear stored session cleanly
                    logout()
                }
                false
            }
        } catch (_: Exception) {
            // Keep restored local session when offline so user is not signed out unnecessarily
            false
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
     * Re-authenticates the user with [currentPassword], atomically updates their
     * display name / username across Supabase Auth and public.users via a single RPC,
     * and updates local session state.
     */
    fun updateAccountProfile(
        newDisplayName: String,
        currentPassword: String,
        onResult: (Result<String>) -> Unit = {}
    ) {
        val currentUser = _uiState.value.authenticatedUser
        val cleanName = newDisplayName.trim()

        if (cleanName.isBlank()) {
            onResult(Result.failure(IllegalArgumentException("Nazwa użytkownika nie może być pusta")))
            return
        }
        if (currentPassword.isBlank()) {
            onResult(Result.failure(IllegalArgumentException("Podaj obecne hasło")))
            return
        }
        if (cleanName == currentUser?.username) {
            onResult(Result.success("Brak zmian do zapisania"))
            return
        }

        val currentEmail = currentUser?.email?.trim()
        if (currentEmail.isNullOrBlank()) {
            onResult(Result.failure(IllegalStateException("Brak adresu e-mail dla bieżącego konta")))
            return
        }

        viewModelScope.launch {
            try {
                reauthenticateWithCurrentPassword(currentEmail, currentPassword).onFailure { err ->
                    onResult(Result.failure(err))
                    return@launch
                }

                val response = executeWithAutoRefresh {
                    apiService.updateAccountProfile(
                        UpdateAccountProfileRpcRequest(newUsername = cleanName)
                    )
                }

                if (!response.isSuccessful) {
                    val errorBody = response.errorBody()?.string()
                    val errorMsg = parseErrorMessage(errorBody)
                        ?: "Nie udało się zaktualizować konta (kod ${response.code()})"
                    onResult(Result.failure(Exception(translateSupabaseError(errorMsg))))
                    return@launch
                }

                val refreshedUser = _uiState.value.authenticatedUser ?: currentUser
                val updatedMetadata = (refreshedUser?.userMetadata ?: emptyMap()) +
                    mapOf("username" to cleanName, "display_name" to cleanName)
                val mergedUser = SupabaseUser(
                    id = refreshedUser?.id,
                    email = refreshedUser?.email,
                    newEmail = refreshedUser?.newEmail,
                    userMetadata = updatedMetadata,
                    createdAt = refreshedUser?.createdAt
                )

                _uiState.update { it.copy(authenticatedUser = mergedUser) }
                sessionStore?.load()?.let { saved ->
                    sessionStore.save(saved.copy(user = mergedUser))
                }

                onResult(Result.success("Zaktualizowano nazwę użytkownika"))
            } catch (e: Exception) {
                onResult(
                    Result.failure(
                        Exception("Błąd połączenia z Supabase: ${e.localizedMessage ?: "spróbuj ponownie"}")
                    )
                )
            }
        }
    }

    /**
     * Re-authenticates the user with [currentPassword] and requests an email change via
     * Supabase Auth (`PUT /auth/v1/user`), requiring verification of the new address.
     */
    fun updateEmail(
        newEmail: String,
        currentPassword: String,
        onResult: (Result<String>) -> Unit = {}
    ) {
        if (currentPassword.isBlank()) {
            onResult(Result.failure(IllegalArgumentException("Podaj obecne hasło")))
            return
        }
        val cleanEmail = newEmail.trim().lowercase()
        if (!cleanEmail.contains("@") || !cleanEmail.substringAfter("@").contains(".")) {
            onResult(Result.failure(IllegalArgumentException("Podaj prawidłowy adres e-mail")))
            return
        }

        val currentEmail = _uiState.value.authenticatedUser?.email?.trim()
        if (currentEmail.isNullOrBlank()) {
            onResult(Result.failure(IllegalStateException("Brak adresu e-mail dla bieżącego konta")))
            return
        }
        if (cleanEmail.equals(currentEmail, ignoreCase = true)) {
            onResult(Result.failure(IllegalArgumentException("Nowy adres e-mail jest taki sam jak obecny")))
            return
        }

        viewModelScope.launch {
            try {
                reauthenticateWithCurrentPassword(currentEmail, currentPassword).onFailure { err ->
                    onResult(Result.failure(err))
                    return@launch
                }

                val response = executeWithAutoRefresh {
                    apiService.updateUser(SupabaseUpdateUserRequest(email = cleanEmail))
                }
                if (!response.isSuccessful) {
                    val errorBody = response.errorBody()?.string()
                    val errorMsg = parseErrorMessage(errorBody)
                        ?: "Nie udało się zmienić adresu e-mail (kod ${response.code()})"
                    onResult(Result.failure(Exception(translateSupabaseError(errorMsg))))
                    return@launch
                }

                val returnedUser = response.body()
                val currentUser = _uiState.value.authenticatedUser
                val confirmedImmediately = returnedUser?.email?.equals(cleanEmail, ignoreCase = true) == true
                if (confirmedImmediately) {
                    val mergedUser = SupabaseUser(
                        id = returnedUser?.id ?: currentUser?.id,
                        email = cleanEmail,
                        newEmail = null,
                        userMetadata = returnedUser?.userMetadata ?: currentUser?.userMetadata,
                        createdAt = returnedUser?.createdAt ?: currentUser?.createdAt
                    )
                    _uiState.update { it.copy(authenticatedUser = mergedUser) }
                    sessionStore?.load()?.let { saved ->
                        sessionStore.save(saved.copy(user = mergedUser))
                    }
                    onResult(Result.success("Zaktualizowano adres e-mail"))
                } else {
                    onResult(
                        Result.success(
                            "Wysłano link potwierdzający na nowy adres e-mail. Kliknij go, aby dokończyć zmianę."
                        )
                    )
                }
            } catch (e: Exception) {
                onResult(
                    Result.failure(
                        Exception("Błąd połączenia z Supabase: ${e.localizedMessage ?: "spróbuj ponownie"}")
                    )
                )
            }
        }
    }

    /**
     * Re-authenticates the user with [currentPassword] and updates their password in Supabase Auth.
     */
    fun updatePassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String,
        onResult: (Result<String>) -> Unit = {}
    ) {
        if (currentPassword.isBlank()) {
            onResult(Result.failure(IllegalArgumentException("Podaj obecne hasło")))
            return
        }
        if (newPassword.length < MIN_PASSWORD_LENGTH) {
            onResult(Result.failure(IllegalArgumentException("Nowe hasło musi mieć minimum $MIN_PASSWORD_LENGTH znaków")))
            return
        }
        if (newPassword == currentPassword) {
            onResult(Result.failure(IllegalArgumentException("Nowe hasło musi różnić się od obecnego")))
            return
        }
        if (newPassword != confirmPassword) {
            onResult(Result.failure(IllegalArgumentException("Hasła nie są takie same")))
            return
        }

        val currentEmail = _uiState.value.authenticatedUser?.email?.trim()
        if (currentEmail.isNullOrBlank()) {
            onResult(Result.failure(IllegalStateException("Brak adresu e-mail dla bieżącego konta")))
            return
        }

        viewModelScope.launch {
            try {
                reauthenticateWithCurrentPassword(currentEmail, currentPassword).onFailure { err ->
                    onResult(Result.failure(err))
                    return@launch
                }

                val response = executeWithAutoRefresh {
                    apiService.updateUser(SupabaseUpdateUserRequest(password = newPassword))
                }
                if (response.isSuccessful) {
                    onResult(Result.success("Hasło zostało zmienione"))
                } else {
                    val errorBody = response.errorBody()?.string()
                    val errorMsg = parseErrorMessage(errorBody) ?: "Nie udało się zmienić hasła (kod ${response.code()})"
                    onResult(Result.failure(Exception(translateSupabaseError(errorMsg))))
                }
            } catch (e: Exception) {
                onResult(
                    Result.failure(
                        Exception("Błąd połączenia z Supabase: ${e.localizedMessage ?: "spróbuj ponownie"}")
                    )
                )
            }
        }
    }

    private suspend fun reauthenticateWithCurrentPassword(
        currentEmail: String,
        currentPassword: String
    ): Result<Unit> {
        val reauthResponse = apiService.login(
            SupabaseLoginRequest(email = currentEmail, password = currentPassword)
        )
        val reauthBody = reauthResponse.body()
        if (!reauthResponse.isSuccessful || reauthBody == null) {
            val msg = if (reauthResponse.code() in listOf(400, 401)) {
                "Obecne hasło jest nieprawidłowe"
            } else {
                val errorBody = reauthResponse.errorBody()?.string()
                parseErrorMessage(errorBody)?.let(::translateSupabaseError)
                    ?: "Nie udało się potwierdzić obecnego hasła (kod ${reauthResponse.code()})"
            }
            return Result.failure(Exception(msg))
        }

        val effectiveUser = reauthBody.getEffectiveUser() ?: _uiState.value.authenticatedUser
        persistAuthenticatedSession(reauthBody, effectiveUser)
        _uiState.update {
            it.copy(
                authenticatedUser = effectiveUser,
                token = reauthBody.accessToken ?: it.token
            )
        }
        return Result.success(Unit)
    }

    /**
     * Executes an authenticated request and retries once after refreshing the session token on HTTP 401.
     */
    private suspend fun <T> executeWithAutoRefresh(
        call: suspend () -> retrofit2.Response<T>
    ): retrofit2.Response<T> {
        val tokenBeforeCall = _uiState.value.token
        val firstResponse = call()
        if (firstResponse.code() != 401) return firstResponse

        val currentToken = _uiState.value.token
        if (!currentToken.isNullOrBlank() && currentToken != tokenBeforeCall) {
            return call()
        }

        val refreshed = refreshSessionLocked(logoutOnUnauthorized = true)
        return if (refreshed) call() else firstResponse
    }

    private fun isInvalidRefreshTokenError(statusCode: Int, errorBody: String?): Boolean {
        if (statusCode in listOf(401, 403)) return true
        if (errorBody.isNullOrBlank()) return false

        val parsed = try {
            gson.fromJson(errorBody, SupabaseAuthResponse::class.java)
        } catch (_: Exception) {
            null
        }
        val errorCode = parsed?.errorCode?.trim()?.lowercase()
        val error = parsed?.error?.trim()?.lowercase()

        if (errorCode in INVALID_REFRESH_ERROR_CODES || error in INVALID_REFRESH_ERROR_CODES) {
            return true
        }
        return parsed?.getErrorMessage().orEmpty().contains("Invalid Refresh Token", ignoreCase = true)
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
            message.contains("User already registered", ignoreCase = true) ||
                message.contains("already been registered", ignoreCase = true) ||
                message.contains("email_exists", ignoreCase = true) ->
                "Użytkownik z tym adresem e-mail jest już zarejestrowany"
            message.contains("username_exists", ignoreCase = true) ||
                message.contains("duplicate key", ignoreCase = true) ->
                "Ta nazwa użytkownika jest już zajęta"
            message.contains("invalid_username", ignoreCase = true) ->
                "Nazwa użytkownika nie może być pusta"
            message.contains("Password should be at least", ignoreCase = true) ->
                "Hasło musi mieć minimum 6 znaków"
            message.contains("same_password", ignoreCase = true) ||
                message.contains("different from the old password", ignoreCase = true) ->
                "Nowe hasło musi różnić się od obecnego"
            message.contains("rate limit", ignoreCase = true) ||
                message.contains("over_email_send_rate_limit", ignoreCase = true) ->
                "Przekroczono limit wysyłania wiadomości e-mail. Spróbuj ponownie za chwilę."
            message.contains("invalid JWT", ignoreCase = true) ||
                message.contains("bad_jwt", ignoreCase = true) ||
                message.contains("session_not_found", ignoreCase = true) ||
                message.contains("token is expired", ignoreCase = true) ->
                "Sesja wygasła. Wyloguj się i zaloguj ponownie."
            message.contains("email_address_invalid", ignoreCase = true) ||
                message.contains("invalid_email", ignoreCase = true) ||
                message.contains("Unable to validate email address", ignoreCase = true) ||
                (message.contains("email", ignoreCase = true) && message.contains("is invalid", ignoreCase = true)) ->
                "Podany adres e-mail jest nieprawidłowy"
            else -> message
        }
    }

    companion object {
        private const val INVALID_CREDENTIALS_MESSAGE = "Nieprawidłowy adres e-mail/login lub hasło"
        private const val MIN_PASSWORD_LENGTH = 8
        private val INVALID_REFRESH_ERROR_CODES = setOf(
            "refresh_token_not_found",
            "refresh_token_already_used",
            "invalid_grant",
            "session_not_found",
            "session_expired",
            "user_not_found",
            "user_banned"
        )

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
