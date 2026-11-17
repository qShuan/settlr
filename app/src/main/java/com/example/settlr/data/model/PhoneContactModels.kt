package com.example.settlr.data.model

/**
 * Details extracted from a contact selected in the device address book.
 */
data class PickedPhoneContact(
    val displayName: String,
    val emails: List<String> = emptyList(),
    val phoneNumbers: List<String> = emptyList()
) {
    val primaryEmail: String?
        get() = emails.firstOrNull { it.isNotBlank() }?.trim()

    val primaryPhone: String?
        get() = phoneNumbers.firstOrNull { it.isNotBlank() }?.trim()

    val bestLabel: String
        get() = displayName.trim().ifBlank { primaryEmail ?: primaryPhone ?: "Kontakt" }

    val detailText: String
        get() = listOfNotNull(primaryEmail, primaryPhone)
            .distinct()
            .joinToString(" • ")

    val isEmpty: Boolean
        get() = displayName.isBlank() && primaryEmail == null && primaryPhone == null
}

/**
 * Builds an ordered list of deduplicated search queries to match a phone contact
 * against Settlr user profiles (emails first, then display name if at least 2 characters).
 */
fun buildContactSearchQueries(contact: PickedPhoneContact): List<String> {
    val queries = mutableListOf<String>()
    val seenLower = mutableSetOf<String>()

    fun addIfNew(value: String?) {
        val trimmed = value?.trim().orEmpty()
        if (trimmed.length >= 2 && seenLower.add(trimmed.lowercase())) {
            queries.add(trimmed)
        }
    }

    contact.emails.forEach { addIfNew(it) }
    addIfNew(contact.displayName)
    return queries
}

/**
 * Normalizes a phone number string so it can be safely passed in an `smsto:` URI.
 */
fun normalizePhoneForSmsUri(phone: String): String {
    val trimmed = phone.trim()
    if (trimmed.isEmpty()) return ""
    val hasLeadingPlus = trimmed.startsWith("+")
    val digits = trimmed.filter { it.isDigit() }
    return if (hasLeadingPlus && digits.isNotEmpty()) "+$digits" else digits
}

/**
 * Builds the invitation message containing the in-app group invite code.
 */
fun buildGroupInviteMessage(groupName: String, inviteCode: String): String {
    val cleanCode = inviteCode.trim()
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("settlr://join/")
        .removePrefix("settlr.app/join/")
    return "Dołącz do mojej grupy rozliczeniowej \"$groupName\" w Settlr. Kod zaproszenia: $cleanCode"
}

