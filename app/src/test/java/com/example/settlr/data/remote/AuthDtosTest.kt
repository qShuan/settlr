package com.example.settlr.data.remote

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AuthDtosTest {

    private val gson = Gson()

    @Test
    fun extractInitials_twoWordName_returnsFirstLettersUppercase() {
        assertEquals("JK", extractInitials("Jan Kowalski"))
        assertEquals("WZ", extractInitials("wiktor zieliński"))
    }

    @Test
    fun extractInitials_delimitersHandledCorrectly() {
        assertEquals("AM", extractInitials("Anna-Maria"))
        assertEquals("JD", extractInitials("john.doe"))
        assertEquals("FB", extractInitials("foo_bar"))
    }

    @Test
    fun extractInitials_singleWord_returnsFirstTwoLetters() {
        assertEquals("WI", extractInitials("Wiktor"))
        assertEquals("AL", extractInitials("alex"))
    }

    @Test
    fun extractInitials_singleLetter_returnsUppercaseLetter() {
        assertEquals("X", extractInitials("x"))
    }

    @Test
    fun extractInitials_nullOrBlank_returnsDefaultFallback() {
        assertEquals("U", extractInitials(null))
        assertEquals("U", extractInitials(""))
        assertEquals("U", extractInitials("   "))
    }

    @Test
    fun supabaseUser_usernameCalculation_checksMetadataAndEmailPriority() {
        // Priority 1: user_metadata["username"]
        val user1 = SupabaseUser(
            email = "test@example.com",
            userMetadata = mapOf("username" to "jankowalski", "display_name" to "Jan K")
        )
        assertEquals("jankowalski", user1.username)

        // Priority 2: user_metadata["display_name"]
        val user2 = SupabaseUser(
            email = "test@example.com",
            userMetadata = mapOf("display_name" to "Jan K")
        )
        assertEquals("Jan K", user2.username)

        // Priority 3: email prefix
        val user3 = SupabaseUser(
            email = "kowalski@settlr.app"
        )
        assertEquals("kowalski", user3.username)

        // All null
        val user4 = SupabaseUser()
        assertNull(user4.username)
    }

    @Test
    fun supabaseUser_initialsCalculation_checksFullNameMetadataPriority() {
        // Full name in metadata
        val user1 = SupabaseUser(
            email = "jan@example.com",
            userMetadata = mapOf("full_name" to "Jan Kowalski")
        )
        assertEquals("JK", user1.initials)

        // Name in metadata
        val user2 = SupabaseUser(
            email = "jan@example.com",
            userMetadata = mapOf("name" to "Marek Nowak")
        )
        assertEquals("MN", user2.initials)

        // Fallback to username / email
        val user3 = SupabaseUser(
            email = "piotr.zielinski@settlr.app"
        )
        assertEquals("PZ", user3.initials)
    }

    @Test
    fun supabaseAuthResponse_getEffectiveUser_prefersNestedUserOverRootId() {
        val nestedUser = SupabaseUser(id = "user-123", email = "nested@settlr.app")
        val response1 = SupabaseAuthResponse(
            accessToken = "jwt-token",
            user = nestedUser,
            id = "root-456",
            email = "root@settlr.app"
        )
        assertEquals("user-123", response1.getEffectiveUser()?.id)
        assertEquals("nested@settlr.app", response1.getEffectiveUser()?.email)

        // When user is null, reconstructs from root id and email
        val response2 = SupabaseAuthResponse(
            id = "root-456",
            email = "root@settlr.app"
        )
        val reconstructed = response2.getEffectiveUser()
        assertNotNull(reconstructed)
        assertEquals("root-456", reconstructed?.id)
        assertEquals("root@settlr.app", reconstructed?.email)

        // When both are null
        val response3 = SupabaseAuthResponse()
        assertNull(response3.getEffectiveUser())
    }

    @Test
    fun supabaseAuthResponse_getErrorMessage_resolvesInPriorityOrder() {
        val r1 = SupabaseAuthResponse(message = "msg1", msg = "msg2", errorDescription = "desc", error = "err")
        assertEquals("msg1", r1.getErrorMessage())

        val r2 = SupabaseAuthResponse(msg = "msg2", errorDescription = "desc", error = "err")
        assertEquals("msg2", r2.getErrorMessage())

        val r3 = SupabaseAuthResponse(errorDescription = "desc", error = "err")
        assertEquals("desc", r3.getErrorMessage())

        val r4 = SupabaseAuthResponse(error = "err")
        assertEquals("err", r4.getErrorMessage())

        val r5 = SupabaseAuthResponse()
        assertNull(r5.getErrorMessage())
    }

    @Test
    fun supabaseAuthDtos_serializationAndDeserialization() {
        val signUpReq = SupabaseSignUpRequest(
            email = "newuser@settlr.app",
            password = "SecretPassword123",
            data = mapOf("username" to "newuser")
        )
        val json = gson.toJson(signUpReq)
        val fromJson = gson.fromJson(json, SupabaseSignUpRequest::class.java)
        assertEquals(signUpReq.email, fromJson.email)
        assertEquals(signUpReq.password, fromJson.password)
        assertEquals("newuser", fromJson.data?.get("username"))

        val loginReq = SupabaseLoginRequest("user@settlr.app", "pass")
        val loginJson = gson.toJson(loginReq)
        val loginFromJson = gson.fromJson(loginJson, SupabaseLoginRequest::class.java)
        assertEquals(loginReq.email, loginFromJson.email)
        assertEquals(loginReq.password, loginFromJson.password)
    }
}

