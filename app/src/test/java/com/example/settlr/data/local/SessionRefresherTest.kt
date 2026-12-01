package com.example.settlr.data.local

import com.example.settlr.data.remote.AuthApiService
import com.example.settlr.data.remote.SessionManager
import com.example.settlr.data.remote.SupabaseAuthResponse
import com.example.settlr.data.remote.SupabaseLoginRequest
import com.example.settlr.data.remote.SupabaseRefreshTokenRequest
import com.example.settlr.data.remote.SupabaseSignUpRequest
import com.example.settlr.data.remote.SupabaseUpdateUserRequest
import com.example.settlr.data.remote.SupabaseUser
import com.example.settlr.data.remote.UpdateAccountProfileRpcRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.util.concurrent.atomic.AtomicInteger

class SessionRefresherTest {

    private class InMemorySessionStore(
        @Volatile var session: PersistedAuthSession? = null
    ) : SessionStore {
        override fun save(session: PersistedAuthSession) {
            this.session = session
        }

        override fun load(): PersistedAuthSession? = session

        override fun clear() {
            session = null
        }
    }

    private class FakeRefreshAuthApi(
        private val onRefresh: suspend (SupabaseRefreshTokenRequest) -> Response<SupabaseAuthResponse>
    ) : AuthApiService {
        val refreshCalls = AtomicInteger(0)

        override suspend fun refreshToken(request: SupabaseRefreshTokenRequest): Response<SupabaseAuthResponse> {
            refreshCalls.incrementAndGet()
            return onRefresh(request)
        }

        override suspend fun exchangePkceCode(
            request: com.example.settlr.data.remote.SupabasePkceExchangeRequest
        ): Response<SupabaseAuthResponse> = throw UnsupportedOperationException()

        override suspend fun signInWithIdToken(
            request: com.example.settlr.data.remote.SupabaseIdTokenSignInRequest
        ): Response<SupabaseAuthResponse> = throw UnsupportedOperationException()

        override suspend fun login(request: SupabaseLoginRequest): Response<SupabaseAuthResponse> =
            throw UnsupportedOperationException()

        override suspend fun signUp(request: SupabaseSignUpRequest): Response<SupabaseAuthResponse> =
            throw UnsupportedOperationException()

        override suspend fun updateUser(request: SupabaseUpdateUserRequest, authorization: String?): Response<SupabaseUser> =
            throw UnsupportedOperationException()

        override suspend fun updateAccountProfile(request: UpdateAccountProfileRpcRequest): Response<Void> =
            throw UnsupportedOperationException()

        override suspend fun recover(redirectTo: String, request: com.example.settlr.data.remote.SupabaseRecoverRequest): Response<Void> =
            throw UnsupportedOperationException()

        override suspend fun deleteMyAccount(emptyBody: Map<String, String>): Response<Void> =
            throw UnsupportedOperationException()

        override suspend fun healthCheck(): Response<Map<String, Any>> =
            throw UnsupportedOperationException()
    }

    private val userA = SupabaseUser(id = "user-a", email = "a@example.com")
    private val userB = SupabaseUser(id = "user-b", email = "b@example.com")

    @Before
    fun setUp() {
        SessionManager.clear()
    }

    @After
    fun tearDown() {
        SessionManager.clear()
        SessionRefresher.onSessionRefreshed = null
        SessionRefresher.onSessionInvalid = null
    }

    @Test
    fun refreshAfterUnauthorized_refreshesExpiredSessionAndReturnsNewToken() {
        val store = InMemorySessionStore(
            PersistedAuthSession(
                accessToken = "expired-token",
                refreshToken = "refresh-1",
                expiresAtEpochMs = System.currentTimeMillis() + 600_000L,
                user = userA
            )
        )
        val api = FakeRefreshAuthApi {
            Response.success(SupabaseAuthResponse(accessToken = "fresh-token", refreshToken = "refresh-2", expiresIn = 3600L, user = userA))
        }
        var notified: PersistedAuthSession? = null
        SessionRefresher.install(store)
        SessionRefresher.onSessionRefreshed = { notified = it }

        // The server rejected "expired-token" even though the local expiry says it is still valid
        val token = SessionRefresher.refreshAfterUnauthorized(api, failedAccessToken = "expired-token")

        assertEquals("fresh-token", token)
        assertEquals("fresh-token", SessionManager.accessToken)
        assertEquals("refresh-2", store.session?.refreshToken)
        assertEquals("fresh-token", notified?.accessToken)
        assertEquals(1, api.refreshCalls.get())
    }

    @Test
    fun refreshAfterUnauthorized_tokenAlreadyRotatedByAnotherRequest_reusesItWithoutNetwork() {
        val store = InMemorySessionStore(
            PersistedAuthSession("newer-token", "refresh-2", System.currentTimeMillis() + 600_000L, userA)
        )
        val api = FakeRefreshAuthApi { throw AssertionError("must not refresh again") }
        SessionRefresher.install(store)

        assertEquals("newer-token", SessionRefresher.refreshAfterUnauthorized(api, failedAccessToken = "old-token"))
        assertEquals(0, api.refreshCalls.get())
    }

    @Test
    fun refreshAfterUnauthorized_revokedRefreshToken_notifiesSessionInvalid() {
        val store = InMemorySessionStore(
            PersistedAuthSession("expired-token", "refresh-1", System.currentTimeMillis() - 60_000L, userA)
        )
        val api = FakeRefreshAuthApi {
            Response.error(400, "{\"error_code\":\"refresh_token_already_used\"}".toResponseBody())
        }
        var invalidatedUser: String? = null
        SessionRefresher.install(store)
        SessionRefresher.onSessionInvalid = { invalidatedUser = it }

        assertNull(SessionRefresher.refreshAfterUnauthorized(api, failedAccessToken = "expired-token"))
        assertEquals(userA.id, invalidatedUser)
    }

    @Test
    fun revokedRefreshToken_afterSwitchingAccountsMidRefresh_keepsTheNewAccount() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val store = InMemorySessionStore(
            PersistedAuthSession("expired-token", "refresh-a", System.currentTimeMillis() - 60_000L, userA)
        )
        val api = FakeRefreshAuthApi {
            started.complete(Unit)
            gate.await()
            Response.error(400, "{\"error_code\":\"refresh_token_already_used\"}".toResponseBody())
        }

        val refreshJob = async {
            SessionRefresher.refreshIfNeeded(apiService = api, sessionStore = store, expectedUserId = userA.id)
        }
        started.await()
        // A logs out and B logs in while A's refresh is in flight
        SessionRefresher.clearSession(store)
        val sessionB = PersistedAuthSession("token-b", "refresh-b", System.currentTimeMillis() + 600_000L, userB)
        store.save(sessionB)
        SessionManager.setSession(sessionB.accessToken, userB.id)
        gate.complete(Unit)

        assertEquals(SessionRefreshResult.SessionCleared, refreshJob.await())
        assertEquals(sessionB, store.load())
        assertEquals("token-b", SessionManager.accessToken)
    }

    @Test
    fun clearSessionOf_onlyClearsThatUser() {
        val sessionB = PersistedAuthSession("token-b", "refresh-b", System.currentTimeMillis() + 600_000L, userB)
        val store = InMemorySessionStore(sessionB)
        SessionManager.setSession(sessionB.accessToken, userB.id)

        assertEquals(false, SessionRefresher.clearSessionOf(store, userA.id!!))
        assertEquals(sessionB, store.load())
        assertEquals("token-b", SessionManager.accessToken)

        assertEquals(true, SessionRefresher.clearSessionOf(store, userB.id!!))
        assertNull(store.load())
        assertNull(SessionManager.accessToken)
    }

    @Test
    fun concurrentRefreshCallsOnlyHitNetworkOnce() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val store = InMemorySessionStore(
            PersistedAuthSession(
                accessToken = "expired-token",
                refreshToken = "refresh-1",
                expiresAtEpochMs = System.currentTimeMillis() - 60_000L,
                user = userA
            )
        )
        val api = FakeRefreshAuthApi {
            started.complete(Unit)
            gate.await()
            Response.success(
                SupabaseAuthResponse(
                    accessToken = "fresh-token",
                    refreshToken = "refresh-2",
                    expiresIn = 3600L,
                    user = userA
                )
            )
        }

        val first = async {
            SessionRefresher.refreshIfNeeded(
                apiService = api,
                sessionStore = store,
                expectedUserId = userA.id
            )
        }
        started.await()
        val second = async {
            SessionRefresher.refreshIfNeeded(
                apiService = api,
                sessionStore = store,
                expectedUserId = userA.id
            )
        }
        gate.complete(Unit)

        val results = awaitAll(first, second)
        assertEquals(1, api.refreshCalls.get())
        assertTrue(results.all { it is SessionRefreshResult.Refreshed && it.session.accessToken == "fresh-token" })
        assertEquals("fresh-token", store.load()?.accessToken)
        assertEquals("refresh-2", store.load()?.refreshToken)
        assertEquals("fresh-token", SessionManager.accessToken)
    }

    @Test
    fun logoutDuringInFlightRefreshDoesNotResurrectSession() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val store = InMemorySessionStore(
            PersistedAuthSession(
                accessToken = "expired-token",
                refreshToken = "refresh-1",
                expiresAtEpochMs = System.currentTimeMillis() - 60_000L,
                user = userA
            )
        )
        val api = FakeRefreshAuthApi {
            started.complete(Unit)
            gate.await()
            Response.success(
                SupabaseAuthResponse(
                    accessToken = "fresh-token",
                    refreshToken = "refresh-2",
                    expiresIn = 3600L,
                    user = userA
                )
            )
        }

        val refreshJob = async {
            SessionRefresher.refreshIfNeeded(
                apiService = api,
                sessionStore = store,
                expectedUserId = userA.id
            )
        }
        started.await()

        // Simulate user logging out while the refresh request is in flight
        SessionRefresher.clearSession(store)
        gate.complete(Unit)

        val result = refreshJob.await()
        assertEquals(SessionRefreshResult.SessionCleared, result)
        assertNull(store.load())
        assertNull(SessionManager.accessToken)
    }

    @Test
    fun clearSessionDuringInFlightRefreshWithoutStoreDoesNotRepopulateSessionManager() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        SessionManager.setSession("expired-token", userA.id)
        val api = FakeRefreshAuthApi {
            started.complete(Unit)
            gate.await()
            Response.success(
                SupabaseAuthResponse(
                    accessToken = "fresh-token",
                    refreshToken = "refresh-2",
                    expiresIn = 3600L,
                    user = userA
                )
            )
        }

        val refreshJob = async {
            SessionRefresher.refreshIfNeeded(
                apiService = api,
                sessionStore = null,
                expectedUserId = userA.id,
                fallbackRefreshToken = "refresh-1",
                fallbackUser = userA
            )
        }
        started.await()

        SessionRefresher.clearSession(null)
        gate.complete(Unit)

        val result = refreshJob.await()
        assertEquals(SessionRefreshResult.SessionCleared, result)
        assertNull(SessionManager.accessToken)
    }

    @Test
    fun accountSwitchDuringInFlightRefreshDoesNotOverwriteNewUserSession() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val store = InMemorySessionStore(
            PersistedAuthSession(
                accessToken = "expired-a",
                refreshToken = "refresh-a-1",
                expiresAtEpochMs = System.currentTimeMillis() - 60_000L,
                user = userA
            )
        )
        val api = FakeRefreshAuthApi {
            started.complete(Unit)
            gate.await()
            Response.success(
                SupabaseAuthResponse(
                    accessToken = "fresh-a",
                    refreshToken = "refresh-a-2",
                    expiresIn = 3600L,
                    user = userA
                )
            )
        }

        val refreshJob = async {
            SessionRefresher.refreshIfNeeded(
                apiService = api,
                sessionStore = store,
                expectedUserId = userA.id
            )
        }
        started.await()

        // Simulate switching to userB while userA's refresh was in flight
        val sessionB = PersistedAuthSession(
            accessToken = "active-b",
            refreshToken = "refresh-b-1",
            expiresAtEpochMs = System.currentTimeMillis() + 3_600_000L,
            user = userB
        )
        store.save(sessionB)
        SessionManager.setSession(sessionB.accessToken, userB.id)
        gate.complete(Unit)

        val result = refreshJob.await()
        assertEquals(SessionRefreshResult.SessionCleared, result)
        assertEquals("user-b", store.load()?.user?.id)
        assertEquals("active-b", store.load()?.accessToken)
        assertEquals("active-b", SessionManager.accessToken)
    }

    @Test
    fun invalidRefreshTokenReturnsInvalidRefreshToken() = runTest {
        val store = InMemorySessionStore(
            PersistedAuthSession(
                accessToken = "expired-token",
                refreshToken = "revoked-refresh",
                expiresAtEpochMs = System.currentTimeMillis() - 60_000L,
                user = userA
            )
        )
        val api = FakeRefreshAuthApi {
            Response.error(
                400,
                """{"error_code":"refresh_token_already_used","msg":"Invalid Refresh Token: Already Used"}"""
                    .toResponseBody("application/json".toMediaType())
            )
        }

        val result = SessionRefresher.refreshIfNeeded(
            apiService = api,
            sessionStore = store,
            expectedUserId = userA.id
        )

        assertEquals(SessionRefreshResult.InvalidRefreshToken, result)
    }
}
