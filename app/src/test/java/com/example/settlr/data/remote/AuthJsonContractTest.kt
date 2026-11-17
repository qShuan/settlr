package com.example.settlr.data.remote

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Checks the JSON contract with Supabase GoTrue/PostgREST: field names on the wire
 * and parsing of realistic server payloads.
 */
class AuthJsonContractTest {

    private val gson = Gson()

    // ---------- parsing server payloads ----------

    @Test
    fun loginResponse_realisticPayload_isParsed() {
        val json = """
            {
              "access_token": "eyJ.abc.def",
              "token_type": "bearer",
              "expires_in": 3600,
              "refresh_token": "r",
              "user": {
                "id": "11111111-2222-3333-4444-555555555555",
                "email": "jan@settlr.app",
                "created_at": "2026-01-02T03:04:05Z",
                "user_metadata": {"username": "jan", "display_name": "jan"}
              }
            }
        """.trimIndent()

        val response = gson.fromJson(json, SupabaseAuthResponse::class.java)

        assertEquals("eyJ.abc.def", response.accessToken)
        assertEquals("bearer", response.tokenType)
        val user = response.getEffectiveUser()!!
        assertEquals("11111111-2222-3333-4444-555555555555", user.id)
        assertEquals("2026-01-02T03:04:05Z", user.createdAt)
        assertEquals("jan", user.username)
        assertNull(response.getErrorMessage())
    }

    @Test
    fun signUpResponse_withoutSession_hasRootLevelUserAndNoToken() {
        val json = """{"id":"abc","email":"new@settlr.app","aud":"authenticated"}"""

        val response = gson.fromJson(json, SupabaseAuthResponse::class.java)

        assertTrue(response.accessToken.isNullOrBlank())
        assertEquals("abc", response.getEffectiveUser()?.id)
        assertEquals("new@settlr.app", response.getEffectiveUser()?.email)
    }

    @Test
    fun errorPayloads_useDifferentFieldsPerEndpoint() {
        val gotrue = gson.fromJson(
            """{"code":400,"error_code":"invalid_credentials","msg":"Invalid login credentials"}""",
            SupabaseAuthResponse::class.java
        )
        assertEquals("Invalid login credentials", gotrue.getErrorMessage())
        assertEquals("invalid_credentials", gotrue.errorCode)

        val oauth = gson.fromJson(
            """{"error":"invalid_grant","error_description":"Email not confirmed"}""",
            SupabaseAuthResponse::class.java
        )
        assertEquals("Email not confirmed", oauth.getErrorMessage())

        val postgrest = gson.fromJson(
            """{"code":"PGRST","message":"JWT expired","details":null,"hint":null}""",
            SupabaseAuthResponse::class.java
        )
        assertEquals("JWT expired", postgrest.getErrorMessage())
    }

    @Test
    fun emptyJsonObject_yieldsEmptyResponse() {
        val response = gson.fromJson("{}", SupabaseAuthResponse::class.java)
        assertNull(response.accessToken)
        assertNull(response.getEffectiveUser())
        assertNull(response.getErrorMessage())
    }

    // ---------- request wire format ----------

    @Test
    fun emailForUsernameRequest_serializesAsPUsername() {
        val json = JsonParser.parseString(gson.toJson(EmailForUsernameRequest("wiktor"))).asJsonObject
        assertEquals("wiktor", json.get("p_username").asString)
        assertFalse(json.has("username"))
    }

    @Test
    fun signUpRequest_withoutMetadata_omitsDataField() {
        val json = JsonParser.parseString(gson.toJson(SupabaseSignUpRequest("a@b.pl", "pw"))).asJsonObject
        assertEquals("a@b.pl", json.get("email").asString)
        assertEquals("pw", json.get("password").asString)
        assertFalse(json.has("data"))
    }

    @Test
    fun signUpRequest_withMetadata_nestsItUnderData() {
        val request = SupabaseSignUpRequest("a@b.pl", "pw", mapOf("username" to "u"))
        val json = JsonParser.parseString(gson.toJson(request)).asJsonObject
        assertEquals("u", json.getAsJsonObject("data").get("username").asString)
    }

    // ---------- SupabaseUser edge cases ----------

    @Test
    fun supabaseUser_nonStringUsernameMetadata_fallsThroughToNextSource() {
        val user = SupabaseUser(
            email = "fallback@settlr.app",
            userMetadata = mapOf("username" to 42, "display_name" to true)
        )
        assertEquals("fallback", user.username)
    }

    @Test
    fun supabaseUser_blankFullName_fallsBackToUsernameForInitials() {
        val user = SupabaseUser(
            email = "x@y.pl",
            userMetadata = mapOf("full_name" to "   ", "username" to "marek nowak")
        )
        assertEquals("MN", user.initials)
    }

    @Test
    fun supabaseUser_fullNameWinsOverNameForInitials() {
        val user = SupabaseUser(userMetadata = mapOf("full_name" to "Anna Nowak", "name" to "Zofia Kot"))
        assertEquals("AN", user.initials)
    }

    @Test
    fun supabaseUser_withNoDataAtAll_hasDefaultInitials() {
        assertEquals("U", SupabaseUser().initials)
        assertNull(SupabaseUser().username)
    }

    @Test
    fun supabaseUser_emailWithoutAtSign_usesWholeEmailAsUsername() {
        assertEquals("localonly", SupabaseUser(email = "localonly").username)
    }

    // ---------- extractInitials edge cases ----------

    @Test
    fun extractInitials_extraSeparatorsAndWhitespace_areIgnored() {
        assertEquals("JK", extractInitials("  jan   kowalski  "))
        assertEquals("AB", extractInitials("a..b"))
        assertEquals("AB", extractInitials("a b c d"))
    }

    @Test
    fun extractInitials_polishDiacritics_areUppercasedCorrectly() {
        assertEquals("ŁŻ", extractInitials("łukasz żak"))
        assertEquals("ŻÓ", extractInitials("żółw"))
    }

    @Test
    fun extractInitials_twoCharacterWord_returnsBothUppercase() {
        assertEquals("AB", extractInitials("ab"))
    }
}
