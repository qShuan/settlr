package com.example.settlr.ui.viewmodels

import com.example.settlr.data.remote.AuthApiService
import com.example.settlr.data.remote.EmailForUsernameRequest
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.SupabaseAuthResponse
import com.example.settlr.data.remote.SupabaseLoginRequest
import com.example.settlr.data.remote.SupabaseRefreshTokenRequest
import com.example.settlr.data.remote.SupabaseSignUpRequest
import com.example.settlr.data.remote.SupabaseUser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.io.IOException

/**
 * Error paths and edge cases of [AuthViewModel] that the happy-path suite does not cover:
 * network failures, malformed error bodies, error translation, input trimming and double submit.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelEdgeCasesTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var api: ScriptedAuthApi
    private lateinit var viewModel: AuthViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        SessionManager.clear()
        api = ScriptedAuthApi()
        viewModel = AuthViewModel(apiService = api)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        SessionManager.clear()
    }

    private fun errorResponse(code: Int, body: String) =
        Response.error<SupabaseAuthResponse>(code, body.toResponseBody("application/json".toMediaType()))

    private fun loginError(body: String, code: Int = 400): String? {
        api.loginResult = { errorResponse(code, body) }
        viewModel.login("user@settlr.app", "pass")
        dispatcher.scheduler.advanceUntilIdle()
        return viewModel.uiState.value.errorMessage
    }

    private fun registerError(body: String, code: Int = 400): String? {
        api.signUpResult = { errorResponse(code, body) }
        viewModel.register("user", "user@settlr.app", "pass")
        dispatcher.scheduler.advanceUntilIdle()
        return viewModel.uiState.value.errorMessage
    }

    // ---------- login: validation ----------

    @Test
    fun login_whitespaceOnlyIdentifier_isRejectedWithoutNetworkCall() = runTest(dispatcher) {
        viewModel.login("   ", "password")
        assertEquals("Wprowadź login/e-mail oraz hasło", viewModel.uiState.value.errorMessage)
        assertEquals(0, api.loginCalls)
        assertEquals(0, api.emailLookups)
    }

    @Test
    fun login_whitespaceOnlyPassword_isRejectedWithoutNetworkCall() = runTest(dispatcher) {
        viewModel.login("user@settlr.app", "   ")
        assertEquals("Wprowadź login/e-mail oraz hasło", viewModel.uiState.value.errorMessage)
        assertEquals(0, api.loginCalls)
    }

    // ---------- login: input handling ----------

    @Test
    fun login_trimsEmailButKeepsPasswordUntouched() = runTest(dispatcher) {
        api.loginResult = { Response.success(SupabaseAuthResponse(accessToken = "t", user = SupabaseUser(id = "u"))) }

        viewModel.login("  user@settlr.app  ", " pa ss ")
        advanceUntilIdle()

        assertEquals("user@settlr.app", api.lastLogin?.email)
        assertEquals(" pa ss ", api.lastLogin?.password)
        assertEquals(0, api.emailLookups) // contains '@' so no username lookup
    }

    @Test
    fun login_trimsUsernameBeforeLookup() = runTest(dispatcher) {
        api.emailForUsername = { Response.success("found@settlr.app") }
        api.loginResult = { Response.success(SupabaseAuthResponse(accessToken = "t", user = SupabaseUser(id = "u"))) }

        viewModel.login("  wiktor  ", "pass")
        advanceUntilIdle()

        assertEquals("wiktor", api.lastLookup?.username)
        assertEquals("found@settlr.app", api.lastLogin?.email)
    }

    // ---------- login: failures ----------

    @Test
    fun login_usernameLookupHttpError_showsGenericCredentialsError() = runTest(dispatcher) {
        api.emailForUsername = { Response.error(500, "".toResponseBody("application/json".toMediaType())) }

        viewModel.login("someone", "pass")
        advanceUntilIdle()

        assertEquals("Nieprawidłowy adres e-mail/login lub hasło", viewModel.uiState.value.errorMessage)
        assertEquals(0, api.loginCalls)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun login_usernameLookupThrows_reportsConnectionError() = runTest(dispatcher) {
        api.emailForUsername = { throw IOException("lookup down") }

        viewModel.login("someone", "pass")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Błąd połączenia z Supabase: lookup down", state.errorMessage)
        assertEquals(false, state.isServerConnected)
        assertFalse(state.isLoading)
        assertEquals(0, api.loginCalls)
    }

    @Test
    fun login_networkException_reportsConnectionErrorAndKeepsSessionEmpty() = runTest(dispatcher) {
        api.loginResult = { throw IOException("timeout") }

        viewModel.login("user@settlr.app", "pass")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Błąd połączenia z Supabase: timeout", state.errorMessage)
        assertEquals(false, state.isServerConnected)
        assertFalse(state.isLoading)
        assertNull(state.authenticatedUser)
        assertNull(SessionManager.accessToken)
    }

    @Test
    fun login_exceptionWithoutMessage_usesFallbackText() = runTest(dispatcher) {
        api.loginResult = { throw IOException() }

        viewModel.login("user@settlr.app", "pass")
        advanceUntilIdle()

        assertEquals(
            "Błąd połączenia z Supabase: sprawdź połączenie z Internetem",
            viewModel.uiState.value.errorMessage
        )
    }

    @Test
    fun login_errorWithUnparsableBody_fallsBackToStatusCode() {
        assertEquals("Błąd logowania (kod 500)", loginError("<html>Bad gateway</html>", 500))
    }

    @Test
    fun login_errorWithEmptyBody_fallsBackToStatusCode() {
        assertEquals("Błąd logowania (kod 503)", loginError("", 503))
    }

    @Test
    fun login_errorWithoutKnownFields_fallsBackToStatusCode() {
        assertEquals("Błąd logowania (kod 400)", loginError("{\"foo\":\"bar\"}"))
    }

    @Test
    fun login_unknownServerMessage_isPassedThroughUntranslated() {
        assertEquals("Something exploded", loginError("{\"msg\":\"Something exploded\"}"))
    }

    @Test
    fun login_emailNotConfirmed_isTranslated() {
        assertEquals(
            "Adres e-mail nie został jeszcze potwierdzony. Kliknij link w wiadomości od nas.",
            loginError("{\"error_description\":\"Email not confirmed\"}")
        )
    }

    @Test
    fun login_errorTranslationIsCaseInsensitive() {
        assertEquals(
            "Nieprawidłowy adres e-mail/login lub hasło",
            loginError("{\"error\":\"INVALID LOGIN CREDENTIALS\"}")
        )
    }

    @Test
    fun login_successfulResponseWithNullBody_isTreatedAsFailure() = runTest(dispatcher) {
        api.loginResult = { Response.success<SupabaseAuthResponse>(null) }

        viewModel.login("user@settlr.app", "pass")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Błąd logowania (kod 200)", state.errorMessage)
        assertNull(state.authenticatedUser)
        assertNull(SessionManager.accessToken)
    }

    @Test
    fun login_failureDoesNotTouchExistingSession() = runTest(dispatcher) {
        SessionManager.setSession("old-token", "old-user")
        api.loginResult = { errorResponse(400, "{\"msg\":\"Invalid login credentials\"}") }

        viewModel.login("user@settlr.app", "bad")
        advanceUntilIdle()

        assertEquals("old-token", SessionManager.accessToken)
        assertEquals("old-user", SessionManager.currentUserId)
    }

    // ---------- login: success details ----------

    @Test
    fun login_success_clearsPreviousErrorAndMarksServerConnected() = runTest(dispatcher) {
        viewModel.login("", "")
        assertNotNull(viewModel.uiState.value.errorMessage)

        api.loginResult = {
            Response.success(SupabaseAuthResponse(accessToken = "t", user = SupabaseUser(id = "u", email = "a@b.pl")))
        }
        viewModel.login("a@b.pl", "pass")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull(state.errorMessage)
        assertEquals(true, state.isServerConnected)
        assertEquals("Zalogowano pomyślnie. Witaj a!", state.successMessage)
    }

    @Test
    fun login_successWithoutUser_greetsGenericallyAndStoresNullUserId() = runTest(dispatcher) {
        api.loginResult = { Response.success(SupabaseAuthResponse(accessToken = "only-token")) }

        viewModel.login("user@settlr.app", "pass")
        advanceUntilIdle()

        assertEquals("Zalogowano pomyślnie. Witaj Użytkowniku!", viewModel.uiState.value.successMessage)
        assertEquals("only-token", SessionManager.accessToken)
        assertNull(SessionManager.currentUserId)
    }

    @Test
    fun login_secondCallWhileFirstInFlight_isIgnored() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        api.loginGate = gate
        api.loginResult = { Response.success(SupabaseAuthResponse(accessToken = "t", user = SupabaseUser(id = "u"))) }

        viewModel.login("user@settlr.app", "pass")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isLoading)

        viewModel.login("user@settlr.app", "pass")
        advanceUntilIdle()

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, api.loginCalls)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    // ---------- register ----------

    @Test
    fun register_whitespaceOnlyFields_areRejected() = runTest(dispatcher) {
        viewModel.register("   ", "a@b.pl", "pass")
        assertEquals("Wszystkie pola są wymagane", viewModel.uiState.value.errorMessage)

        viewModel.register("user", "   ", "pass")
        assertEquals("Wszystkie pola są wymagane", viewModel.uiState.value.errorMessage)

        viewModel.register("user", "a@b.pl", "   ")
        assertEquals("Wszystkie pola są wymagane", viewModel.uiState.value.errorMessage)

        assertEquals(0, api.signUpCalls)
    }

    @Test
    fun register_trimsUsernameAndEmail_andSendsUsernameMetadata() = runTest(dispatcher) {
        api.signUpResult = { Response.success(SupabaseAuthResponse(user = SupabaseUser(id = "u"))) }

        viewModel.register("  tester  ", "  t@settlr.app  ", "  secret  ")
        advanceUntilIdle()

        val request = api.lastSignUp!!
        assertEquals("t@settlr.app", request.email)
        assertEquals("  secret  ", request.password)
        assertEquals("tester", request.data?.get("username"))
        assertEquals("tester", request.data?.get("display_name"))
    }

    @Test
    fun register_blankAccessToken_isTreatedAsEmailConfirmationRequired() = runTest(dispatcher) {
        api.signUpResult = {
            Response.success(SupabaseAuthResponse(accessToken = "  ", user = SupabaseUser(id = "u")))
        }

        viewModel.register("user", "a@b.pl", "pass")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull(state.authenticatedUser)
        assertNull(SessionManager.accessToken)
        assertTrue(state.successMessage!!.contains("Potwierdź adres e-mail"))
    }

    @Test
    fun register_networkException_reportsConnectionError() = runTest(dispatcher) {
        api.signUpResult = { throw IOException("no route") }

        viewModel.register("user", "a@b.pl", "pass")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Błąd połączenia z Supabase: no route", state.errorMessage)
        assertEquals(false, state.isServerConnected)
        assertFalse(state.isLoading)
    }

    @Test
    fun register_errorTranslations() {
        assertEquals("Hasło musi mieć minimum 6 znaków", registerError("{\"msg\":\"Password should be at least 6 characters\"}", 422))
        assertEquals(
            "Przekroczono limit wysyłania wiadomości e-mail. Spróbuj ponownie za chwilę.",
            registerError("{\"msg\":\"email rate limit exceeded\"}", 429)
        )
        assertEquals(
            "Przekroczono limit wysyłania wiadomości e-mail. Spróbuj ponownie za chwilę.",
            registerError("{\"error_code\":\"x\",\"msg\":\"over_email_send_rate_limit\"}", 429)
        )
        assertEquals("Podany adres e-mail jest nieprawidłowy", registerError("{\"msg\":\"Email address \\\"x\\\" is invalid\"}", 400))
        assertEquals("Podany adres e-mail jest nieprawidłowy", registerError("{\"msg\":\"email_address_invalid\"}", 400))
    }

    @Test
    fun register_errorWithUnparsableBody_fallsBackToStatusCode() {
        assertEquals("Błąd rejestracji (kod 502)", registerError("not json at all", 502))
    }

    @Test
    fun register_successWithNullBody_isTreatedAsFailure() = runTest(dispatcher) {
        api.signUpResult = { Response.success<SupabaseAuthResponse>(null) }

        viewModel.register("user", "a@b.pl", "pass")
        advanceUntilIdle()

        assertEquals("Błąd rejestracji (kod 200)", viewModel.uiState.value.errorMessage)
        assertNull(SessionManager.accessToken)
    }

    @Test
    fun register_secondCallWhileFirstInFlight_isIgnored() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        api.signUpGate = gate
        api.signUpResult = { Response.success(SupabaseAuthResponse(user = SupabaseUser(id = "u"))) }

        viewModel.register("user", "a@b.pl", "pass")
        advanceUntilIdle()
        viewModel.register("user", "a@b.pl", "pass")
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, api.signUpCalls)
    }

    @Test
    fun register_newAttemptClearsPreviousError() = runTest(dispatcher) {
        api.signUpResult = { errorResponse(400, "{\"msg\":\"User already registered\"}") }
        viewModel.register("user", "a@b.pl", "pass")
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.errorMessage)

        api.signUpResult = { Response.success(SupabaseAuthResponse(accessToken = "t", user = SupabaseUser(id = "u"))) }
        viewModel.register("user", "a@b.pl", "pass")
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals("Konto zostało pomyślnie utworzone!", viewModel.uiState.value.successMessage)
    }

    // ---------- logout / health ----------

    @Test
    fun logout_afterLogin_clearsMessagesAndKeepsServerStatus() = runTest(dispatcher) {
        api.loginResult = { Response.success(SupabaseAuthResponse(accessToken = "t", user = SupabaseUser(id = "u"))) }
        viewModel.login("a@b.pl", "pass")
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.successMessage)

        viewModel.logout()

        val state = viewModel.uiState.value
        assertNull(state.authenticatedUser)
        assertNull(state.token)
        assertNull(state.successMessage)
        assertNull(state.errorMessage)
        assertEquals(true, state.isServerConnected)
        assertNull(SessionManager.accessToken)
    }

    @Test
    fun logout_whenNotLoggedIn_isHarmless() = runTest(dispatcher) {
        viewModel.logout()
        assertNull(viewModel.uiState.value.authenticatedUser)
        assertNull(SessionManager.accessToken)
    }

    @Test
    fun checkServerHealth_unsuccessfulResponse_marksDisconnected() = runTest(dispatcher) {
        api.healthResult = { Response.error(503, "".toResponseBody("application/json".toMediaType())) }

        viewModel.checkServerHealth()
        advanceUntilIdle()

        assertEquals(false, viewModel.uiState.value.isServerConnected)
    }

    @Test
    fun checkServerHealth_exception_marksDisconnected() = runTest(dispatcher) {
        api.healthResult = { throw IOException("offline") }

        viewModel.checkServerHealth()
        advanceUntilIdle()

        assertEquals(false, viewModel.uiState.value.isServerConnected)
    }

    @Test
    fun initialState_isIdle() {
        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
        assertNull(state.successMessage)
        assertNull(state.authenticatedUser)
        assertNull(state.token)
        assertNull(state.isServerConnected)
    }
}

/** Scriptable [AuthApiService]: each endpoint is a lambda, optionally blocked on a gate. */
private class ScriptedAuthApi : AuthApiService {
    var healthResult: () -> Response<Map<String, Any>> = { Response.success(emptyMap()) }
    var signUpResult: () -> Response<SupabaseAuthResponse> = { Response.success(SupabaseAuthResponse()) }
    var loginResult: () -> Response<SupabaseAuthResponse> = { Response.success(SupabaseAuthResponse()) }
    var refreshResult: () -> Response<SupabaseAuthResponse> = { Response.success(SupabaseAuthResponse()) }
    var emailForUsername: () -> Response<String?> = { Response.success(null) }

    var loginGate: CompletableDeferred<Unit>? = null
    var signUpGate: CompletableDeferred<Unit>? = null

    var loginCalls = 0
    var signUpCalls = 0
    var emailLookups = 0
    var lastLogin: SupabaseLoginRequest? = null
    var lastSignUp: SupabaseSignUpRequest? = null
    var lastLookup: EmailForUsernameRequest? = null

    override suspend fun healthCheck() = healthResult()

    override suspend fun signUp(request: SupabaseSignUpRequest): Response<SupabaseAuthResponse> {
        signUpCalls++
        lastSignUp = request
        signUpGate?.await()
        return signUpResult()
    }

    override suspend fun login(request: SupabaseLoginRequest): Response<SupabaseAuthResponse> {
        loginCalls++
        lastLogin = request
        loginGate?.await()
        return loginResult()
    }

    override suspend fun refreshToken(request: SupabaseRefreshTokenRequest): Response<SupabaseAuthResponse> {
        return refreshResult()
    }

    override suspend fun emailForUsername(request: EmailForUsernameRequest): Response<String?> {
        emailLookups++
        lastLookup = request
        return emailForUsername()
    }

    override suspend fun updateUser(
        request: com.example.settlr.data.remote.SupabaseUpdateUserRequest
    ): Response<com.example.settlr.data.remote.SupabaseUser> {
        return Response.success(com.example.settlr.data.remote.SupabaseUser())
    }

    override suspend fun changeMyEmail(
        request: com.example.settlr.data.remote.ChangeEmailRpcRequest
    ): Response<Void> {
        return Response.success(null)
    }

    override suspend fun updateAccountProfile(
        request: com.example.settlr.data.remote.UpdateAccountProfileRpcRequest
    ): Response<Void> {
        return Response.success(null)
    }
}
