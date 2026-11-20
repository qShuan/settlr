package com.example.settlr.data.local

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.settlr.MainActivity
import com.example.settlr.R
import com.example.settlr.data.remote.NotificationDto

/**
 * Manages Android local system notifications for incoming reminders and settlement alerts,
 * respecting the user's `pushNotificationsEnabled` preference and Android 13+ runtime permission.
 */
object NotificationHelper {
    private const val CHANNEL_ID = "settlr_reminders"
    private const val CHANNEL_NAME = "Przypomnienia i rozliczenia"
    private const val CHANNEL_DESC = "Powiadomienia o przypomnieniach spłat i aktywności w grupach"
    private const val PREFS_SHOWN = "settlr_shown_notifications"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = CHANNEL_DESC
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasSystemPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Shows system notifications for any unread notifications not yet displayed on this device
     * when [notificationsEnabled] is true.
     */
    fun notifyNewUnread(
        context: Context,
        userId: String?,
        notifications: List<NotificationDto>,
        notificationsEnabled: Boolean
    ) {
        if (!notificationsEnabled || userId.isNullOrBlank()) return
        if (!hasSystemPermission(context)) return

        val prefs = context.getSharedPreferences(PREFS_SHOWN, Context.MODE_PRIVATE)
        val key = "shown_$userId"
        val alreadyShown = prefs.getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf()
        val unread = notifications.filter { !it.isRead && it.id !in alreadyShown }
        if (unread.isEmpty()) return

        ensureChannel(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val manager = NotificationManagerCompat.from(context)
        for (item in unread.take(5)) {
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher_round)
                .setContentTitle(item.title.ifBlank { "Settlr" })
                .setContentText(item.body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(item.body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            try {
                manager.notify(item.id.hashCode(), notification)
            } catch (_: SecurityException) {
                break
            }
            alreadyShown.add(item.id)
        }

        // Keep bounded history
        val trimmed = if (alreadyShown.size > 200) alreadyShown.toList().takeLast(200).toSet() else alreadyShown
        prefs.edit().putStringSet(key, trimmed).apply()
    }
}
