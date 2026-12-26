package com.shortsguard.app.data

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class Phase { FREE, WARNED, BLOCKED }

enum class TickResult { NONE, WARN, BLOCK, ENFORCE }

data class DayStat(val label: String, val seconds: Int, val isToday: Boolean)

/** Immutable picture of everything the UI needs, taken at one moment. */
data class Snapshot(
    val now: Long,
    val used: Int,
    val warned: Boolean,
    val blockedUntil: Long,
    val blockedFrom: Long,
    val totalToday: Int,
    val blocksToday: Int,
    val freeSec: Int,
    val graceSec: Int,
    val blockMs: Long,
    val week: List<DayStat>,
    val lastDetect: String,
) {
    val blocked: Boolean get() = blockedUntil > now
    val blockRemainingMs: Long get() = (blockedUntil - now).coerceAtLeast(0L)
    val blockTotalMs: Long get() = (blockedUntil - blockedFrom).coerceAtLeast(1L)

    val phase: Phase
        get() = when {
            blocked -> Phase.BLOCKED
            warned || used >= freeSec -> Phase.WARNED
            else -> Phase.FREE
        }

    val weekAvgSec: Int
        get() = if (week.isEmpty()) 0 else week.sumOf { it.seconds } / week.size
}

/**
 * All persistent state + the rules of the game.
 *
 * Rules (fixed):
 *  1. Every day from 00:00 you get [freeSec] (5 min) of short-video time.
 *  2. When it is used up you get a buzzing "Are you sure?" notification.
 *  3. After [graceSec] (5 more minutes) of scrolling, short videos are blocked for [blockMs] (2.5 h).
 *  4. When the block ends a fresh round starts. At 00:00 everything resets.
 */
class GuardStore private constructor(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("guard", Context.MODE_PRIVATE)

    companion object {
        @Volatile
        private var instance: GuardStore? = null

        fun get(context: Context): GuardStore =
            instance ?: synchronized(this) {
                instance ?: GuardStore(context).also { instance = it }
            }
    }

    // ---------- settings ----------

    /** Fixed: 5 minutes of free scrolling each round. */
    val freeMin: Int get() = 5

    /** Fixed: 5 extra minutes after the warning. */
    val graceMin: Int get() = 5

    /** Fixed: blocked for 2 h 30 min. */
    val blockMin: Int get() = 150

    /** Strict mode: once blocked, stay blocked until midnight. */
    var strict: Boolean
        get() = sp.getBoolean("strict", false)
        set(v) = sp.edit().putBoolean("strict", v).apply()

    var vibrate: Boolean
        get() = sp.getBoolean("vibrate", true)
        set(v) = sp.edit().putBoolean("vibrate", v).apply()

    /** Demo timers make testing quick: 20 s free, 30 s grace, 2 min block. */
    var demo: Boolean
        get() = sp.getBoolean("demo", false)
        set(v) = sp.edit().putBoolean("demo", v).apply()

    val freeSec: Int get() = if (demo) 20 else freeMin * 60
    val graceSec: Int get() = if (demo) 30 else graceMin * 60
    val blockMs: Long get() = if (demo) 2 * 60_000L else blockMin * 60_000L

    /** Protection can no longer be switched off per app: every supported app is always guarded. */
    @Suppress("UNUSED_PARAMETER")
    fun isAppEnabled(appId: String): Boolean = true

    var lastDetect: String
        get() = sp.getString("last_detect", "") ?: ""
        set(v) = sp.edit().putString("last_detect", v).apply()

    // ---------- day / round bookkeeping ----------

    private fun dayKey(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

    private fun nextMidnight(now: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        cal.add(Calendar.DAY_OF_YEAR, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    /** New day => wipe everything. Block expired => start a fresh round. */
    fun rollIfNeeded(now: Long = System.currentTimeMillis()) {
        val today = dayKey(now)
        val e = sp.edit()
        var changed = false
        if (sp.getString("day", "") != today) {
            e.putString("day", today)
                .putInt("used", 0)
                .putBoolean("warned", false)
                .putLong("blocked_until", 0L)
                .putLong("blocked_from", 0L)
                .putInt("total_today", 0)
                .putInt("blocks_today", 0)
            changed = true
        } else {
            val until = sp.getLong("blocked_until", 0L)
            if (until != 0L && now >= until) {
                e.putLong("blocked_until", 0L)
                    .putInt("used", 0)
                    .putBoolean("warned", false)
                changed = true
            }
        }
        if (changed) e.apply()
    }

    fun isBlockedNow(now: Long = System.currentTimeMillis()): Boolean {
        rollIfNeeded(now)
        return sp.getLong("blocked_until", 0L) > now
    }

    // ---------- the heartbeat: called once per second of short-video time ----------

    fun tickSecond(now: Long = System.currentTimeMillis()): TickResult {
        rollIfNeeded(now)
        if (sp.getLong("blocked_until", 0L) > now) return TickResult.ENFORCE

        val used = sp.getInt("used", 0) + 1
        val total = sp.getInt("total_today", 0) + 1
        val warned = sp.getBoolean("warned", false)
        val e = sp.edit().putInt("used", used).putInt("total_today", total)
        var result = TickResult.NONE

        if (used >= freeSec + graceSec) {
            val until = if (strict) nextMidnight(now) else now + blockMs
            e.putLong("blocked_until", until)
                .putLong("blocked_from", now)
                .putBoolean("warned", true)
                .putInt("blocks_today", sp.getInt("blocks_today", 0) + 1)
            result = TickResult.BLOCK
        } else if (!warned && used >= freeSec) {
            e.putBoolean("warned", true)
            result = TickResult.WARN
        }

        val hist = readHistory()
        hist[dayKey(now)] = total
        writeHistory(e, hist)
        e.apply()
        return result
    }

    // ---------- history ----------

    private fun readHistory(): MutableMap<String, Int> {
        val map = LinkedHashMap<String, Int>()
        val raw = sp.getString("history", "") ?: ""
        for (part in raw.split(';')) {
            val kv = part.split('=')
            if (kv.size == 2) {
                val v = kv[1].toIntOrNull()
                if (v != null) map[kv[0]] = v
            }
        }
        return map
    }

    private fun writeHistory(e: SharedPreferences.Editor, map: Map<String, Int>) {
        val keep = map.entries.sortedByDescending { it.key }.take(30)
        e.putString("history", keep.joinToString(";") { "${it.key}=${it.value}" })
    }

    // ---------- snapshot for the UI ----------

    fun snapshot(now: Long = System.currentTimeMillis()): Snapshot {
        rollIfNeeded(now)
        val hist = readHistory()
        val total = sp.getInt("total_today", 0)
        val labelFmt = SimpleDateFormat("EEE", Locale.getDefault())
        val week = (6 downTo 0).map { back ->
            val cal = Calendar.getInstance()
            cal.timeInMillis = now
            cal.add(Calendar.DAY_OF_YEAR, -back)
            val key = dayKey(cal.timeInMillis)
            DayStat(
                label = labelFmt.format(cal.time),
                seconds = if (back == 0) total else (hist[key] ?: 0),
                isToday = back == 0,
            )
        }
        return Snapshot(
            now = now,
            used = sp.getInt("used", 0),
            warned = sp.getBoolean("warned", false),
            blockedUntil = sp.getLong("blocked_until", 0L),
            blockedFrom = sp.getLong("blocked_from", 0L),
            totalToday = total,
            blocksToday = sp.getInt("blocks_today", 0),
            freeSec = freeSec,
            graceSec = graceSec,
            blockMs = blockMs,
            week = week,
            lastDetect = lastDetect,
        )
    }

    // ---------- active-use check-in ----------

    /** Seconds of active phone use between check-in popups: always 30 minutes (demo mode does not change it). */
    val checkinSec: Int get() = 30 * 60

    /** A screen-off gap this long counts as a real break and restarts the count. */
    private val breakMs = 5 * 60_000L

    fun noteScreenOff(now: Long = System.currentTimeMillis()) {
        sp.edit().putLong("off_at", now).apply()
    }

    fun noteScreenOn(now: Long = System.currentTimeMillis()) {
        val off = sp.getLong("off_at", 0L)
        val e = sp.edit().remove("off_at")
        if (off != 0L && now - off >= breakMs) e.putInt("active_sec", 0).putInt("pop_social_sec", 0)
        e.apply()
    }

    /** Adds seconds of active use. Returns true when a check-in is due (and restarts the count). */
    fun addActive(sec: Int): Boolean {
        val total = sp.getInt("active_sec", 0) + sec
        if (total >= checkinSec) {
            sp.edit().putInt("active_sec", 0).apply()
            return true
        }
        sp.edit().putInt("active_sec", total).apply()
        return false
    }

    /** Not a good moment (call, locked screen): ask again after [sec] seconds. */
    fun postponeCheckin(sec: Int) {
        sp.edit().putInt("active_sec", (checkinSec - sec).coerceAtLeast(0)).apply()
    }

    // ---------- long YouTube videos: 40 min in a row => YouTube blocked for 4 h ----------

    fun youtubeBlockRemainingMs(now: Long = System.currentTimeMillis()): Long =
        (sp.getLong("yt_until", 0L) - now).coerceAtLeast(0L)

    /** Adds one second of long-video watching. Returns true when the 4 h block starts. */
    fun tickLongVideo(now: Long = System.currentTimeMillis()): Boolean {
        val sameSession = now - sp.getLong("yt_last", 0L) < breakMs
        val sec = (if (sameSession) sp.getInt("yt_sec", 0) else 0) + 1
        if (sec > 40 * 60) {
            sp.edit().putLong("yt_until", now + 4 * 3_600_000L).putInt("yt_sec", 0).apply()
            return true
        }
        sp.edit().putInt("yt_sec", sec).putLong("yt_last", now).apply()
        return false
    }

    // ---------- check-in answers ----------

    /** A new day starts at 06:30, and everything from the day before is forgotten. */
    fun popupState(now: Long = System.currentTimeMillis()): PopupRules.State {
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now - 390 * 60_000L))
        if (sp.getString("pop_day", "") != day) {
            sp.edit().putString("pop_day", day)
                .remove("pop_yt").remove("pop_igx").remove("pop_rationed").remove("pop_ration_sec")
                .remove("pop_social_sec").remove("pop_evening").remove("pop_evening_left")
                .apply()
        }
        return PopupRules.State(
            sp.getLong("pop_yt", 0L), sp.getLong("pop_igx", 0L),
            sp.getBoolean("pop_rationed", false), sp.getInt("pop_ration_sec", 0),
            sp.getInt("pop_social_sec", 0),
            sp.getBoolean("pop_evening", false), sp.getInt("pop_evening_left", 0),
        )
    }

    fun savePopupState(s: PopupRules.State) {
        sp.edit()
            .putLong("pop_yt", s.youtubeUntil).putLong("pop_igx", s.instaXUntil)
            .putBoolean("pop_rationed", s.rationed).putInt("pop_ration_sec", s.rationSec)
            .putInt("pop_social_sec", s.socialSec)
            .putBoolean("pop_evening", s.eveningStarted).putInt("pop_evening_left", s.eveningLeft)
            .apply()
    }

    fun answerCheckin(choice: PopupRules.Choice) {
        val s = popupState()
        val c = Calendar.getInstance()
        PopupRules.answer(s, choice, c.timeInMillis, c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE))
        savePopupState(s)
        checkinPending = false
    }

    // ---------- sleep time ----------

    fun sleepLockUntil(): Long = sp.getLong("sleep_lock_until", 0L)

    fun clearSleepState() {
        if (sp.contains("sleep_lock_until") || sp.contains("sleep_use_sec")) {
            sp.edit().remove("sleep_lock_until").remove("sleep_use_sec").remove("sleep_use_last").apply()
        }
    }

    /** One second of phone use at night. After 1 minute of use the phone is locked for 15 minutes. */
    fun tickSleepUse(sleepEnd: Long, now: Long = System.currentTimeMillis()) {
        val sameSession = now - sp.getLong("sleep_use_last", 0L) < breakMs
        val sec = (if (sameSession) sp.getInt("sleep_use_sec", 0) else 0) + 1
        val e = sp.edit().putLong("sleep_use_last", now)
        if (sec >= 60) {
            e.putLong("sleep_lock_until", minOf(now + 15 * 60_000L, sleepEnd)).putInt("sleep_use_sec", 0)
        } else {
            e.putInt("sleep_use_sec", sec)
        }
        e.apply()
    }

    var invertedByUs: Boolean
        get() = sp.getBoolean("inverted_by_us", false)
        set(v) = sp.edit().putBoolean("inverted_by_us", v).apply()

    var lastSleepWarning: String
        get() = sp.getString("sleep_warning", "") ?: ""
        set(v) = sp.edit().putString("sleep_warning", v).apply()

    /** True from the moment a check-in is due until something has been written. */
    var checkinPending: Boolean
        get() = sp.getBoolean("checkin_pending", false)
        set(v) = sp.edit().putBoolean("checkin_pending", v).apply()

    // ---------- uninstall / switch-off gate ----------

    fun gateAnswer(i: Int): String = sp.getString("gate_a_$i", "") ?: ""

    fun setGateAnswer(i: Int, value: String) {
        sp.edit().putString("gate_a_$i", value).apply()
    }

    fun clearGateAnswers() {
        val e = sp.edit()
        for (i in GateQuestions.items.indices) e.remove("gate_a_$i")
        e.apply()
    }

    fun gateOpen(now: Long = System.currentTimeMillis()): Boolean =
        sp.getLong("gate_until", 0L) > now

    fun gateRemainingMs(now: Long = System.currentTimeMillis()): Long =
        (sp.getLong("gate_until", 0L) - now).coerceAtLeast(0L)

    fun openGate(minutes: Int = 10, now: Long = System.currentTimeMillis()) {
        sp.edit().putLong("gate_until", now + minutes * 60_000L).apply()
    }

    fun lockGate() {
        sp.edit().remove("gate_until").apply()
    }
}
