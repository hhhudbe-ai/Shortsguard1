package com.shortsguard.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.shortsguard.app.data.GuardStore
import com.shortsguard.app.notify.Notifier
import com.shortsguard.app.notify.SleepReceiver
import java.util.Calendar

/** Sleep time, 23:00 to 06:30. ShortsGuard never rings an alarm: your Clock app does the waking. */
object SleepMode {
    private const val START = 23 * 60
    private const val END = 6 * 60 + 30
    private val WARN_BEFORE = listOf(30, 20, 10, 5)
    private const val INVERSION = "accessibility_display_inversion_enabled"

    /** Social media, Google, browsers and Blackjack. Add or remove package names here. */
    val BLOCKED_APPS = setOf(
        "com.google.android.youtube",
        "com.instagram.android",
        "com.instagram.barcelona", // Threads
        "com.facebook.katana",
        "com.facebook.lite",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "video.like",
        "com.kwai.video",
        "co.triller.droid",
        "com.twitter.android", // X
        "com.snapchat.android",
        "com.reddit.frontpage",
        "com.pinterest",
        "com.linkedin.android",
        "com.discord",
        "com.google.android.googlequicksearchbox", // Google
        "com.android.chrome",
        "com.sec.android.app.sbrowser", // Samsung Internet
        "org.mozilla.firefox",
        "com.brave.browser",
        "com.microsoft.emmx",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.duckduckgo.mobile.android",
        "com.kamagames.blackjack",
    )

    /** Never blocked: calls, emergencies and the Clock / alarm app. */
    val PHONE_AND_CLOCK = setOf(
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.google.android.dialer",
        "com.android.dialer",
        "com.android.incallui",
        "com.android.phone",
        "com.android.server.telecom",
        "com.sec.android.app.clockpackage",
        "com.google.android.deskclock",
    )

    private fun minuteOfDay(now: Long): Int {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    fun isSleeping(now: Long = System.currentTimeMillis()): Boolean {
        val m = minuteOfDay(now)
        return m >= START || m < END
    }

    /** The next time the clock shows this minute of the day. */
    private fun nextAt(minute: Int, now: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c.set(Calendar.HOUR_OF_DAY, minute / 60)
        c.set(Calendar.MINUTE, minute % 60)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        if (c.timeInMillis <= now) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    fun sleepEnd(now: Long = System.currentTimeMillis()): Long = nextAt(END, now)

    /** Brings the phone in line with the clock. Safe to call as often as needed. */
    fun sync(ctx: Context, now: Long = System.currentTimeMillis()) {
        val store = GuardStore.get(ctx)
        val sleeping = isSleeping(now)
        if (!sleeping) store.clearSleepState()
        applyInversion(ctx, store, sleeping)
        warnIfDue(ctx, store, now)
        schedule(ctx, now)
    }

    private fun applyInversion(ctx: Context, store: GuardStore, sleeping: Boolean) {
        try {
            val cr = ctx.contentResolver
            val on = Settings.Secure.getInt(cr, INVERSION, 0) == 1
            if (sleeping && !on) {
                Settings.Secure.putInt(cr, INVERSION, 1)
                store.invertedByUs = true
            } else if (!sleeping && store.invertedByUs) {
                Settings.Secure.putInt(cr, INVERSION, 0)
                store.invertedByUs = false
            }
        } catch (_: SecurityException) {
            // The one-time adb permission has not been granted yet.
        }
    }

    private fun warnIfDue(ctx: Context, store: GuardStore, now: Long) {
        val left = START - minuteOfDay(now)
        // The closest warning that is due, so a phone that was off does not get all four at once.
        val due = WARN_BEFORE.filter { left in 1..it }.minOrNull() ?: return
        val c = Calendar.getInstance()
        c.timeInMillis = now
        val key = "${c.get(Calendar.YEAR)}-${c.get(Calendar.DAY_OF_YEAR)}-$due"
        if (store.lastSleepWarning == key) return
        store.lastSleepWarning = key
        Notifier.sleepWarning(ctx, left)
    }

    private var scheduledAt = 0L

    /** A silent wake-up for the next warning, 23:00 or 06:30. */
    private fun schedule(ctx: Context, now: Long) {
        val next = (WARN_BEFORE.map { START - it } + START + END).minOf { nextAt(it, now) }
        if (next == scheduledAt) return
        scheduledAt = next
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            ctx, 10, Intent(ctx, SleepReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
        }
    }
}
