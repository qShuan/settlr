package com.example.settlr.ui.viewmodels

import com.example.settlr.data.remote.AuthApiService
import com.example.settlr.data.remote.UpdateAccountProfileRpcRequest
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.SupabaseAuthResponse
import com.example.settlr.data.remote.SupabaseLoginRequest
import com.example.settlr.data.remote.SupabaseRefreshTokenRequest
import com.example.settlr.data.remote.SupabaseSignUpRequest
import com.example.settlr.data.remote.SupabaseUpdateUserRequest
import com.example.settlr.data.remote.SupabaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    private lateinit var fakeProfileApi: com.example.settlr.fakes.FakeProfileApiService

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeApiService: FakeAuthApiService
    private lateinit var viewModel: AuthViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        SessionManager.clear()
        fakeApiService = FakeAuthApiService()
        fakeProfileApi = com.example.settlr.fakes.FakeProfileApiService()
        viewModel = AuthViewModel(apiService = fakeApiService, profileApiService = fakeProfileApi)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        SessionManager.clear()
    }

    @Test
    fun login_blankIdentifierOrPassword_setsErrorMessageImmediately() = runTest(testDispatcher) {
        viewModel.login("", "password123")
        assertEquals("Wprowadź adres e-mail oraz hasło", viewModel.uiState.value.errorMessage)
        assertFalse(fakeApiService.loginCalled)

        viewModel.login("user@settlr.app", "")
        assertEquals("Wprowadź adres e-mail oraz hasło", viewModel.uiState.value.errorMessage)
        assertFalse(fakeApiService.loginCalled)
    }

    @Test
    fun login_withEmail_success_updatesUiStateAndSessionManager() = runTest(testDispatcher) {
        val user = SupabaseUser(id = "user-1", email = "test@settlr.app", userMetadata = mapOf("username" to "tester"))
        fakeApiService.loginResult = Response.success(
            SupabaseAuthResponse(
                accessToken = "valid.jwt.token",
                user = user
            )
        )

        viewModel.login("test@settlr.app", "Secret123")
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
        assertNotNull(state.successMessage)
        assertEquals("valid.jwt.token", state.token)
        assertEquals("user-1", state.authenticatedUser?.id)
        assertEquals("valid.jwt.token", SessionManager.accessToken)
        assertEquals("user-1", SessionManager.currentUserId)
    }

    @Test
    fun login_withUsernameWithoutAtSign_rejectsWithoutCallingApi() = runTest(testDispatcher) {
        viewModel.login("wiktor", "password")
        testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(fakeApiService.loginCalled)
        assertEquals("Zaloguj się używając adresu e-mail", viewModel.uiState.value.errorMessage)
        assertNull(SessionManager.accessToken)
    }

    @Test
    fun login_failureResponse_translatesSupabaseErrorMessage() = runTest(testDispatcher) {
        val errorJson = "{\"msg\":\"Invalid login credentials\"}"
        fakeApiService.loginResult = Response.error(
            400,
            errorJson.toResponseBody("application/json".toMediaType())
        )

        viewModel.login("user@settlr.app", "wrong_pass")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("Nieprawidłowy adres e-mail lub hasło", viewModel.uiState.value.errorMessage)
        assertNull(viewModel.uiState.value.token)
    }

    @Test
    fun register_blankFields_setsErrorMessageImmediately() = runTest(testDispatcher) {
        viewModel.register("", "test@settlr.app", "pass123")
        assertEquals("Wszystkie pola są wymagane", viewModel.uiState.value.errorMessage)
        assertFalse(fakeApiService.signUpCalled)

        viewModel.register("user", "", "pass123")
        assertEquals("Wszystkie pola są wymagane", viewModel.uiState.value.errorMessage)
        assertFalse(fakeApiService.signUpCalled)

        viewModel.register("user", "test@settlr.app", "")
        assertEquals("Wszystkie pola są wymagane", viewModel.uiState.value.errorMessage)
        assertFalse(fakeApiService.signUpCalled)
    }

    @Test
    fun register_successWithEmailConfirmationRequired_informsUser() = runTest(testDispatcher) {
        // Supabase returns user without access_token when email confirmation is required
        val user = SupabaseUser(id = "unconfirmed-user", email = "new@settlr.app")
        fakeApiService.signUpResult = Response.success(
            SupabaseAuthResponse(accessToken = null, user = user)
        )

        viewModel.register("newbie", "new@settlr.app", "SecurePass1")
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
        assertTrue(state.successMessage?.contains("Potwierdź adres e-mail") == true)
        assertNull(state.authenticatedUser)
        assertNull(SessionManager.accessToken)
    }

    @Test
    fun register_successWithoutConfirmation_setsSessionImmediately() = runTest(testDispatcher) {
        val user = SupabaseUser(id = "confirmed-user", email = "instant@settlr.app")
        fakeApiService.signUpResult = Response.success(
            SupabaseAuthResponse(accessToken = "instant-token", user = user)
        )

        viewModel.register("instant", "instant@settlr.app", "SecurePass1")
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("confirmed-user", state.authenticatedUser?.id)
        assertEquals("instant-token", state.token)
        assertEquals("instant-token", SessionManager.accessToken)
    }

    @Test
    fun register_failure_translatesUserAlreadyRegistered() = runTest(testDispatcher) {
        val errorJson = "{\"message\":\"User already registered\"}"
        fakeApiService.signUpResult = Response.error(
            400,
            errorJson.toResponseBody("application/json".toMediaType())
        )

        viewModel.register("dup", "existing@settlr.app", "Pass1234")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("Użytkownik z tym adresem e-mail jest już zarejestrowany", viewModel.uiState.value.errorMessage)
    }

    @Test
    fun logout_clearsSessionAndState() = runTest(testDispatcher) {
        SessionManager.setSession("dummy.token", "user-123")

        viewModel.logout()

        assertNull(SessionManager.accessToken)
        assertNull(SessionManager.currentUserId)
        assertNull(viewModel.uiState.value.authenticatedUser)
        assertNull(viewModel.uiState.value.token)
    }

    @Test
    fun clearMessages_resetsErrorAndSuccess() = runTest(testDispatcher) {
        viewModel.login("", "")
        assertNotNull(viewModel.uiState.value.errorMessage)

        viewModel.clearMessages()
        assertNull(viewModel.uiState.value.errorMessage)
        assertNull(viewModel.uiState.value.successMessage)
    }

    @Test
    fun checkServerHealth_updatesIsServerConnected() = runTest(testDispatcher) {
        fakeApiService.healthResult = Response.success(mapOf("status" to "ok"))

        viewModel.checkServerHealth()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(true, viewModel.uiState.value.isServerConnected)
    }

    @Test
    fun updateAccountProfile_blankNameOrPassword_failsWithoutApiCall() = runTest(testDispatcher) {
        var nameResult: Result<String>? = null
        viewModel.updateAccountProfile(newDisplayName = "   ", currentPassword = "secret123") { nameResult = it }
        assertTrue(nameResult?.isFailure == true)
        assertFalse(fakeApiService.loginCalled)
        assertFalse(fakeApiService.updateAccountProfileCalled)
        assertFalse(fakeApiService.updateUserCalled)

        var blankPassResult: Result<String>? = null
        viewModel.updateAccountProfile(newDisplayName = "NewName", currentPassword = "   ") { blankPassResult = it }
        assertTrue(blankPassResult?.isFailure == true)
        assertFalse(fakeApiService.loginCalled)
        assertFalse(fakeApiService.updateAccountProfileCalled)
    }

    @Test
    fun updateAccountProfile_wrongCurrentPassword_failsWithoutUpdatingProfile() = runTest(testDispatcher) {
        val vm = AuthViewModel(apiService = fakeApiService, profileApiService = null)
        val initialUser = SupabaseUser(
            id = "u-1",
            email = "old@settlr.app",
            userMetadata = mapOf("username" to "OldName", "display_name" to "OldName")
        )
        fakeApiService.loginResult = Response.success(
            SupabaseAuthResponse(accessToken = "tok", user = initialUser)
        )
        vm.login("old@settlr.app", "secret123")
        testDispatcher.scheduler.advanceUntilIdle()
        fakeApiService.loginCalled = false

        fakeApiService.loginResult = Response.error(
            400,
            "{\"msg\":\"Invalid login credentials\"}".toResponseBody("application/json".toMediaType())
        )

        var updateResult: Result<String>? = null
        vm.updateAccountProfile(newDisplayName = "NewName", currentPassword = "WrongPassword") {
            updateResult = it
        }
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(fakeApiService.loginCalled)
        assertFalse(fakeApiService.updateAccountProfileCalled)
        assertTrue(updateResult?.isFailure == true)
        assertEquals("Obecne hasło jest nieprawidłowe", updateResult?.exceptionOrNull()?.message)
        assertEquals("OldName", vm.uiState.value.authenticatedUser?.username)
    }

    @Test
    fun updateAccountProfile_nameSuccess_updatesAuthenticatedUserWithoutTouchingEmail() = runTest(testDispatcher) {
        val vm = AuthViewModel(apiService = fakeApiService, profileApiService = null)
        val initialUser = SupabaseUser(
            id = "u-1",
            email = "old@settlr.app",
            userMetadata = mapOf("username" to "OldName", "display_name" to "OldName")
        )
        fakeApiService.loginResult = Response.success(
            SupabaseAuthResponse(accessToken = "tok", user = initialUser)
        )
        vm.login("old@settlr.app", "secret123")
        testDispatcher.scheduler.advanceUntilIdle()

        fakeApiService.updateAccountProfileResult = Response.success(null)

        var updateResult: Result<String>? = null
        vm.updateAccountProfile(newDisplayName = "NewName", currentPassword = "secret123") {
            updateResult = it
        }
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(fakeApiService.updateAccountProfileCalled)
        assertEquals("NewName", fakeApiService.lastUpdateAccountProfileRequest?.newUsername)
        assertTrue(updateResult?.isSuccess == true)
        assertEquals("NewName", vm.uiState.value.authenticatedUser?.username)
        assertEquals("old@settlr.app", vm.uiState.value.authenticatedUser?.email)
    }

    @Test
    fun updateAccountProfile_duplicateUsername_failsWithoutMutatingLocalState() = runTest(testDispatcher) {
        val vm = AuthViewModel(apiService = fakeApiService, profileApiService = null)
        val initialUser = SupabaseUser(
            id = "u-1",
            email = "old@settlr.app",
            userMetadata = mapOf("username" to "OldName", "display_name" to "OldName")
        )
        fakeApiService.loginResult = Response.success(
            SupabaseAuthResponse(accessToken = "tok", user = initialUser)
        )
        vm.login("old@settlr.app", "secret123")
        testDispatcher.scheduler.advanceUntilIdle()

        fakeApiService.updateAccountProfileResult = Response.error(
            409,
            "{\"message\":\"username_exists\"}".toResponseBody("application/json".toMediaType())
        )

        var updateResult: Result<String>? = null
        vm.updateAccountProfile(newDisplayName = "TakenName", currentPassword = "secret123") {
            updateResult = it
        }
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(updateResult?.isFailure == true)
        assertEquals("Ta nazwa użytkownika jest już zajęta", updateResult?.exceptionOrNull()?.message)
        assertEquals("OldName", vm.uiState.value.authenticatedUser?.username)
        assertEquals("old@settlr.app", vm.uiState.value.authenticatedUser?.email)
    }

    @Test
    fun updateEmail_requiresCurrentPasswordAndUsesAuthVerification() = runTest(testDispatcher) {
        val vm = AuthViewModel(apiService = fakeApiService, profileApiService = null)
        fakeApiService.loginResult = Response.success(
            SupabaseAuthResponse(
                accessToken = "tok-initial",
                user = SupabaseUser(id = "u-1", email = "old@settlr.app")
            )
        )
        vm.login("old@settlr.app", "OldPass123")
        testDispatcher.scheduler.advanceUntilIdle()
        fakeApiService.loginCalled = false

        // Blank password rejected before any API call
        var blankPassResult: Result<String>? = null
        vm.updateEmail("new@settlr.app", "") { blankPassResult = it }
        assertTrue(blankPassResult?.isFailure == true)
        assertFalse(fakeApiService.loginCalled)
        assertFalse(fakeApiService.updateUserCalled)

        // Invalid email rejected before any API call
        var invalidEmailResult: Result<String>? = null
        vm.updateEmail("invalid-email", "OldPass123") { invalidEmailResult = it }
        assertTrue(invalidEmailResult?.isFailure == true)
        assertFalse(fakeApiService.loginCalled)
        assertFalse(fakeApiService.updateUserCalled)

        // Same email rejected before any API call
        var sameEmailResult: Result<String>? = null
        vm.updateEmail("OLD@settlr.app", "OldPass123") { sameEmailResult = it }
        assertTrue(sameEmailResult?.isFailure == true)
        assertFalse(fakeApiService.loginCalled)
        assertFalse(fakeApiService.updateUserCalled)

        // Wrong current password fails re-authentication without calling PUT /auth/v1/user
        fakeApiService.loginResult = Response.error(
            400,
            "{\"msg\":\"Invalid login credentials\"}".toResponseBody("application/json".toMediaType())
        )
        var wrongPassResult: Result<String>? = null
        vm.updateEmail("new@settlr.app", "WrongPass") { wrongPassResult = it }
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(fakeApiService.loginCalled)
        assertFalse(fakeApiService.updateUserCalled)
        assertEquals("Obecne hasło jest nieprawidłowe", wrongPassResult?.exceptionOrNull()?.message)
        assertEquals("old@settlr.app", vm.uiState.value.authenticatedUser?.email)

        // Valid re-authentication calls PUT /auth/v1/user and keeps old email while confirmation is pending
        fakeApiService.loginResult = Response.success(
            SupabaseAuthResponse(
                accessToken = "tok-fresh",
                user = SupabaseUser(id = "u-1", email = "old@settlr.app")
            )
        )
        fakeApiService.updateUserResult = Response.success(
            SupabaseUser(id = "u-1", email = "old@settlr.app", newEmail = "new@settlr.app")
        )
        var pendingConfirmResult: Result<String>? = null
        vm.updateEmail("  New@Settlr.app ", "OldPass123") { pendingConfirmResult = it }
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(fakeApiService.updateUserCalled)
        assertFalse(fakeApiService.updateAccountProfileCalled)
        assertEquals("new@settlr.app", fakeApiService.lastUpdateUserRequest?.email)
        assertTrue(pendingConfirmResult?.isSuccess == true)
        assertTrue(pendingConfirmResult?.getOrNull()?.contains("potwierdzający") == true)
        assertEquals("old@settlr.app", vm.uiState.value.authenticatedUser?.email)
    }

    @Test
    fun updateEmail_serverErrorDoesNotMutateLocalStateAndTranslatesError() = runTest(testDispatcher) {
        val vm = AuthViewModel(apiService = fakeApiService, profileApiService = null)
        fakeApiService.loginResult = Response.success(
            SupabaseAuthResponse(
                accessToken = "tok",
                user = SupabaseUser(id = "u-1", email = "old@settlr.app")
            )
        )
        vm.login("old@settlr.app", "OldPass123")
        testDispatcher.scheduler.advanceUntilIdle()

        fakeApiService.updateUserResult = Response.error(
            422,
            "{\"message\":\"Redirect URL is invalid\"}".toResponseBody("application/json".toMediaType())
        )

        var updateResult: Result<String>? = null
        vm.updateEmail("jan.kowalski@gmail.com", "OldPass123") { updateResult = it }
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(updateResult?.isFailure == true)
        assertEquals("Redirect URL is invalid", updateResult?.exceptionOrNull()?.message)
        assertEquals("old@settlr.app", vm.uiState.value.authenticatedUser?.email)
    }

    @Test
    fun updatePassword_validationAndReauthAndSuccess_behavesCorrectly() = runTest(testDispatcher) {
        val vm = AuthViewModel(apiService = fakeApiService, profileApiService = null)
        fakeApiService.loginResult = Response.success(
            SupabaseAuthResponse(
                accessToken = "tok-initial",
                user = SupabaseUser(id = "u-1", email = "user@settlr.app")
            )
        )
        vm.login("user@settlr.app", "OldPass123")
        testDispatcher.scheduler.advanceUntilIdle()
        fakeApiService.loginCalled = false

        var blankCurrent: Result<String>? = null
        vm.updatePassword("", "NewPass123", "NewPass123") { blankCurrent = it }
        assertTrue(blankCurrent?.isFailure == true)
        assertFalse(fakeApiService.loginCalled)
        assertFalse(fakeApiService.updateUserCalled)

        var shortResult: Result<String>? = null
        vm.updatePassword("OldPass123", "1234567", "1234567") { shortResult = it }
        assertTrue(shortResult?.isFailure == true)
        assertFalse(fakeApiService.updateUserCalled)

        var sameResult: Result<String>? = null
        vm.updatePassword("OldPass123", "OldPass123", "OldPass123") { sameResult = it }
        assertTrue(sameResult?.isFailure == true)
        assertFalse(fakeApiService.updateUserCalled)

        var mismatchResult: Result<String>? = null
        vm.updatePassword("OldPass123", "NewPass123", "OtherPass123") { mismatchResult = it }
        assertTrue(mismatchResult?.isFailure == true)
        assertFalse(fakeApiService.updateUserCalled)

        // Wrong current password fails re-authentication without calling updateUser
        fakeApiService.loginResult = Response.error(
            400,
            "{\"msg\":\"Invalid login credentials\"}".toResponseBody("application/json".toMediaType())
        )
        var wrongCurrentResult: Result<String>? = null
        vm.updatePassword("WrongOld1", "NewPass123", "NewPass123") { wrongCurrentResult = it }
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(fakeApiService.loginCalled)
        assertFalse(fakeApiService.updateUserCalled)
        assertEquals("Obecne hasło jest nieprawidłowe", wrongCurrentResult?.exceptionOrNull()?.message)

        // Valid re-authentication succeeds and updates password
        fakeApiService.loginResult = Response.success(
            SupabaseAuthResponse(
                accessToken = "tok-fresh",
                user = SupabaseUser(id = "u-1", email = "user@settlr.app")
            )
        )
        fakeApiService.updateUserResult = Response.success(SupabaseUser(id = "u-1", email = "user@settlr.app"))
        var successResult: Result<String>? = null
        vm.updatePassword("OldPass123", "NewPass123", "NewPass123") { successResult = it }
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(fakeApiService.updateUserCalled)
        assertEquals("NewPass123", fakeApiService.lastUpdateUserRequest?.password)
        assertTrue(successResult?.isSuccess == true)
    }

    // Done above in updateEmail_serverErrorDoesNotMutateLocalStateAndTranslatesError

    // ---------- password reset ----------

    @Test
    fun requestPasswordReset_invalidEmail_failsWithoutCallingServer() = runTest(testDispatcher) {
        var result: Result<String>? = null
        viewModel.requestPasswordReset("nie-email") { result = it }

        assertTrue(result!!.isFailure)
        assertTrue(fakeApiService.recoverRequests.isEmpty())
    }

    @Test
    fun requestPasswordReset_sendsTrimmedEmailWithAppRedirect() = runTest(testDispatcher) {
        var result: Result<String>? = null
        viewModel.requestPasswordReset("  jan@settlr.app ") { result = it }
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(result!!.isSuccess)
        assertEquals("jan@settlr.app", fakeApiService.recoverRequests.single().email)
        assertEquals("settlr://reset-password", fakeApiService.recoverRedirects.single())
    }

    private val recoveryLink =
        "settlr://reset-password#access_token=recovery.jwt&expires_in=3600&refresh_token=r1&token_type=bearer&type=recovery"

    @Test
    fun recoveryLink_thenNewPassword_setsPasswordAndSignsIn() = runTest(testDispatcher) {
        fakeApiService.updateUserResult = Response.success(SupabaseUser(id = "user-1", email = "jan@settlr.app"))

        assertTrue(viewModel.onPasswordRecoveryLink(recoveryLink))
        assertEquals("recovery.jwt", viewModel.uiState.value.passwordRecovery?.accessToken)

        var result: Result<String>? = null
        viewModel.completePasswordReset("NoweHaslo1", "NoweHaslo1") { result = it }
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(result!!.isSuccess)
        assertEquals("NoweHaslo1", fakeApiService.lastUpdateUserRequest?.password)
        val state = viewModel.uiState.value
        assertEquals("user-1", state.authenticatedUser?.id)
        assertNull(state.passwordRecovery)
        assertEquals("recovery.jwt", SessionManager.accessToken)
    }

    @Test
    fun recoveryLink_passwordUpdateRejected_keepsPreviousSessionAndRecoveryOpen() = runTest(testDispatcher) {
        SessionManager.setSession("previous.jwt", "someone")
        fakeApiService.updateUserResult = Response.error(401, "{}".toResponseBody())
        viewModel.onPasswordRecoveryLink(recoveryLink)
        var result: Result<String>? = null

        viewModel.completePasswordReset("NoweHaslo1", "NoweHaslo1") { result = it }
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("Link do resetu hasła wygasł. Poproś o nowy.", result!!.exceptionOrNull()?.message)
        assertEquals("previous.jwt", SessionManager.accessToken)
        assertNull(viewModel.uiState.value.authenticatedUser)
    }

    @Test
    fun completePasswordReset_signsTheRequestWithTheRecoveryToken_withoutTouchingTheCurrentSession() = runTest(testDispatcher) {
        SessionManager.setSession("previous.jwt", "someone")
        var tokenDuringRequest: String? = null
        fakeApiService.onUpdateUser = { tokenDuringRequest = SessionManager.accessToken }
        fakeApiService.updateUserResult = Response.error(422, "{}".toResponseBody())
        viewModel.onPasswordRecoveryLink(recoveryLink)

        viewModel.completePasswordReset("NoweHaslo1", "NoweHaslo1") { }
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("Bearer recovery.jwt", fakeApiService.lastUpdateUserAuthorization)
        // Requests of the signed-in account running meanwhile keep their own token
        assertEquals("previous.jwt", tokenDuringRequest)
        assertEquals("previous.jwt", SessionManager.accessToken)
    }

    @Test
    fun completePasswordReset_mismatchedPasswords_doesNotCallServer() = runTest(testDispatcher) {
        viewModel.onPasswordRecoveryLink(recoveryLink)
        var result: Result<String>? = null

        viewModel.completePasswordReset("NoweHaslo1", "Inne12345") { result = it }

        assertEquals("Hasła nie są takie same", result!!.exceptionOrNull()?.message)
        assertFalse(fakeApiService.updateUserCalled)
    }

    @Test
    fun expiredRecoveryLink_showsMessageWithoutRecoverySession() {
        assertTrue(viewModel.onPasswordRecoveryLink("settlr://reset-password#error=access_denied&error_code=otp_expired&error_description=Email+link+is+invalid"))

        assertNull(viewModel.uiState.value.passwordRecovery)
        assertEquals("Link do resetu hasła wygasł lub został już użyty. Poproś o nowy.", viewModel.uiState.value.errorMessage)
    }

    // ---------- account deletion ----------

    private fun signIn() {
        fakeApiService.loginResult = Response.success(
            SupabaseAuthResponse(accessToken = "valid.jwt.token", user = SupabaseUser(id = "user-1", email = "jan@settlr.app"))
        )
        viewModel.login("jan@settlr.app", "Secret123")
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @Test
    fun deleteAccount_success_logsOut() = runTest(testDispatcher) {
        signIn()
        var result: Result<String>? = null

        viewModel.deleteAccount("Secret123") { result = it }
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(result!!.isSuccess)
        assertEquals(1, fakeApiService.deleteMyAccountCalls)
        assertEquals(listOf("user-1"), fakeProfileApi.deletedAvatars)
        assertNull(viewModel.uiState.value.authenticatedUser)
        assertNull(SessionManager.accessToken)
    }

    @Test
    fun deleteAccount_blankPassword_doesNotCallServer() = runTest(testDispatcher) {
        signIn()
        val loginsBefore = fakeApiService.loginCallCount
        var result: Result<String>? = null

        viewModel.deleteAccount("  ") { result = it }
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("Podaj obecne hasło", result!!.exceptionOrNull()?.message)
        assertEquals(loginsBefore, fakeApiService.loginCallCount)
        assertEquals(0, fakeApiService.deleteMyAccountCalls)
    }

    @Test
    fun deleteAccount_serverRefusesUnsettledBalance_staysLoggedInWithMessage() = runTest(testDispatcher) {
        signIn()
        fakeApiService.deleteMyAccountResult = Response.error(
            400,
            "{\"message\":\"Masz nierozliczone salda w grupach. Rozlicz się ze wszystkimi przed usunięciem konta.\"}".toResponseBody()
        )
        var result: Result<String>? = null

        viewModel.deleteAccount("Secret123") { result = it }
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("Masz nierozliczone salda w grupach. Rozlicz się ze wszystkimi przed usunięciem konta.", result!!.exceptionOrNull()?.message)
        assertEquals("user-1", viewModel.uiState.value.authenticatedUser?.id)
        assertTrue(fakeProfileApi.deletedAvatars.isEmpty())
    }

}

/**
 * Test double implementation of [AuthApiService].
 */
class FakeAuthApiService : AuthApiService {
    var healthResult: Response<Map<String, Any>> = Response.success(emptyMap())
    var signUpResult: Response<SupabaseAuthResponse> = Response.success(SupabaseAuthResponse())
    var loginResult: Response<SupabaseAuthResponse> = Response.success(SupabaseAuthResponse())
    var refreshResult: Response<SupabaseAuthResponse> = Response.success(SupabaseAuthResponse())
    var updateUserResult: Response<SupabaseUser> = Response.success(SupabaseUser())
    var updateAccountProfileResult: Response<Void> = Response.success(null)

    var signUpCalled = false
    var loginCalled = false
    var refreshCalled = false
    var updateUserCalled = false
    var updateAccountProfileCalled = false

    var lastSignUpRequest: SupabaseSignUpRequest? = null
    var lastLoginRequest: SupabaseLoginRequest? = null
    var lastRefreshRequest: SupabaseRefreshTokenRequest? = null
    var lastUpdateUserRequest: SupabaseUpdateUserRequest? = null
    var lastUpdateAccountProfileRequest: UpdateAccountProfileRpcRequest? = null

    override suspend fun healthCheck(): Response<Map<String, Any>> {
        return healthResult
    }

    override suspend fun signUp(request: SupabaseSignUpRequest): Response<SupabaseAuthResponse> {
        signUpCalled = true
        lastSignUpRequest = request
        return signUpResult
    }

    var loginCallCount = 0

    override suspend fun login(request: SupabaseLoginRequest): Response<SupabaseAuthResponse> {
        loginCallCount++
        loginCalled = true
        lastLoginRequest = request
        return loginResult
    }

    override suspend fun refreshToken(request: SupabaseRefreshTokenRequest): Response<SupabaseAuthResponse> {
        refreshCalled = true
        lastRefreshRequest = request
        return refreshResult
    }

    var pkceExchangeResult: Response<SupabaseAuthResponse> = Response.success(SupabaseAuthResponse())
    var lastPkceRequest: com.example.settlr.data.remote.SupabasePkceExchangeRequest? = null

    override suspend fun exchangePkceCode(
        request: com.example.settlr.data.remote.SupabasePkceExchangeRequest
    ): Response<SupabaseAuthResponse> {
        lastPkceRequest = request
        return pkceExchangeResult
    }

    var idTokenSignInResult: Response<SupabaseAuthResponse> = Response.success(SupabaseAuthResponse())
    var lastIdTokenRequest: com.example.settlr.data.remote.SupabaseIdTokenSignInRequest? = null

    override suspend fun signInWithIdToken(
        request: com.example.settlr.data.remote.SupabaseIdTokenSignInRequest
    ): Response<SupabaseAuthResponse> {
        lastIdTokenRequest = request
        return idTokenSignInResult
    }

    var lastUpdateUserAuthorization: String? = null
    var onUpdateUser: () -> Unit = {}

    override suspend fun updateUser(request: SupabaseUpdateUserRequest, authorization: String?): Response<SupabaseUser> {
        updateUserCalled = true
        lastUpdateUserRequest = request
        lastUpdateUserAuthorization = authorization
        onUpdateUser()
        return updateUserResult
    }

    override suspend fun updateAccountProfile(request: UpdateAccountProfileRpcRequest): Response<Void> {
        updateAccountProfileCalled = true
        lastUpdateAccountProfileRequest = request
        return updateAccountProfileResult
    }

    var recoverResult: Response<Void> = Response.success(null)
    var deleteMyAccountResult: Response<Void> = Response.success(null)
    val recoverRequests = mutableListOf<com.example.settlr.data.remote.SupabaseRecoverRequest>()
    val recoverRedirects = mutableListOf<String>()
    var deleteMyAccountCalls = 0

    override suspend fun recover(redirectTo: String, request: com.example.settlr.data.remote.SupabaseRecoverRequest): Response<Void> {
        recoverRedirects += redirectTo
        recoverRequests += request
        return recoverResult
    }


    override suspend fun deleteMyAccount(emptyBody: Map<String, String>): Response<Void> {
        deleteMyAccountCalls++
        return deleteMyAccountResult
    }
}

