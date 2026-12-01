package com.example.settlr.data.local

import android.content.Context
import com.example.settlr.data.model.SavedFriendRecord
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Persists manually added Settlr friends per signed-in user in SharedPreferences.
 */
object UserFriendsPreferences {

    private const val PREFS_NAME = "settlr_friends_prefs"
    private const val KEY_SAVED_FRIENDS = "saved_friends"

    private val gson = Gson()
    private val listType = object : TypeToken<List<SavedFriendRecord>>() {}.type

    private fun scopedKey(userId: String?): String {
        val scope = userId?.takeIf { it.isNotBlank() } ?: "guest"
        return "${scope}_$KEY_SAVED_FRIENDS"
    }

    /**
     * Loads the list of saved friends for [userId].
     */
    fun load(context: Context, userId: String?): List<SavedFriendRecord> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return deserialize(prefs.getString(scopedKey(userId), null))
    }

    /** Forgets the friends saved by [userId] on this device. */
    fun clear(context: Context, userId: String?) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().remove(scopedKey(userId)).apply()
    }

    /**
     * Adds or updates [friend] in the persisted friends list for [userId] and returns the updated list.
     */
    fun addFriend(
        context: Context,
        userId: String?,
        friend: SavedFriendRecord
    ): List<SavedFriendRecord> {
        val current = load(context, userId).filterNot { it.userId == friend.userId }
        val updated = listOf(friend) + current
        saveAll(context, userId, updated)
        return updated
    }

    /**
     * Removes [friendUserId] from the persisted friends list for [userId] and returns the updated list.
     */
    fun removeFriend(
        context: Context,
        userId: String?,
        friendUserId: String
    ): List<SavedFriendRecord> {
        val updated = load(context, userId).filterNot { it.userId == friendUserId }
        saveAll(context, userId, updated)
        return updated
    }

    /**
     * Serializes a list of [SavedFriendRecord] items to JSON.
     */
    fun serialize(friends: List<SavedFriendRecord>): String = gson.toJson(friends)

    /**
     * Parses saved friends JSON safely, returning an empty list on blank or malformed input.
     */
    fun deserialize(rawJson: String?): List<SavedFriendRecord> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return try {
            gson.fromJson<List<SavedFriendRecord>>(rawJson, listType)
                ?.filter { it.userId.isNotBlank() }
                .orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveAll(
        context: Context,
        userId: String?,
        friends: List<SavedFriendRecord>
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(scopedKey(userId), serialize(friends))
            .apply()
    }
}

