package com.example.settlr.data.local

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import com.example.settlr.data.model.PickedPhoneContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads display name, email addresses, and phone numbers for a contact URI
 * returned by Android's contact picker.
 */
suspend fun readPickedPhoneContact(context: Context, contactUri: Uri): PickedPhoneContact? =
    withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var contactId: String? = null
        var displayName = ""

        try {
            resolver.query(
                contactUri,
                arrayOf(
                    ContactsContract.Contacts._ID,
                    ContactsContract.Contacts.DISPLAY_NAME_PRIMARY
                ),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                    val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
                    if (idIdx >= 0) contactId = cursor.getString(idIdx)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx).orEmpty().trim()
                }
            }
        } catch (_: Exception) {
            return@withContext null
        }

        val resolvedId = contactId?.takeIf { it.isNotBlank() } ?: return@withContext null
        val emails = mutableListOf<String>()
        val phones = mutableListOf<String>()

        try {
            resolver.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Email.ADDRESS),
                "${ContactsContract.CommonDataKinds.Email.CONTACT_ID} = ?",
                arrayOf(resolvedId),
                null
            )?.use { cursor ->
                val addressIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
                while (cursor.moveToNext()) {
                    if (addressIdx >= 0) {
                        val email = cursor.getString(addressIdx)?.trim().orEmpty()
                        if (email.isNotEmpty() && emails.none { it.equals(email, ignoreCase = true) }) {
                            emails.add(email)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Keep display name even if detailed email lookup is blocked or unsupported
        }

        try {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                arrayOf(resolvedId),
                null
            )?.use { cursor ->
                val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    if (numberIdx >= 0) {
                        val phone = cursor.getString(numberIdx)?.trim().orEmpty()
                        if (phone.isNotEmpty() && !phones.contains(phone)) {
                            phones.add(phone)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Keep display name/emails even if phone lookup is blocked or unsupported
        }

        PickedPhoneContact(
            displayName = displayName,
            emails = emails,
            phoneNumbers = phones
        )
    }

