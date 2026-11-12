package com.example.settlr.data.local

import android.content.Context

/**
 * Stores per-group participant preferences locally in SharedPreferences,
 * such as excluding a participant from default selection in new expenses.
 */
object GroupMemberPreferences {
    private const val PREFS_NAME = "settlr_group_member_prefs"
    private const val KEY_EXCLUDED_PREFIX = "excluded_members_"

    fun getExcludedMemberIds(context: Context, groupId: String): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet("$KEY_EXCLUDED_PREFIX$groupId", emptySet())?.toSet() ?: emptySet()
    }

    fun isMemberExcluded(context: Context, groupId: String, userId: String): Boolean {
        return userId in getExcludedMemberIds(context, groupId)
    }

    fun setMemberExcluded(context: Context, groupId: String, userId: String, excluded: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = getExcludedMemberIds(context, groupId).toMutableSet()
        if (excluded) {
            current.add(userId)
        } else {
            current.remove(userId)
        }
        prefs.edit().putStringSet("$KEY_EXCLUDED_PREFIX$groupId", current).apply()
    }
}

