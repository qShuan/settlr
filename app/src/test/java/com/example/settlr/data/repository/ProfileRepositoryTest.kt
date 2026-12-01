package com.example.settlr.data.repository

import com.example.settlr.data.remote.GetPaymentDetailsRpcRequest
import com.example.settlr.data.remote.PaymentDetailsDto
import com.example.settlr.data.remote.ProfileApiService
import com.example.settlr.data.remote.SavePaymentDetailsRpcRequest
import com.example.settlr.data.remote.SupabaseConfig
import com.example.settlr.data.remote.UpdateAvatarUrlRequest
import com.example.settlr.data.remote.UserSearchResultDto
import com.example.settlr.fakes.jsonError
import kotlinx.coroutines.runBlocking
import okhttp3.RequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Response

private class FakeProfileApiService : ProfileApiService {
    var uploadResponse: () -> Response<Void> = { Response.success(null) }
    var updateResponse: (UpdateAvatarUrlRequest) -> Response<List<UserSearchResultDto>> = { req ->
        Response.success(
            listOf(UserSearchResultDto(id = "user-1", username = "jan", avatarUrl = req.avatarUrl))
        )
    }
    var getProfileResponse: () -> Response<List<UserSearchResultDto>> = {
        Response.success(emptyList())
    }

    var uploadedUserId: String? = null
    var uploadedContentType: String? = null
    var uploadedSize: Long = 0L
    var updatedIdFilter: String? = null
    var updatedRequest: UpdateAvatarUrlRequest? = null

    override suspend fun uploadAvatar(
        userId: String,
        imageBody: RequestBody,
        upsert: String
    ): Response<Void> {
        uploadedUserId = userId
        uploadedContentType = imageBody.contentType()?.toString()
        uploadedSize = imageBody.contentLength()
        return uploadResponse()
    }

    override suspend fun deleteAvatar(userId: String): Response<Void> = Response.success(null)

    override suspend fun updateUserAvatarUrl(
        idFilter: String,
        request: UpdateAvatarUrlRequest
    ): Response<List<UserSearchResultDto>> {
        updatedIdFilter = idFilter
        updatedRequest = request
        return updateResponse(request)
    }

    override suspend fun getUserProfile(
        idFilter: String,
        select: String
    ): Response<List<UserSearchResultDto>> {
        return getProfileResponse()
    }

    var paymentDetailsResponse: () -> Response<List<PaymentDetailsDto>> = { Response.success(emptyList()) }
    val savedPaymentDetails = mutableListOf<SavePaymentDetailsRpcRequest>()

    override suspend fun saveMyPaymentDetails(request: SavePaymentDetailsRpcRequest): Response<Void> {
        savedPaymentDetails += request
        return Response.success(null)
    }

    override suspend fun getPaymentDetails(request: GetPaymentDetailsRpcRequest): Response<List<PaymentDetailsDto>> {
        return paymentDetailsResponse()
    }
}

class ProfileRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `uploadAndSaveAvatar uploads jpeg and saves public url to users`() = runBlocking {
        val fakeApi = FakeProfileApiService()
        val repository = ProfileRepository(apiService = fakeApi)
        val avatarFile = tempFolder.newFile("avatar.jpg").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }

        val result = repository.uploadAndSaveAvatar(
            localFile = avatarFile,
            userId = "user-1",
            timestampMillis = 123456L
        )

        val expectedUrl =
            "${SupabaseConfig.PROJECT_URL}/storage/v1/object/public/avatars/user-1/avatar.jpg?t=123456"
        assertTrue(result.isSuccess)
        assertEquals(expectedUrl, result.getOrNull())
        assertEquals("user-1", fakeApi.uploadedUserId)
        assertEquals("image/jpeg", fakeApi.uploadedContentType)
        assertEquals(4L, fakeApi.uploadedSize)
        assertEquals("eq.user-1", fakeApi.updatedIdFilter)
        assertEquals(expectedUrl, fakeApi.updatedRequest?.avatarUrl)
    }

    @Test
    fun `uploadAndSaveAvatar fails when user is not signed in or file missing`() = runBlocking {
        val fakeApi = FakeProfileApiService()
        val repository = ProfileRepository(apiService = fakeApi)
        val missingFile = tempFolder.root.resolve("missing.jpg")

        assertTrue(repository.uploadAndSaveAvatar(missingFile, userId = null).isFailure)
        assertTrue(repository.uploadAndSaveAvatar(missingFile, userId = "user-1").isFailure)
        assertNull(fakeApi.uploadedUserId)
    }

    @Test
    fun `uploadAndSaveAvatar fails when storage upload returns error`() = runBlocking {
        val fakeApi = FakeProfileApiService().apply {
            uploadResponse = { jsonError(403, """{"error":"Unauthorized"}""") }
        }
        val repository = ProfileRepository(apiService = fakeApi)
        val avatarFile = tempFolder.newFile("avatar.jpg").apply { writeBytes(byteArrayOf(1, 2)) }

        val result = repository.uploadAndSaveAvatar(avatarFile, userId = "user-1")

        assertTrue(result.isFailure)
        assertNull(fakeApi.updatedRequest)
    }

    @Test
    fun `uploadAndSaveAvatar fails when users update returns empty list due to RLS`() = runBlocking {
        val fakeApi = FakeProfileApiService().apply {
            updateResponse = { Response.success(emptyList()) }
        }
        val repository = ProfileRepository(apiService = fakeApi)
        val avatarFile = tempFolder.newFile("avatar.jpg").apply { writeBytes(byteArrayOf(1, 2)) }

        val result = repository.uploadAndSaveAvatar(avatarFile, userId = "user-1")

        assertTrue(result.isFailure)
    }

    @Test
    fun `fetchRemoteAvatarUrl returns avatar_url or null`() = runBlocking {
        val fakeApi = FakeProfileApiService().apply {
            getProfileResponse = {
                Response.success(
                    listOf(
                        UserSearchResultDto(
                            id = "user-1",
                            avatarUrl = "https://example.supabase.co/storage/v1/object/public/avatars/user-1/avatar.jpg"
                        )
                    )
                )
            }
        }
        val repository = ProfileRepository(apiService = fakeApi)

        val result = repository.fetchRemoteAvatarUrl("user-1")
        assertTrue(result.isSuccess)
        assertEquals(
            "https://example.supabase.co/storage/v1/object/public/avatars/user-1/avatar.jpg",
            result.getOrNull()
        )
    }

    @Test
    fun `savePaymentDetails sends trimmed phone and iban`() = runBlocking {
        val fakeApi = FakeProfileApiService()
        val repository = ProfileRepository(apiService = fakeApi)

        val result = repository.savePaymentDetails(" +48 501 234 567 ", " PL61109010140000071219812874 ")

        assertTrue(result.isSuccess)
        assertEquals(
            listOf(SavePaymentDetailsRpcRequest("+48 501 234 567", "PL61109010140000071219812874")),
            fakeApi.savedPaymentDetails
        )
    }

    @Test
    fun `fetchPaymentDetails returns null when nothing is stored`() = runBlocking {
        val repository = ProfileRepository(apiService = FakeProfileApiService())

        val result = repository.fetchPaymentDetails("user-2")

        assertTrue(result.isSuccess)
        assertEquals(null, result.getOrNull())
    }

    @Test
    fun `fetchPaymentDetails returns stored values and fails on server error`() = runBlocking {
        val fakeApi = FakeProfileApiService().apply {
            paymentDetailsResponse = { Response.success(listOf(PaymentDetailsDto(phoneNumber = "+48 600 100 200", iban = ""))) }
        }
        val repository = ProfileRepository(apiService = fakeApi)

        assertEquals("+48 600 100 200", repository.fetchPaymentDetails("user-2").getOrNull()?.phoneNumber)

        fakeApi.paymentDetailsResponse = { jsonError(500, "{}") }
        assertTrue(repository.fetchPaymentDetails("user-2").isFailure)
    }
}
