package com.example.settlr.ui.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.settlr.data.local.AuthSessionPreferences
import com.example.settlr.data.local.PersistedAuthSession
import com.example.settlr.data.local.SessionRefreshResult
import com.example.settlr.data.local.SessionRefresher
import com.example.settlr.data.local.SessionStore
import com.example.settlr.data.local.computeExpiresAtEpochMs
import com.example.settlr.data.local.isAccessTokenExpired
import com.example.settlr.data.remote.ApiClient
import com.example.settlr.data.remote.AuthApiService
import com.example.settlr.data.remote.GoogleIdTokenResult
import com.example.settlr.data.remote.InMemoryPkceStore
import com.example.settlr.data.remote.OAuthCallbackLink
import com.example.settlr.data.remote.PkceStore
import com.example.settlr.data.remote.ProfileApiService
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.SharedPrefsPkceStore
import com.example.settlr.data.remote.SupabaseAuthResponse
import com.example.settlr.data.remote.SupabaseIdTokenSignInRequest
import com.example.settlr.data.remote.SupabaseLoginRequest
import com.example.settlr.data.remote.SupabasePkceExchangeRequest
import com.example.settlr.data.remote.SupabaseSignUpRequest
import com.example.settlr.data.remote.SupabaseUpdateUserRequest
import com.example.settlr.data.remote.buildGoogleOAuthUrl
import com.example.settlr.data.remote.computePkceChallenge
import com.example.settlr.data.remote.generatePkceVerifier
import com.example.settlr.data.remote.parseOAuthCallbackLink
import com.example.settlr.data.remote.parsePasswordRecoveryLink
import com.example.settlr.data.remote.PasswordRecoveryLink
import com.example.settlr.data.remote.PASSWORD_RESET_REDIRECT
import com.example.settlr.data.remote.SupabaseRecoverRequest
import com.example.settlr.data.remote.SupabaseUser
import com.example.settlr.data.remote.UpdateAccountProfileRpcRequest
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
    /** Set while the user opened a password reset link and still has to choose a new password. */
    val passwordRecovery: PasswordRecoveryLink.Tokens? = null,
    val isServerConnected: Boolean? = null,
    val isSessionRestored: Boolean = false
)

/**
 * Manages user authentication (login, registration, and persistent session state) with Supabase.
 */
class AuthViewModel(
    private val apiService: AuthApiService = ApiClient.authApiService,
    private val sessionStore: SessionStore? = null,
    private val profileApiService: ProfileApiService? = ApiClient.profileApiService,
    private val pkceStore: PkceStore = InMemoryPkceStore()
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private val gson = Gson()

    private val onSessionRefreshed: (PersistedAuthSession) -> Unit = { session ->
        _uiState.update { state ->
            if (state.authenticatedUser?.id == session.user.id) state.copy(token = session.accessToken) else state
        }
    }

    private val onSessionInvalid: (String?) -> Unit = { userId ->
        if (userId != null) logoutIfCurrent(userId, errorMessage = "Sesja wygasła. Zaloguj się ponownie.")
    }

    init {
        if (sessionStore != null) {
            SessionRefresher.install(sessionStore)
            SessionRefresher.onSessionRefreshed = onSessionRefreshed
            SessionRefresher.onSessionInvalid = onSessionInvalid
        }
        restoreSavedSession()
    }

    override fun onCleared() {
        SessionRefresher.clearCallbacks(onSessionRefreshed, onSessionInvalid)
        super.onCleared()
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
     * Serializes token refreshes via the shared [SessionRefresher] so foreground restore,
     * in-flight 401 retries, and background workers never consume a rotating refresh token twice.
     */
    private suspend fun refreshSessionLocked(
        fallbackRefreshToken: String? = null,
        fallbackUser: SupabaseUser? = _uiState.value.authenticatedUser,
        failedAccessToken: String? = null,
        logoutOnUnauthorized: Boolean = false
    ): Boolean {
        val targetUserId = fallbackUser?.id ?: _uiState.value.authenticatedUser?.id
        return when (
            val result = SessionRefresher.refreshIfNeeded(
                apiService = apiService,
                sessionStore = sessionStore,
                expectedUserId = targetUserId,
                fallbackRefreshToken = fallbackRefreshToken,
                fallbackUser = fallbackUser,
                failedAccessToken = failedAccessToken
            )
        ) {
            is SessionRefreshResult.Refreshed -> {
                _uiState.update { state ->
                    if (state.authenticatedUser == null && targetUserId != null) {
                        state
                    } else if (targetUserId != null && state.authenticatedUser?.id != targetUserId) {
                        state
                    } else {
                        state.copy(
                            authenticatedUser = result.session.user,
                            token = result.session.accessToken
                        )
                    }
                }
                true
            }
            SessionRefreshResult.InvalidRefreshToken -> {
                if (logoutOnUnauthorized && targetUserId != null) {
                    // Refresh token revoked, already used, or expired — clear stored session cleanly
                    logoutIfCurrent(targetUserId)
                }
                false
            }
            SessionRefreshResult.SessionCleared,
            SessionRefreshResult.TransientFailure -> false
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
     * Logs in the user using their email address and password.
     * Username-based email lookup is disabled to prevent PII enumeration.
     */
    fun login(identifier: String, password: String) {
        val cleanEmail = identifier.trim()
        if (cleanEmail.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Wprowadź adres e-mail oraz hasło") }
            return
        }
        if (!cleanEmail.contains("@") || !cleanEmail.substringAfter("@").contains(".")) {
            _uiState.update { it.copy(errorMessage = "Zaloguj się używając adresu e-mail") }
            return
        }

        if (_uiState.value.isLoading) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            try {
                val response = apiService.login(
                    SupabaseLoginRequest(email = cleanEmail, password = password)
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
        if (password.length < MIN_PASSWORD_LENGTH) {
            _uiState.update { it.copy(errorMessage = "Hasło musi mieć minimum $MIN_PASSWORD_LENGTH znaków") }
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
     * Signs in with a Google ID token returned by Android Credential Manager.
     * [rawNonce] is the unhashed nonce whose SHA-256 hex was passed to Google Sign-In.
     */
    fun signInWithGoogleIdToken(idToken: String, rawNonce: String?) {
        if (idToken.isBlank()) return
        if (_uiState.value.isLoading) {
            // The user already picked an account in the Google sheet: tell them instead of dropping it silently.
            _uiState.update {
                it.copy(errorMessage = "Trwa inna operacja logowania. Spróbuj ponownie za chwilę.", successMessage = null)
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
            try {
                val response = apiService.signInWithIdToken(
                    SupabaseIdTokenSignInRequest(
                        provider = "google",
                        idToken = idToken,
                        nonce = rawNonce
                    )
                )
                if (response.isSuccessful && response.body() != null) {
                    val authResponse = response.body()!!
                    val user = authResponse.getEffectiveUser()
                    if (authResponse.accessToken.isNullOrBlank() || user?.id.isNullOrBlank()) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = "Nie udało się utworzyć sesji Google. Spróbuj ponownie."
                            )
                        }
                        return@launch
                    }
                    persistAuthenticatedSession(authResponse, user)
                    val userName = user?.username ?: user?.email ?: "Użytkowniku"
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            successMessage = "Zalogowano przez Google. Witaj $userName!",
                            authenticatedUser = user,
                            token = authResponse.accessToken,
                            isServerConnected = true,
                            isSessionRestored = false
                        )
                    }
                } else {
                    val errorBody = response.errorBody()?.string()
                    val errorMsg = parseErrorMessage(errorBody)
                        ?: "Błąd logowania przez Google (kod ${response.code()})"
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
     * Generates a fresh PKCE pair, stores the verifier for the return callback, and returns
     * the Supabase Google OAuth authorize URL to launch in the browser.
     */
    fun startGoogleSignIn(): String {
        val verifier = generatePkceVerifier()
        pkceStore.saveVerifier(verifier)
        _uiState.update { it.copy(errorMessage = null, successMessage = null) }
        return buildGoogleOAuthUrl(computePkceChallenge(verifier))
    }

    /**
     * Handles `settlr://auth-callback` deep links returned from Google OAuth.
     * Unrelated links are ignored.
     */
    fun onOAuthCallbackLink(link: String?) {
        when (val parsed = parseOAuthCallbackLink(link)) {
            null -> return
            is OAuthCallbackLink.Failed -> {
                pkceStore.consumeVerifier()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = parsed.message,
                        successMessage = null
                    )
                }
            }
            is OAuthCallbackLink.Code -> {
                val verifier = pkceStore.consumeVerifier()
                if (verifier.isNullOrBlank()) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Sesja logowania Google wygasła. Spróbuj ponownie."
                        )
                    }
                    return
                }
                viewModelScope.launch {
                    _uiState.update { it.copy(isLoading = true, errorMessage = null, successMessage = null) }
                    try {
                        val response = apiService.exchangePkceCode(
                            SupabasePkceExchangeRequest(
                                authCode = parsed.authCode,
                                codeVerifier = verifier
                            )
                        )
                        if (response.isSuccessful && response.body() != null) {
                            val authResponse = response.body()!!
                            val user = authResponse.getEffectiveUser()
                            if (authResponse.accessToken.isNullOrBlank() || user?.id.isNullOrBlank()) {
                                _uiState.update {
                                    it.copy(
                                        isLoading = false,
                                        errorMessage = "Nie udało się utworzyć sesji Google. Spróbuj ponownie."
                                    )
                                }
                                return@launch
                            }
                            persistAuthenticatedSession(authResponse, user)
                            val userName = user?.username ?: user?.email ?: "Użytkowniku"
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    successMessage = "Zalogowano przez Google. Witaj $userName!",
                                    authenticatedUser = user,
                                    token = authResponse.accessToken,
                                    isServerConnected = true,
                                    isSessionRestored = false
                                )
                            }
                        } else {
                            val errorBody = response.errorBody()?.string()
                            val errorMsg = parseErrorMessage(errorBody)
                                ?: "Błąd logowania przez Google (kod ${response.code()})"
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
        SessionRefresher.clearSession(sessionStore)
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

    /** Signs out [userId] only while it is still the signed-in account, optionally saying why. */
    private fun logoutIfCurrent(userId: String, errorMessage: String? = null) {
        if (!SessionRefresher.clearSessionOf(sessionStore, userId)) return
        _uiState.update {
            if (it.authenticatedUser?.id != userId) {
                it
            } else {
                it.copy(
                    authenticatedUser = null,
                    token = null,
                    successMessage = null,
                    errorMessage = errorMessage,
                    isSessionRestored = false
                )
            }
        }
    }

    /**
     * Keeps the displayed name in Profile aligned with `public.users.display_name` / `username`
     * used across Groups, Activity, and Settlements.
     *
     * For Google-only accounts whose `public.users` row still holds the legacy e-mail prefix,
     * promotes the Google `full_name` into `public.users` via `update_my_account_profile`.
     */
    fun syncProfileNameFromCloud() {
        val currentUser = _uiState.value.authenticatedUser ?: return
        val userId = currentUser.id?.takeIf { it.isNotBlank() } ?: return
        val profileApi = profileApiService ?: return

        viewModelScope.launch {
            try {
                val profileResponse = executeWithAutoRefresh {
                    profileApi.getUserProfile(idFilter = "eq.$userId")
                }
                if (!profileResponse.isSuccessful) return@launch
                val remoteProfile = profileResponse.body()?.firstOrNull() ?: return@launch
                val remoteBestName = remoteProfile.bestName.trim()
                if (remoteBestName.isBlank()) return@launch

                val emailPrefix = currentUser.email?.substringBefore("@")?.trim().orEmpty()
                val googleFullName = (
                    (currentUser.userMetadata?.get("full_name") as? String)
                        ?: (currentUser.userMetadata?.get("name") as? String)
                    )?.trim()?.takeIf { it.isNotBlank() }

                val shouldPromoteGoogleName = !currentUser.hasPasswordAuth &&
                    googleFullName != null &&
                    emailPrefix.isNotBlank() &&
                    remoteBestName.equals(emailPrefix, ignoreCase = true) &&
                    !googleFullName.equals(remoteBestName, ignoreCase = true)

                val effectiveName = if (shouldPromoteGoogleName) {
                    val updateResp = executeWithAutoRefresh {
                        apiService.updateAccountProfile(
                            UpdateAccountProfileRpcRequest(newUsername = googleFullName!!)
                        )
                    }
                    if (updateResp.isSuccessful) googleFullName!! else remoteBestName
                } else {
                    remoteBestName
                }

                val latestUser = _uiState.value.authenticatedUser
                if (latestUser?.id != userId || latestUser.username == effectiveName) return@launch

                val updatedMetadata = (latestUser.userMetadata ?: emptyMap()) +
                    mapOf("username" to effectiveName, "display_name" to effectiveName)
                val mergedUser = SupabaseUser(
                    id = latestUser.id,
                    email = latestUser.email,
                    newEmail = latestUser.newEmail,
                    userMetadata = updatedMetadata,
                    appMetadata = latestUser.appMetadata,
                    createdAt = latestUser.createdAt
                )
                _uiState.update { state ->
                    if (state.authenticatedUser?.id == userId) state.copy(authenticatedUser = mergedUser) else state
                }
                sessionStore?.load()?.let { saved ->
                    if (saved.user.id == userId) {
                        sessionStore.save(saved.copy(user = mergedUser))
                    }
                }
            } catch (_: Exception) {
                // Best-effort sync; ignore offline errors
            }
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
        val requiresPassword = currentUser?.hasPasswordAuth != false
        val cleanName = newDisplayName.trim()

        if (cleanName.isBlank()) {
            onResult(Result.failure(IllegalArgumentException("Nazwa użytkownika nie może być pusta")))
            return
        }
        if (requiresPassword && currentPassword.isBlank()) {
            onResult(Result.failure(IllegalArgumentException("Podaj obecne hasło")))
            return
        }
        if (cleanName == currentUser?.username) {
            onResult(Result.success("Brak zmian do zapisania"))
            return
        }

        val currentEmail = currentUser?.email?.trim()
        if (requiresPassword && currentEmail.isNullOrBlank()) {
            onResult(Result.failure(IllegalStateException("Brak adresu e-mail dla bieżącego konta")))
            return
        }

        viewModelScope.launch {
            try {
                if (requiresPassword) {
                    reauthenticateWithCurrentPassword(currentEmail!!, currentPassword).onFailure { err ->
                        onResult(Result.failure(err))
                        return@launch
                    }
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
                    appMetadata = refreshedUser?.appMetadata,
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
        if (_uiState.value.authenticatedUser?.hasPasswordAuth == false) {
            onResult(Result.failure(IllegalStateException("Adres e-mail konta Google jest zarządzany przez Google")))
            return
        }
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
     * Deletes the signed-in account after confirming [currentPassword], or for Google-only accounts
     * a fresh [googleReauth] ID token of the same account; the server refuses while the user still
     * has unsettled balances. Then removes the avatar from Storage and logs out.
     */
    fun deleteAccount(
        currentPassword: String,
        googleReauth: GoogleIdTokenResult? = null,
        onResult: (Result<String>) -> Unit
    ) {
        val currentUser = _uiState.value.authenticatedUser
        val requiresPassword = currentUser?.hasPasswordAuth != false
        if (requiresPassword && currentPassword.isBlank()) {
            onResult(Result.failure(IllegalArgumentException("Podaj obecne hasło")))
            return
        }
        if (!requiresPassword && googleReauth == null) {
            onResult(Result.failure(IllegalArgumentException("Potwierdź usunięcie, wybierając swoje konto Google")))
            return
        }
        val currentEmail = currentUser?.email?.trim()
        val userId = currentUser?.id
        if (userId.isNullOrBlank() || (requiresPassword && currentEmail.isNullOrBlank())) {
            onResult(Result.failure(IllegalStateException("Brak adresu e-mail dla bieżącego konta")))
            return
        }
        viewModelScope.launch {
            try {
                val reauth = if (requiresPassword) {
                    reauthenticateWithCurrentPassword(currentEmail!!, currentPassword)
                } else {
                    reauthenticateWithGoogle(googleReauth!!, userId)
                }
                reauth.onFailure { err ->
                    onResult(Result.failure(err))
                    return@launch
                }
                val response = executeWithAutoRefresh { apiService.deleteMyAccount(emptyMap()) }
                if (response.isSuccessful) {
                    // After the account is gone, so a refused deletion keeps the photo. The access
                    // token stays valid until it expires, which is enough for this one request.
                    // The bucket is public, so a leftover file would stay online: a failure is
                    // only tolerated because the database no longer points to it.
                    runCatching { profileApiService?.deleteAvatar(userId) }
                    logoutIfCurrent(userId)
                    onResult(Result.success("Konto zostało usunięte"))
                } else {
                    val errorMsg = parseErrorMessage(response.errorBody()?.string()) ?: "Błąd usuwania konta (kod ${response.code()})"
                    onResult(Result.failure(Exception(translateSupabaseError(errorMsg))))
                }
            } catch (e: Exception) {
                onResult(Result.failure(Exception("Błąd połączenia: ${e.localizedMessage ?: "sprawdź połączenie z Internetem"}")))
            }
        }
    }

    /** E-mails a password reset link that opens the app ([PASSWORD_RESET_REDIRECT]). */
    fun requestPasswordReset(email: String, onResult: (Result<String>) -> Unit) {
        val cleanEmail = email.trim()
        if (!cleanEmail.contains("@") || !cleanEmail.substringAfter("@").contains(".")) {
            onResult(Result.failure(IllegalArgumentException("Podaj poprawny adres e-mail")))
            return
        }
        viewModelScope.launch {
            try {
                val response = apiService.recover(PASSWORD_RESET_REDIRECT, SupabaseRecoverRequest(cleanEmail))
                if (response.isSuccessful) {
                    // Same answer whether or not the account exists, so addresses cannot be probed
                    onResult(Result.success("Jeśli konto istnieje, wysłaliśmy link na $cleanEmail. Otwórz go na tym telefonie."))
                } else {
                    val errorMsg = parseErrorMessage(response.errorBody()?.string()) ?: "Błąd wysyłania linku (kod ${response.code()})"
                    onResult(Result.failure(Exception(translateSupabaseError(errorMsg))))
                }
            } catch (e: Exception) {
                onResult(Result.failure(Exception("Błąd połączenia: ${e.localizedMessage ?: "sprawdź połączenie z Internetem"}")))
            }
        }
    }

    /** Handles a link that opened the app; returns false when it is not a password reset link. */
    fun onPasswordRecoveryLink(link: String?): Boolean {
        when (val parsed = parsePasswordRecoveryLink(link)) {
            is PasswordRecoveryLink.Tokens -> _uiState.update { it.copy(passwordRecovery = parsed) }
            is PasswordRecoveryLink.Failed -> _uiState.update { it.copy(passwordRecovery = null, errorMessage = parsed.message) }
            null -> return false
        }
        return true
    }

    fun cancelPasswordRecovery() {
        _uiState.update { it.copy(passwordRecovery = null) }
    }

    /**
     * Sets [newPassword] with the recovery session from the reset link and signs that account in
     * (replacing any account signed in on this device). A failure leaves the current session untouched.
     */
    fun completePasswordReset(newPassword: String, confirmPassword: String, onResult: (Result<String>) -> Unit) {
        val recovery = _uiState.value.passwordRecovery
            ?: return onResult(Result.failure(IllegalStateException("Otwórz link z wiadomości e-mail jeszcze raz")))
        when {
            newPassword.length < MIN_PASSWORD_LENGTH ->
                return onResult(Result.failure(IllegalArgumentException("Nowe hasło musi mieć minimum $MIN_PASSWORD_LENGTH znaków")))
            newPassword != confirmPassword -> return onResult(Result.failure(IllegalArgumentException("Hasła nie są takie same")))
        }
        viewModelScope.launch {
            try {
                // Signed with the recovery session itself: the account signed in on this device (if any)
                // keeps working untouched until the new password is set
                val update = apiService.updateUser(
                    SupabaseUpdateUserRequest(password = newPassword),
                    authorization = "Bearer ${recovery.accessToken}"
                )
                val user = update.body()
                if (!update.isSuccessful || user?.id.isNullOrBlank()) {
                    val errorMsg = parseErrorMessage(update.errorBody()?.string()) ?: "Błąd zmiany hasła (kod ${update.code()})"
                    val message = if (update.code() == 401 || update.code() == 403) {
                        "Link do resetu hasła wygasł. Poproś o nowy."
                    } else {
                        translateSupabaseError(errorMsg)
                    }
                    onResult(Result.failure(Exception(message)))
                    return@launch
                }
                SessionRefresher.clearSession(sessionStore)
                persistAuthenticatedSession(
                    SupabaseAuthResponse(
                        accessToken = recovery.accessToken,
                        refreshToken = recovery.refreshToken,
                        expiresIn = recovery.expiresIn,
                        user = user
                    ),
                    user
                )
                _uiState.update {
                    it.copy(
                        authenticatedUser = user,
                        token = recovery.accessToken,
                        passwordRecovery = null,
                        errorMessage = null,
                        isSessionRestored = false
                    )
                }
                onResult(Result.success("Hasło zostało zmienione"))
            } catch (e: Exception) {
                onResult(Result.failure(Exception("Błąd połączenia: ${e.localizedMessage ?: "sprawdź połączenie z Internetem"}")))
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
        if (_uiState.value.authenticatedUser?.hasPasswordAuth == false) {
            onResult(Result.failure(IllegalStateException("To konto korzysta z logowania przez Google i nie posiada hasła")))
            return
        }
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
     * Confirms the identity of a Google-only account with a fresh ID token from the native account
     * sheet. The token must belong to [expectedUserId], so picking another Google account fails.
     */
    private suspend fun reauthenticateWithGoogle(
        google: GoogleIdTokenResult,
        expectedUserId: String
    ): Result<Unit> {
        val reauthResponse = apiService.signInWithIdToken(
            SupabaseIdTokenSignInRequest(
                provider = "google",
                idToken = google.idToken,
                nonce = google.rawNonce
            )
        )
        val reauthBody = reauthResponse.body()
        if (!reauthResponse.isSuccessful || reauthBody == null) {
            val errorBody = reauthResponse.errorBody()?.string()
            val msg = parseErrorMessage(errorBody)?.let(::translateSupabaseError)
                ?: "Nie udało się potwierdzić konta Google (kod ${reauthResponse.code()})"
            return Result.failure(Exception(msg))
        }
        val effectiveUser = reauthBody.getEffectiveUser()
        if (reauthBody.accessToken.isNullOrBlank() || effectiveUser?.id != expectedUserId) {
            // Signing in with a different Google account must not touch this account's session.
            return Result.failure(Exception("Wybierz konto Google, na które jesteś zalogowany"))
        }
        persistAuthenticatedSession(reauthBody, effectiveUser)
        _uiState.update {
            it.copy(
                authenticatedUser = effectiveUser,
                token = reauthBody.accessToken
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

        val refreshed = refreshSessionLocked(
            failedAccessToken = tokenBeforeCall,
            logoutOnUnauthorized = true
        )
        return if (refreshed) call() else firstResponse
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
        private const val INVALID_CREDENTIALS_MESSAGE = "Nieprawidłowy adres e-mail lub hasło"
        private const val MIN_PASSWORD_LENGTH = 8

        fun provideFactory(context: Context): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AuthViewModel(
                        sessionStore = AuthSessionPreferences.createStore(appContext),
                        pkceStore = SharedPrefsPkceStore(appContext)
                    ) as T
                }
            }
        }
    }
}
