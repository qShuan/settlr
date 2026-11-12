package com.example.settlr.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneContactModelsTest {

    @Test
    fun `PickedPhoneContact computes bestLabel and detailText cleanly`() {
        val contact = PickedPhoneContact(
            displayName = " Jan Kowalski ",
            emails = listOf("jan@example.com"),
            phoneNumbers = listOf("+48 501 234 567")
        )
        assertEquals("Jan Kowalski", contact.bestLabel)
        assertEquals("jan@example.com • +48 501 234 567", contact.detailText)
        assertFalse(contact.isEmpty)

        val phoneOnly = PickedPhoneContact(
            displayName = "",
            phoneNumbers = listOf("501234567")
        )
        assertEquals("501234567", phoneOnly.bestLabel)
        assertEquals("501234567", phoneOnly.detailText)
        assertFalse(phoneOnly.isEmpty)

        val empty = PickedPhoneContact(displayName = "   ")
        assertTrue(empty.isEmpty)
        assertEquals("Kontakt", empty.bestLabel)
    }

    @Test
    fun `buildContactSearchQueries orders emails before displayName and deduplicates`() {
        val contact = PickedPhoneContact(
            displayName = "Jan@Example.com",
            emails = listOf(" jan@example.com ", "work@example.com", "JAN@EXAMPLE.COM"),
            phoneNumbers = listOf("+48 501 234 567")
        )
        assertEquals(
            listOf("jan@example.com", "work@example.com"),
            buildContactSearchQueries(contact)
        )
    }

    @Test
    fun `buildContactSearchQueries skips single-char display names`() {
        val shortNameContact = PickedPhoneContact(
            displayName = "A",
            emails = emptyList(),
            phoneNumbers = listOf("123456789")
        )
        assertTrue(buildContactSearchQueries(shortNameContact).isEmpty())

        val validNameContact = PickedPhoneContact(
            displayName = "Ola",
            emails = listOf("ola@test.pl")
        )
        assertEquals(listOf("ola@test.pl", "Ola"), buildContactSearchQueries(validNameContact))
    }

    @Test
    fun `normalizePhoneForSmsUri strips spaces and formatting while keeping leading plus`() {
        assertEquals("+48501234567", normalizePhoneForSmsUri(" +48 501-234 (567) "))
        assertEquals("501234567", normalizePhoneForSmsUri("501 234 567"))
        assertEquals("", normalizePhoneForSmsUri("   "))
    }

    @Test
    fun `buildGroupInviteMessage formats group invitation code cleanly`() {
        assertEquals(
            "Dołącz do mojej grupy rozliczeniowej \"Tatry\" w Settlr. Kod zaproszenia: 3f82a1bc-78d1",
            buildGroupInviteMessage("Tatry", "3f82a1bc-78d1")
        )
        assertEquals(
            "Dołącz do mojej grupy rozliczeniowej \"Tatry\" w Settlr. Kod zaproszenia: abc",
            buildGroupInviteMessage("Tatry", "https://settlr.app/join/abc")
        )
    }
}

