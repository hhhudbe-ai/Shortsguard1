package com.shortsguard.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.shortsguard.app.R
import com.shortsguard.app.data.GuardStore
import com.shortsguard.app.ui.MainActivity
import com.shortsguard.app.util.humanSpan

object Notifier {
    private const val CH_WARN = "warn_v1"
    private const val CH_INFO = "info_v1"
    private const val ID_WARN = 1001
    private const val ID_BLOCK = 1002

    private const val CH_SLEEP = "sleep_v1"
    private const val ID_SLEEP = 1003

    private val BUZZ = longArrayOf(0, 350, 120, 350, 120, 650)

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val warn = NotificationChannel(CH_WARN, "Scroll warnings", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "The \"Are you sure?\" nudge when your free short-video time is used up."
            // The buzz is played by the app itself (see buzz()), so it is not doubled by the channel.
            enableVibration(false)
        }
        val info = NotificationChannel(CH_INFO, "Block status", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Tells you when short videos get blocked."
            enableVibration(false)
        }
        nm.createNotificationChannel(warn)
        nm.createNotificationChannel(info)
        nm.createNotificationChannel(
            NotificationChannel(CH_SLEEP, "Sleep time warnings", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    private fun canNotify(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    @Suppress("DEPRECATION")
    fun buzz(ctx: Context) {
        val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (!v.hasVibrator()) return
        v.vibrate(VibrationEffect.createWaveform(BUZZ, -1))
    }

    private fun openApp(ctx: Context): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(ctx, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun action(ctx: Context, code: Int, act: String): PendingIntent {
        val i = Intent(ctx, ActionReceiver::class.java).setAction(act)
        return PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** The "Are you sure you want to continue scrolling?" notification, with a buzz. */
    fun warn(ctx: Context, store: GuardStore = GuardStore.get(ctx)) {
        if (store.vibrate) buzz(ctx)
        if (!canNotify(ctx)) return

        val used = humanSpan(store.freeSec)
        val grace = humanSpan(store.graceSec)
        val body = "You've spent $used on short videos. Are you sure you want to continue scrolling? " +
            "Shorts will be blocked after $grace more."

        val n = NotificationCompat.Builder(ctx, CH_WARN)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle("Still scrolling? Are you sure?")
            .setContentText("$used used. $grace until Shorts get blocked.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setColor(0xFFFFB547.toInt())
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .addAction(0, "I'm done", action(ctx, 1, ActionReceiver.ACTION_STOP))
            .addAction(0, "Keep going", action(ctx, 2, ActionReceiver.ACTION_CONTINUE))
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(ID_WARN, n)
        } catch (_: SecurityException) {
        }
    }

    fun blocked(ctx: Context, store: GuardStore = GuardStore.get(ctx)) {
        if (store.vibrate) buzz(ctx)
        if (!canNotify(ctx)) return
        val snap = store.snapshot()
        val n = NotificationCompat.Builder(ctx, CH_INFO)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle("Short videos are blocked")
            .setContentText("Locked for ${humanSpan(snap.blockRemainingMs / 1000)}. Go do something real.")
            .setColor(0xFFFF6B6B.toInt())
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(ID_BLOCK, n)
        } catch (_: SecurityException) {
        }
    }

    fun sleepWarning(ctx: Context, minutes: Int) {
        post(ctx, CH_SLEEP, ID_SLEEP, "Sleep time soon", "Your phone will be blocked in $minutes ${if (minutes == 1) "minute" else "minutes"} (at 23:00).")
    }

    fun youtubeBlocked(ctx: Context) {
        post(ctx, CH_INFO, ID_BLOCK, "YouTube is blocked", "40 minutes of long videos in a row. Locked for 4 hours.")
    }

    private fun post(ctx: Context, channel: String, id: Int, title: String, text: String) {
        ensureChannels(ctx)
        if (GuardStore.get(ctx).vibrate) buzz(ctx)
        if (!canNotify(ctx)) return
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(id, n)
        } catch (_: SecurityException) {
        }
    }

    fun cancelWarning(ctx: Context) {
        NotificationManagerCompat.from(ctx).cancel(ID_WARN)
    }
}
