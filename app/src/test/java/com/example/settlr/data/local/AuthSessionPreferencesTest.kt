package com.example.settlr.data.local

import com.example.settlr.data.remote.AuthApiService
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.SupabaseAuthResponse
import com.example.settlr.data.remote.SupabaseLoginRequest
import com.example.settlr.data.remote.SupabaseRefreshTokenRequest
import com.example.settlr.data.remote.SupabaseSignUpRequest
import com.example.settlr.data.remote.SupabaseUser
import com.example.settlr.ui.viewmodels.AuthViewModel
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
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AuthSessionPreferencesTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        SessionManager.clear()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        SessionManager.clear()
    }

    @Test
    fun `serializeSessionJson and deserializeSessionJson round-trip valid sessions`() {
        val session = PersistedAuthSession(
            accessToken = "jwt-123",
            refreshToken = "ref-456",
            expiresAtEpochMs = 9999999L,
            user = SupabaseUser(
                id = "u-1",
                email = "jan@settlr.app",
                userMetadata = mapOf("username" to "jan")
            )
        )

        val raw = serializeSessionJson(session)
        val restored = deserializeSessionJson(raw)

        assertNotNull(restored)
        assertEquals("jwt-123", restored?.accessToken)
        assertEquals("ref-456", restored?.refreshToken)
        assertEquals(9999999L, restored?.expiresAtEpochMs)
        assertEquals("u-1", restored?.user?.id)
        assertEquals("jan", restored?.user?.username)
    }

    @Test
    fun `deserializeSessionJson rejects invalid or incomplete entries`() {
        assertNull(deserializeSessionJson(null))
        assertNull(deserializeSessionJson("   "))
        assertNull(deserializeSessionJson("not-json"))
        assertNull(
            deserializeSessionJson(
                serializeSessionJson(
                    PersistedAuthSession(
                        accessToken = "",
                        user = SupabaseUser(id = "u-1")
                    )
                )
            )
        )
        assertNull(
            deserializeSessionJson(
                serializeSessionJson(
                    PersistedAuthSession(
                        accessToken = "jwt",
                        user = SupabaseUser(id = null)
                    )
                )
            )
        )
    }

    @Test
    fun `computeExpiresAtEpochMs and isAccessTokenExpired respect leeway and defaults`() {
        val now = 1_000_000L
        assertEquals(now + 3_600_000L, computeExpiresAtEpochMs(null, nowEpochMs = now))
        assertEquals(now + 120_000L, computeExpiresAtEpochMs(120L, nowEpochMs = now))

        assertTrue(isAccessTokenExpired(0L, nowEpochMs = now))
        assertTrue(isAccessTokenExpired(now + 30_000L, nowEpochMs = now, leewayMs = 60_000L))
        assertFalse(isAccessTokenExpired(now + 300_000L, nowEpochMs = now, leewayMs = 60_000L))
    }

    @Test
    fun `AuthViewModel persists session on login and restores it on new instance`() = runTest(testDispatcher) {
        val store = InMemorySessionStore()
        val fakeApi = StubRefreshAuthApi()
        val user = SupabaseUser(id = "u-99", email = "ola@settlr.app", userMetadata = mapOf("username" to "ola"))
        fakeApi.loginResponse = Response.success(
            SupabaseAuthResponse(
                accessToken = "token-fresh",
                refreshToken = "refresh-fresh",
                expiresIn = 3600L,
                user = user
            )
        )

        val firstVm = AuthViewModel(apiService = fakeApi, sessionStore = store)
        firstVm.login("ola@settlr.app", "secret")
        testDispatcher.scheduler.advanceUntilIdle()

        assertFalse(firstVm.uiState.value.isSessionRestored)
        assertNotNull(store.saved)

        // Simulate process restart by clearing SessionManager and creating a new ViewModel
        SessionManager.clear()
        val restoredVm = AuthViewModel(apiService = fakeApi, sessionStore = store)
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(restoredVm.uiState.value.isSessionRestored)
        assertEquals("u-99", restoredVm.uiState.value.authenticatedUser?.id)
        assertEquals("token-fresh", restoredVm.uiState.value.token)
        assertEquals("token-fresh", SessionManager.accessToken)
        assertEquals("u-99", SessionManager.currentUserId)
        assertFalse(fakeApi.refreshCalled)

        // Logging out clears both in-memory SessionManager and persisted store
        restoredVm.logout()
        assertNull(store.saved)
        assertNull(SessionManager.accessToken)
        assertNull(restoredVm.uiState.value.authenticatedUser)
        assertFalse(restoredVm.uiState.value.isSessionRestored)
    }

    @Test
    fun `AuthViewModel refreshes expired access token on restore and keeps session offline`() = runTest(testDispatcher) {
        val user = SupabaseUser(id = "u-1", email = "jan@settlr.app")
        val expiredSession = PersistedAuthSession(
            accessToken = "old-token",
            refreshToken = "refresh-1",
            expiresAtEpochMs = 1L,
            user = user
        )

        val storeSuccess = InMemorySessionStore(expiredSession)
        val fakeApi = StubRefreshAuthApi().apply {
            refreshResponse = {
                Response.success(
                    SupabaseAuthResponse(
                        accessToken = "new-token",
                        refreshToken = "refresh-2",
                        expiresIn = 3600L,
                        user = user
                    )
                )
            }
        }

        val vm = AuthViewModel(apiService = fakeApi, sessionStore = storeSuccess)
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(fakeApi.refreshCalled)
        assertEquals("new-token", vm.uiState.value.token)
        assertEquals("new-token", SessionManager.accessToken)
        assertEquals("refresh-2", storeSuccess.saved?.refreshToken)

        // Offline error must keep restored user intact instead of forcing logout
        val storeOffline = InMemorySessionStore(expiredSession)
        val offlineApi = StubRefreshAuthApi().apply {
            refreshResponse = { throw IOException("No network") }
        }
        val offlineVm = AuthViewModel(apiService = offlineApi, sessionStore = storeOffline)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("old-token", offlineVm.uiState.value.token)
        assertEquals("u-1", offlineVm.uiState.value.authenticatedUser?.id)

        // Rejected refresh token (401) logs out cleanly
        val storeRevoked = InMemorySessionStore(expiredSession)
        val revokedApi = StubRefreshAuthApi().apply {
            refreshResponse = {
                Response.error(401, """{"error":"invalid_grant"}""".toResponseBody("application/json".toMediaType()))
            }
        }
        val revokedVm = AuthViewModel(apiService = revokedApi, sessionStore = storeRevoked)
        testDispatcher.scheduler.advanceUntilIdle()

        assertNull(revokedVm.uiState.value.authenticatedUser)
        assertNull(storeRevoked.saved)

        // GoTrue 400 refresh_token_not_found logs out cleanly
        val storeNotFound = InMemorySessionStore(expiredSession)
        val notFoundApi = StubRefreshAuthApi().apply {
            refreshResponse = {
                Response.error(
                    400,
                    """{"code":400,"error_code":"refresh_token_not_found","msg":"Invalid Refresh Token: Refresh Token Not Found"}"""
                        .toResponseBody("application/json".toMediaType())
                )
            }
        }
        val notFoundVm = AuthViewModel(apiService = notFoundApi, sessionStore = storeNotFound)
        testDispatcher.scheduler.advanceUntilIdle()

        assertNull(notFoundVm.uiState.value.authenticatedUser)
        assertNull(storeNotFound.saved)

        // GoTrue 400 refresh_token_already_used logs out cleanly
        val storeAlreadyUsed = InMemorySessionStore(expiredSession)
        val alreadyUsedApi = StubRefreshAuthApi().apply {
            refreshResponse = {
                Response.error(
                    400,
                    """{"code":400,"error_code":"refresh_token_already_used","msg":"Invalid Refresh Token: Already Used"}"""
                        .toResponseBody("application/json".toMediaType())
                )
            }
        }
        val alreadyUsedVm = AuthViewModel(apiService = alreadyUsedApi, sessionStore = storeAlreadyUsed)
        testDispatcher.scheduler.advanceUntilIdle()

        assertNull(alreadyUsedVm.uiState.value.authenticatedUser)
        assertNull(storeAlreadyUsed.saved)

        // Generic 400 without invalid refresh token error_code does not log out the user
        val storeBadRequest = InMemorySessionStore(expiredSession)
        val badRequestApi = StubRefreshAuthApi().apply {
            refreshResponse = {
                Response.error(400, """{"error":"bad_request"}""".toResponseBody("application/json".toMediaType()))
            }
        }
        val badRequestVm = AuthViewModel(apiService = badRequestApi, sessionStore = storeBadRequest)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("u-1", badRequestVm.uiState.value.authenticatedUser?.id)
        assertNotNull(storeBadRequest.saved)
    }
}

private class InMemorySessionStore(
    initial: PersistedAuthSession? = null
) : SessionStore {
    var saved: PersistedAuthSession? = initial
    override fun load(): PersistedAuthSession? = saved
    override fun save(session: PersistedAuthSession) {
        saved = session
    }
    override fun clear() {
        saved = null
    }
}

private class StubRefreshAuthApi : AuthApiService {
    var loginResponse: Response<SupabaseAuthResponse> = Response.success(SupabaseAuthResponse())
    var refreshResponse: () -> Response<SupabaseAuthResponse> = { Response.success(SupabaseAuthResponse()) }
    var refreshCalled = false

    override suspend fun healthCheck(): Response<Map<String, Any>> = Response.success(emptyMap())
    override suspend fun signUp(request: SupabaseSignUpRequest) = Response.success(SupabaseAuthResponse())
    override suspend fun login(request: SupabaseLoginRequest) = loginResponse
    override suspend fun refreshToken(request: SupabaseRefreshTokenRequest): Response<SupabaseAuthResponse> {
        refreshCalled = true
        return refreshResponse()
    }
    override suspend fun exchangePkceCode(
        request: com.example.settlr.data.remote.SupabasePkceExchangeRequest
    ): Response<SupabaseAuthResponse> = throw UnsupportedOperationException()
    override suspend fun signInWithIdToken(
        request: com.example.settlr.data.remote.SupabaseIdTokenSignInRequest
    ): Response<SupabaseAuthResponse> = throw UnsupportedOperationException()
    override suspend fun updateUser(
        request: com.example.settlr.data.remote.SupabaseUpdateUserRequest,
        authorization: String?
    ): Response<com.example.settlr.data.remote.SupabaseUser> =
        Response.success(com.example.settlr.data.remote.SupabaseUser())

    override suspend fun updateAccountProfile(
        request: com.example.settlr.data.remote.UpdateAccountProfileRpcRequest
    ): Response<Void> = Response.success(null)

    override suspend fun recover(redirectTo: String, request: com.example.settlr.data.remote.SupabaseRecoverRequest): Response<Void> =
        throw UnsupportedOperationException()

    override suspend fun deleteMyAccount(emptyBody: Map<String, String>): Response<Void> =
        throw UnsupportedOperationException()
}

