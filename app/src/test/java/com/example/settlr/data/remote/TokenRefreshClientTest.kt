package com.example.settlr.data.remote

import com.example.settlr.data.local.PersistedAuthSession
import com.example.settlr.data.local.SessionRefresher
import com.example.settlr.data.local.SessionStore
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Runs the real OkHttp stack ([ApiClient.withTokenRefresh] + [SessionRefresher]) against a local server.
 * More expired requests than OkHttp's per-host limit (5) block in the authenticator at once; the
 * refresh must still get through and every request must be retried with the new token.
 */
class TokenRefreshClientTest {

    private class InMemorySessionStore(@Volatile var session: PersistedAuthSession?) : SessionStore {
        override fun save(session: PersistedAuthSession) { this.session = session }
        override fun load(): PersistedAuthSession? = session
        override fun clear() { session = null }
    }

    private val server = MockWebServer()
    private val refreshCalls = AtomicInteger(0)

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path.orEmpty().startsWith("/auth/v1/token") -> {
                    refreshCalls.incrementAndGet()
                    MockResponse().setBody(
                        """{"access_token":"fresh","refresh_token":"refresh-2","expires_in":3600,"user":{"id":"user-1"}}"""
                    )
                }
                request.getHeader("Authorization") == "Bearer fresh" -> MockResponse().setBody("[]")
                else -> MockResponse().setResponseCode(401)
            }
        }
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
        SessionManager.clear()
    }

    @Test(timeout = 20_000)
    fun concurrentUnauthorizedRequests_refreshOnceAndAllSucceed() {
        val store = InMemorySessionStore(
            PersistedAuthSession(
                accessToken = "stale",
                refreshToken = "refresh-1",
                expiresAtEpochMs = System.currentTimeMillis() + 600_000L,
                user = SupabaseUser(id = "user-1")
            )
        )
        SessionRefresher.install(store)
        val authClient = OkHttpClient()
        val authApi = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(authClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AuthApiService::class.java)
        val dataClient = ApiClient.withTokenRefresh(authClient) { failedToken ->
            SessionRefresher.refreshAfterUnauthorized(authApi, failedToken)
        }

        val requestCount = 8
        val done = CountDownLatch(requestCount)
        val codes = ConcurrentLinkedQueue<Int>()
        repeat(requestCount) { index ->
            val request = Request.Builder()
                .url(server.url("/rest/v1/groups?n=$index"))
                .header("Authorization", "Bearer stale")
                .build()
            dataClient.newCall(request).enqueue(object : Callback {
                override fun onResponse(call: Call, response: okhttp3.Response) {
                    response.use { codes += it.code }
                    done.countDown()
                }

                override fun onFailure(call: Call, e: IOException) {
                    codes += -1
                    done.countDown()
                }
            })
        }

        assertTrue("requests hung while refreshing the token", done.await(10, TimeUnit.SECONDS))
        assertEquals(List(requestCount) { 200 }, codes.toList())
        assertEquals(1, refreshCalls.get())
        assertEquals("fresh", store.session?.accessToken)
    }
}
