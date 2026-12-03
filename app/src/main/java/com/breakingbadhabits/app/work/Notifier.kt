package com.breakingbadhabits.app.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.breakingbadhabits.app.AppChannel
import com.breakingbadhabits.app.MainActivity
import com.breakingbadhabits.app.R
import com.breakingbadhabits.app.data.settings.NotificationStyle
import com.breakingbadhabits.core.Reminders

/**
 * Posts a reminder. Reminders carry quest counts, and a nudge one quest's name, its usual time
 * and its streak: no budget or health figures ever reach the lock screen. In BBH Lab the title is marked TEST so a Lab reminder can't be
 * taken for the real app's.
 *
 * Three looks (Settings → Reminders → Style): Progress draws today's share as a ring and a bar with a filling flask in the ring,
 * Logo puts the app's logo inside that ring, Classic is the old "[SYSTEM]" text.
 */
object Notifier {
    private const val CHANNEL = "reminders"

    /** Crystal blue: the app's primary colour. Tints the small icon and the app name. */
    private const val ACCENT = 0xFF5CC8F5.toInt()
    /** Heat red: an evening reminder when midnight would add heat. */
    private const val URGENT = 0xFFE5533D.toInt()
    private const val RING_BACK = 0xFF101814.toInt()
    private const val RING_TRACK = 0xFF2A3F33.toInt()
    private const val RING_TEXT = 0xFFE8F2ED.toInt()

    /** Test notifications get their own ids, so they never replace a real reminder. */
    private const val TEST_ID_OFFSET = 8000

    /** Whether Android will let this app show notifications at all. */
    fun allowed(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    /**
     * Shows [card] in [style]. [test] marks it as a test from Settings (its own id, and a
     * "Test notification" line) so it never stands in for, or replaces, a real reminder.
     */
    fun show(
        context: Context,
        kind: ReminderKind,
        card: Reminders.Card,
        style: NotificationStyle,
        test: Boolean = false,
    ) {
        if (!allowed(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        // minSdk is 26, so channels always exist.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Quest reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A nudge about one quest during the day, and an evening warning before the day closes"
            }
        )
        val id = kind.notificationId + if (test) TEST_ID_OFFSET else 0
        val open = PendingIntent.getActivity(
            context,
            id,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        when (style) {
            NotificationStyle.CLASSIC -> {
                val title = if (AppChannel.isLab) "TEST · ${card.classic.title}" else card.classic.title
                builder.setContentTitle(title).setContentText(card.classic.body)
                if (test) builder.setSubText("Test notification")
            }
            NotificationStyle.CLEAN, NotificationStyle.PROGRESS -> {
                val title = if (AppChannel.isLab) "TEST · ${card.title}" else card.title
                val color = if (card.urgent) URGENT else ACCENT
                builder
                    .setContentTitle(title)
                    .setContentText(card.body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(card.body))
                    .setColor(color)
                    .setSubText(subText(kind, test))
                if (card.total > 0) {
                    // Progress: the count in the ring. Logo: the app's logo in the ring.
                    val center = if (style == NotificationStyle.CLEAN) logo(context) else null
                    builder.setLargeIcon(ring(context, card.done, card.total, color, center))
                    builder.setProgress(card.total, card.done, false)
                } else if (style == NotificationStyle.CLEAN) {
                    logo(context)?.let(builder::setLargeIcon)
                }
            }
        }
        if (kind == ReminderKind.MORNING) {
            // A nudge names a quest. If the phone hides private content on the lock screen, show
            // this instead.
            builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            builder.setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(if (AppChannel.isLab) "TEST · A quest is waiting" else "A quest is waiting")
                    .setColor(if (card.urgent) URGENT else ACCENT)
                    .build()
            )
        }
        manager.notify(id, builder.build())
    }

    private fun subText(kind: ReminderKind, test: Boolean): String {
        val part = when (kind) {
            ReminderKind.MORNING -> "Nudge"
            ReminderKind.EVENING -> "Evening"
        }
        return if (test) "$part · test" else part
    }

    /**
     * The app's launcher logo in full colour (green tile, or hazard yellow in BBH Lab), for the
     * large icon. Null if it can't be drawn, and the notification goes without.
     */
    private fun logo(context: Context): Bitmap? = runCatching {
        val icon = ContextCompat.getDrawable(context, R.mipmap.ic_launcher) ?: return null
        val size = context.resources.getDimensionPixelSize(android.R.dimen.notification_large_icon_width)
            .coerceAtLeast(96)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, size, size)
        icon.draw(Canvas(bitmap))
        bitmap
    }.getOrNull()

    /**
     * Today's count drawn as a ring for the large icon, with "done/total" in the middle, or
     * [center] (the app's logo) cut to a circle inside the ring when given.
     */
    private fun ring(context: Context, done: Int, total: Int, color: Int, center: Bitmap? = null): Bitmap {
        val size = context.resources.getDimensionPixelSize(android.R.dimen.notification_large_icon_width)
            .coerceAtLeast(96)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        paint.style = Paint.Style.FILL
        paint.color = RING_BACK
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)

        val stroke = size * 0.10f
        val inset = stroke / 2 + size * 0.06f
        val box = RectF(inset, inset, size - inset, size - inset)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = RING_TRACK
        canvas.drawArc(box, 0f, 360f, false, paint)
        val sweep = 360f * done.coerceIn(0, total) / total
        if (sweep > 0f) {
            paint.color = color
            canvas.drawArc(box, -90f, sweep, false, paint)
        }

        if (center != null) {
            // The logo fills the hole of the ring, with a small gap.
            val hole = inset + stroke / 2 + size * 0.04f
            val inner = RectF(hole, hole, size - hole, size - hole)
            val clip = android.graphics.Path().apply { addOval(inner, android.graphics.Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(clip)
            // Zoom in on the middle of the logo, where the tile and hat are, so they stay legible.
            val w = center.width
            val crop = android.graphics.Rect((w * 0.18f).toInt(), (w * 0.18f).toInt(), (w * 0.82f).toInt(), (w * 0.82f).toInt())
            canvas.drawBitmap(center, crop, inner, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
            return bitmap
        }

        beaker(canvas, size, done.coerceIn(0, total).toFloat() / total, color)
        return bitmap
    }

    /**
     * A small flask in the middle of the ring, filled to the day's share in [color]: empty in
     * the morning, full when everything's done. The counts are in the words, not drawn here.
     */
    private fun beaker(canvas: Canvas, size: Int, fill: Float, color: Int) {
        val side = size * 0.42f
        val left = (size - side) / 2f
        val top = (size - side) / 2f
        fun x(u: Float) = left + side * u
        fun y(v: Float) = top + side * v
        val flask = android.graphics.Path().apply {
            moveTo(x(0.38f), y(0.06f))
            lineTo(x(0.38f), y(0.38f))
            lineTo(x(0.10f), y(0.84f))
            quadTo(x(0.05f), y(0.95f), x(0.18f), y(0.95f))
            lineTo(x(0.82f), y(0.95f))
            quadTo(x(0.95f), y(0.95f), x(0.90f), y(0.84f))
            lineTo(x(0.62f), y(0.38f))
            lineTo(x(0.62f), y(0.06f))
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (fill > 0f) {
            // Liquid rises from the bottom (y 0.95) to the top of the body (y 0.40) as the day fills.
            val surface = 0.95f - fill * 0.55f
            canvas.save()
            canvas.clipPath(flask)
            paint.style = Paint.Style.FILL
            paint.color = color
            canvas.drawRect(x(0f), y(surface), x(1f), y(1f), paint)
            canvas.restore()
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = size * 0.035f
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = RING_TEXT
        canvas.drawPath(flask, paint)
        // The rim.
        canvas.drawLine(x(0.30f), y(0.06f), x(0.70f), y(0.06f), paint)
    }
}
