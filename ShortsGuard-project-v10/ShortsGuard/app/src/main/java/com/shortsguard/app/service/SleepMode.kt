package com.shortsguard.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.AlarmClock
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
    private val WARN_BEFORE = listOf(30, 20, 10, 5, 1)
    private const val INVERSION = "accessibility_display_inversion_enabled"

    private val TELEGRAM = setOf(
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.thunderdog.challegram", // Telegram X
    )

    /** Banking, payment and sign-in apps. Add your own package name here if one is missing. */
    private val BANKING = setOf(
        "com.ing.mobile",
        "com.ing.banking",
        "nl.rabomobiel",
        "com.abnamro.nl.mobile.payments",
        "com.bunq.android",
        "com.revolut.revolut",
        "de.number26.android",
        "com.paypal.android.p2pmobile",
        "com.transferwise.android",
        "nl.rijksoverheid.digid",
        "com.azure.authenticator",
        "com.google.android.apps.authenticator2",
    )

    /** An app whose name or package contains one of these also counts as banking. */
    private val BANK_WORDS = listOf("bank", "abnamro", "rabo", "bunq")

    fun isBankingOrTelegram(ctx: Context, pkg: String): Boolean {
        if (pkg in TELEGRAM || pkg in BANKING) return true
        val label = try {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            ""
        }
        return BANK_WORDS.any { pkg.contains(it, ignoreCase = true) || label.contains(it, ignoreCase = true) }
    }

    /** At night every app is blocked unless this says otherwise. */
    fun isNightAllowed(ctx: Context, pkg: String): Boolean {
        if (pkg == ctx.packageName || pkg in PHONE_AND_CLOCK) return true
        if (pkg in BLOCKED_APPS) return false
        if (isBankingOrTelegram(ctx, pkg)) return true
        val pm = ctx.packageManager
        // The home screen and any alarm app.
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val alarm = Intent(AlarmClock.ACTION_SET_ALARM)
        if (listOf(home, alarm).any { i -> pm.queryIntentActivities(i, 0).any { it.activityInfo.packageName == pkg } }) {
            return true
        }
        return try {
            val flags = pm.getApplicationInfo(pkg, 0).flags
            flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        } catch (_: PackageManager.NameNotFoundException) {
            true // Hidden system parts.
        }
    }

    /** Blocked at night even when they came preinstalled. */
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
        "com.whatsapp",
        "com.netflix.mediaclient",
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "com.google.android.videos", // Google TV
        "com.disney.disneyplus",
        "com.android.vending", // Play Store
        "com.sec.android.app.samsungapps", // Galaxy Store
        "com.samsung.android.app.spage", // Samsung Free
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

    /** The next 23:00. */
    fun sleepStart(now: Long = System.currentTimeMillis()): Long = nextAt(START, now)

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
