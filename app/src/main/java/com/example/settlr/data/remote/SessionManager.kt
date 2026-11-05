package com.example.settlr.data.remote

/**
 * Singleton that holds the current user's authentication session.
 * Used by [ApiClient] to attach the user's JWT token to API requests,
 * so that Supabase RLS policies can identify the user via auth.uid().
 */
object SessionManager {
    var accessToken: String? = null
        private set
    var currentUserId: String? = null
        private set

    fun setSession(token: String?, userId: String?) {
        accessToken = token
        currentUserId = userId
    }

    fun clear() {
        accessToken = null
        currentUserId = null
    }
}

