package com.example.settlr.data.remote

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class SessionManagerTest {

    @Before
    fun setUp() {
        SessionManager.clear()
    }

    @After
    fun tearDown() {
        SessionManager.clear()
    }

    @Test
    fun sessionManager_initiallyEmpty() {
        assertNull(SessionManager.accessToken)
        assertNull(SessionManager.currentUserId)
    }

    @Test
    fun sessionManager_setSession_updatesTokenAndUserId() {
        SessionManager.setSession("jwt.token.sample", "user-uuid-999")
        assertEquals("jwt.token.sample", SessionManager.accessToken)
        assertEquals("user-uuid-999", SessionManager.currentUserId)
    }

    @Test
    fun sessionManager_clear_resetsSessionToNull() {
        SessionManager.setSession("sample-token", "user-id")
        SessionManager.clear()
        assertNull(SessionManager.accessToken)
        assertNull(SessionManager.currentUserId)
    }
}

