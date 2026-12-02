package com.example.settlr.data.remote

import com.example.settlr.ui.viewmodels.AuthViewModel
import com.example.settlr.ui.viewmodels.FakeAuthApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class GoogleOAuthHelperTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        SessionManager.clear()
    }

    @After
    fun tearDown() {
        SessionManager.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun computePkceChallenge_matchesRfc7636Vector() {
        // RFC 7636 Appendix B test vector
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        val expectedChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        assertEquals(expectedChallenge, computePkceChallenge(verifier))
    }

    @Test
    fun buildGoogleOAuthUrl_containsProviderRedirectAndS256Challenge() {
        val url = buildGoogleOAuthUrl(
            codeChallenge = "abc123",
            projectUrl = "https://example.supabase.co/"
        )
        assertTrue(url.startsWith("https://example.supabase.co/auth/v1/authorize?"))
        assertTrue(url.contains("provider=google"))
        assertTrue(url.contains("redirect_to=settlr%3A%2F%2Fauth-callback"))
        assertTrue(url.contains("code_challenge=abc123"))
        assertTrue(url.contains("code_challenge_method=S256"))
    }

    @Test
    fun parseOAuthCallbackLink_parsesCodeAndErrorsAndIgnoresOtherLinks() {
        assertEquals(
            OAuthCallbackLink.Code("auth-code-123"),
            parseOAuthCallbackLink("settlr://auth-callback?code=auth-code-123")
        )

        val cancelled = parseOAuthCallbackLink("settlr://auth-callback?error=access_denied&error_description=User+denied")
        assertTrue(cancelled is OAuthCallbackLink.Failed)
        assertEquals("Anulowano logowanie przez Google.", (cancelled as OAuthCallbackLink.Failed).message)

        assertNull(parseOAuthCallbackLink("settlr://reset-password#access_token=abc&type=recovery"))
        assertNull(parseOAuthCallbackLink("https://example.com/auth-callback?code=123"))
        assertNull(parseOAuthCallbackLink(null))
    }

    @Test
    fun authViewModel_googleSignInFlowExchangesPkceCodeAndAuthenticatesUser() = runTest {
        val fakeApi = FakeAuthApiService()
        val googleUser = SupabaseUser(
            id = "google-uid-1",
            email = "jan@gmail.com",
            userMetadata = mapOf("full_name" to "Jan Kowalski")
        )
        fakeApi.pkceExchangeResult = Response.success(
            SupabaseAuthResponse(
                accessToken = "google-access-token",
                refreshToken = "google-refresh-token",
                expiresIn = 3600L,
                user = googleUser
            )
        )

        val pkceStore = InMemoryPkceStore()
        val viewModel = AuthViewModel(apiService = fakeApi, sessionStore = null, pkceStore = pkceStore)

        val url = viewModel.startGoogleSignIn()
        assertTrue(url.contains("provider=google"))
        assertTrue(url.contains("code_challenge_method=S256"))

        viewModel.onOAuthCallbackLink("settlr://auth-callback?code=returned-code-99")
        advanceUntilIdle()

        assertEquals("returned-code-99", fakeApi.lastPkceRequest?.authCode)
        assertNotNull(fakeApi.lastPkceRequest?.codeVerifier)
        assertEquals("google-uid-1", viewModel.uiState.value.authenticatedUser?.id)
        assertEquals("Jan Kowalski", viewModel.uiState.value.authenticatedUser?.username)
        assertEquals("google-access-token", SessionManager.accessToken)
    }

    @Test
    fun sha256Hex_producesStandardLowercaseHexDigest() {
        assertEquals(
            "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
            sha256Hex("hello")
        )
    }

    @Test
    fun authViewModel_nativeGoogleIdTokenSignInAuthenticatesUser() = runTest {
        val fakeApi = FakeAuthApiService()
        val googleUser = SupabaseUser(
            id = "google-native-1",
            email = "anna@gmail.com",
            userMetadata = mapOf("full_name" to "Anna Nowak")
        )
        fakeApi.idTokenSignInResult = Response.success(
            SupabaseAuthResponse(
                accessToken = "native-access-token",
                refreshToken = "native-refresh-token",
                expiresIn = 3600L,
                user = googleUser
            )
        )

        val viewModel = AuthViewModel(apiService = fakeApi, sessionStore = null)
        viewModel.signInWithGoogleIdToken(idToken = "jwt-id-token", rawNonce = "raw-nonce-123")
        advanceUntilIdle()

        assertEquals("google", fakeApi.lastIdTokenRequest?.provider)
        assertEquals("jwt-id-token", fakeApi.lastIdTokenRequest?.idToken)
        assertEquals("raw-nonce-123", fakeApi.lastIdTokenRequest?.nonce)
        assertEquals("google-native-1", viewModel.uiState.value.authenticatedUser?.id)
        assertEquals("Anna Nowak", viewModel.uiState.value.authenticatedUser?.username)
        assertEquals("native-access-token", SessionManager.accessToken)
    }

    @Test
    fun googleOnlyAccount_canRenameAndDeleteWithoutPasswordAndBlocksEmailOrPasswordChange() = runTest {
        val fakeApi = FakeAuthApiService()
        val googleUser = SupabaseUser(
            id = "google-only-1",
            email = "kasia@gmail.com",
            userMetadata = mapOf("full_name" to "Kasia"),
            appMetadata = mapOf("provider" to "google", "providers" to listOf("google"))
        )
        assertEquals(false, googleUser.hasPasswordAuth)

        fakeApi.idTokenSignInResult = Response.success(
            SupabaseAuthResponse(
                accessToken = "tok-1",
                refreshToken = "ref-1",
                expiresIn = 3600L,
                user = googleUser
            )
        )
        val viewModel = AuthViewModel(apiService = fakeApi, sessionStore = null, profileApiService = null)
        viewModel.signInWithGoogleIdToken("jwt-token", "nonce-1")
        advanceUntilIdle()

        // Rename works without password and without calling login() reauth
        var renameResult: Result<String>? = null
        viewModel.updateAccountProfile("Kasia K.", "") { renameResult = it }
        advanceUntilIdle()
        assertTrue(renameResult?.isSuccess == true)
        assertEquals(0, fakeApi.loginCallCount)
        assertEquals(false, viewModel.uiState.value.authenticatedUser?.hasPasswordAuth)

        // Email and password changes are blocked for Google-only accounts
        var emailResult: Result<String>? = null
        viewModel.updateEmail("nowy@example.com", "") { emailResult = it }
        assertTrue(emailResult?.isFailure == true)

        var passResult: Result<String>? = null
        viewModel.updatePassword("", "NoweHaslo123", "NoweHaslo123") { passResult = it }
        assertTrue(passResult?.isFailure == true)

        // Account deletion needs a fresh Google sign-in instead of a password
        var noReauthResult: Result<String>? = null
        viewModel.deleteAccount("") { noReauthResult = it }
        advanceUntilIdle()
        assertTrue(noReauthResult?.isFailure == true)
        assertEquals(0, fakeApi.deleteMyAccountCalls)

        var deleteResult: Result<String>? = null
        viewModel.deleteAccount("", GoogleIdTokenResult("fresh-jwt", "fresh-nonce")) { deleteResult = it }
        advanceUntilIdle()
        assertTrue(deleteResult?.isSuccess == true)
        assertEquals("fresh-jwt", fakeApi.lastIdTokenRequest?.idToken)
        assertEquals(1, fakeApi.deleteMyAccountCalls)
        assertEquals(0, fakeApi.loginCallCount)
        assertNull(viewModel.uiState.value.authenticatedUser)
    }

    @Test
    fun googleOnlyAccount_deleteWithAnotherGoogleAccount_isRefused() = runTest {
        val fakeApi = FakeAuthApiService()
        val googleProviders = mapOf("provider" to "google", "providers" to listOf("google"))
        val signedIn = SupabaseUser(id = "google-only-1", email = "kasia@gmail.com", appMetadata = googleProviders)
        fakeApi.idTokenSignInResult = Response.success(
            SupabaseAuthResponse(accessToken = "tok-1", refreshToken = "ref-1", expiresIn = 3600L, user = signedIn)
        )
        val viewModel = AuthViewModel(apiService = fakeApi, sessionStore = null, profileApiService = null)
        viewModel.signInWithGoogleIdToken("jwt-token", "nonce-1")
        advanceUntilIdle()

        val otherAccount = SupabaseUser(id = "google-other-2", email = "inny@gmail.com", appMetadata = googleProviders)
        fakeApi.idTokenSignInResult = Response.success(
            SupabaseAuthResponse(accessToken = "tok-2", refreshToken = "ref-2", expiresIn = 3600L, user = otherAccount)
        )
        var deleteResult: Result<String>? = null
        viewModel.deleteAccount("", GoogleIdTokenResult("other-jwt", "nonce-2")) { deleteResult = it }
        advanceUntilIdle()

        assertTrue(deleteResult?.isFailure == true)
        assertEquals(0, fakeApi.deleteMyAccountCalls)
        assertEquals("google-only-1", viewModel.uiState.value.authenticatedUser?.id)
        assertEquals("tok-1", SessionManager.accessToken)
    }

    @Test
    fun syncProfileNameFromCloud_promotesGoogleFullNameWhenPublicUsersHasEmailPrefix() = runTest {
        val fakeApi = FakeAuthApiService()
        val fakeProfileApi = object : ProfileApiService {
            override suspend fun getUserProfile(idFilter: String, select: String): Response<List<UserSearchResultDto>> =
                Response.success(
                    listOf(
                        UserSearchResultDto(
                            id = "google-legacy-1",
                            username = "jan.kowalski99",
                            displayName = "jan.kowalski99",
                            email = "jan.kowalski99@gmail.com"
                        )
                    )
                )
            override suspend fun uploadAvatar(userId: String, imageBody: okhttp3.RequestBody, upsert: String): Response<Void> =
                throw UnsupportedOperationException()
            override suspend fun deleteAvatar(userId: String): Response<Void> =
                throw UnsupportedOperationException()
            override suspend fun updateUserAvatarUrl(idFilter: String, request: UpdateAvatarUrlRequest): Response<List<UserSearchResultDto>> =
                throw UnsupportedOperationException()
            override suspend fun saveMyPaymentDetails(request: SavePaymentDetailsRpcRequest): Response<Void> =
                throw UnsupportedOperationException()
            override suspend fun getPaymentDetails(request: GetPaymentDetailsRpcRequest): Response<List<PaymentDetailsDto>> =
                throw UnsupportedOperationException()
        }

        val googleUser = SupabaseUser(
            id = "google-legacy-1",
            email = "jan.kowalski99@gmail.com",
            userMetadata = mapOf("full_name" to "Jan Kowalski"),
            appMetadata = mapOf("provider" to "google", "providers" to listOf("google"))
        )
        fakeApi.idTokenSignInResult = Response.success(
            SupabaseAuthResponse(
                accessToken = "tok-1",
                refreshToken = "ref-1",
                expiresIn = 3600L,
                user = googleUser
            )
        )

        val viewModel = AuthViewModel(apiService = fakeApi, sessionStore = null, profileApiService = fakeProfileApi)
        viewModel.signInWithGoogleIdToken("jwt-token", "nonce-1")
        advanceUntilIdle()

        viewModel.syncProfileNameFromCloud()
        advanceUntilIdle()

        assertTrue(fakeApi.updateAccountProfileCalled)
        assertEquals("Jan Kowalski", fakeApi.lastUpdateAccountProfileRequest?.newUsername)
        assertEquals("Jan Kowalski", viewModel.uiState.value.authenticatedUser?.username)
    }
}
