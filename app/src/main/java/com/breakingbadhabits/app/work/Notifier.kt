package com.breakingbadhabits.app.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.MainActivity
import com.breakingbadhabits.app.R
import com.breakingbadhabits.core.Reminders

/**
 * Posts a reminder. Reminders carry quest counts and nothing else: no budget or health figures
 * ever reach the lock screen. In BBH Lab the title is marked TEST so a Lab reminder can't be
 * taken for the real app's.
 */
object Notifier {
    private const val CHANNEL = "reminders"

    /** Whether Android will let this app show notifications at all. */
    fun allowed(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun show(context: Context, kind: ReminderKind, message: Reminders.Message) {
        if (!allowed(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        // minSdk is 26, so channels always exist.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Quest reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A morning heads-up and an evening warning before the day closes"
            }
        )
        val open = PendingIntent.getActivity(
            context,
            kind.notificationId,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = if (AppChannel.isLab) "TEST · ${message.title}" else message.title
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message.body)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        manager.notify(kind.notificationId, notification)
    }
}
