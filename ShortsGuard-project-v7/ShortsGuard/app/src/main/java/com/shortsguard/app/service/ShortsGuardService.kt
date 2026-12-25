package com.shortsguard.app.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.telecom.TelecomManager
import android.view.KeyEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.shortsguard.app.data.GuardStore
import com.shortsguard.app.data.ShortApp
import com.shortsguard.app.data.SupportedApps
import com.shortsguard.app.data.TickResult
import com.shortsguard.app.notify.Notifier
import com.shortsguard.app.ui.BlockActivity
import com.shortsguard.app.ui.CheckInActivity
import com.shortsguard.app.ui.GateActivity
import com.shortsguard.app.util.humanSpan

/**
 * The heart of the app.
 *
 *  - Watches window changes of the apps listed in [SupportedApps].
 *  - While a short-video screen is visible it counts seconds (one tick per second).
 *  - At the free-time limit: buzzing "Are you sure?" notification.
 *  - After the grace period: sends the user home and shows the full-screen block window.
 *  - While blocked: every time a short-video screen shows up, it is pressed "Back" (or "Home").
 */
class ShortsGuardService : AccessibilityService() {

    companion object {
        private const val YOUTUBE = "com.google.android.youtube"

        @Volatile
        var instance: ShortsGuardService? = null
    }

    private lateinit var store: GuardStore
    private lateinit var power: PowerManager
    private val handler = Handler(Looper.getMainLooper())

    private var inShorts = false
    private var lastEvalAt = 0L
    private var trailingPending = false
    private var lastEnforceAt = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!this@ShortsGuardService::store.isInitialized) return
            if (intent?.action == Intent.ACTION_SCREEN_ON) {
                store.noteScreenOn()
                startUsage()
                startGuard()
            } else {
                setInShorts(false)
                stopUsage()
                stopGuard()
                store.noteScreenOff()
            }
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (!inShorts) return
            onSecond()
            if (inShorts) handler.postDelayed(this, 1000L)
        }
    }

    private val trailing = Runnable {
        trailingPending = false
        evaluate()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        store = GuardStore.get(this)
        power = getSystemService(Context.POWER_SERVICE) as PowerManager
        Notifier.ensureChannels(this)
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        stopOverlay = StopOverlay(this)
        SleepMode.sync(this)
        if (power.isInteractive) {
            startUsage()
            startGuard()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !::store.isInitialized) return
        val type = event.eventType
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) return

        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) {
            setInShorts(false)
            return
        }
        if (guardCheck(pkg)) return
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && blockIfNeeded(pkg)) return

        val app = SupportedApps.forPackage(pkg)
        if (app == null) {
            // Moving to some other app/launcher means we left short videos.
            if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !isNeutral(pkg)) setInShorts(false)
            return
        }
        if (!store.isAppEnabled(app.id)) return

        val now = SystemClock.uptimeMillis()
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || now - lastEvalAt >= 250L) {
            handler.removeCallbacks(trailing)
            trailingPending = false
            evaluate()
        } else if (!trailingPending) {
            // Too soon after the last check: look again shortly so the final state is never missed.
            trailingPending = true
            handler.postDelayed(trailing, 250L - (now - lastEvalAt))
        }
    }

    override fun onInterrupt() {
        setInShorts(false)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun cleanup() {
        handler.removeCallbacksAndMessages(null)
        if (::stopOverlay.isInitialized) stopOverlay.hide()
        inShorts = false
        if (instance === this) instance = null
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Throwable) {
        }
    }

    // ---------- active-use check-in ----------

    private val usageTicker = object : Runnable {
        override fun run() {
            if (!power.isInteractive) return
            if (store.addActive(10)) showCheckIn()
            handler.postDelayed(this, 10_000L)
        }
    }

    private fun startUsage() {
        handler.removeCallbacks(usageTicker)
        handler.postDelayed(usageTicker, 10_000L)
    }

    private fun stopUsage() {
        handler.removeCallbacks(usageTicker)
    }

    private fun showCheckIn() {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val busy = km.isKeyguardLocked ||
            am.mode == AudioManager.MODE_IN_CALL ||
            am.mode == AudioManager.MODE_IN_COMMUNICATION ||
            stopOverlay.showing
        if (busy) {
            // On a call or on the lock screen: try again in two minutes.
            store.postponeCheckin(120)
            return
        }
        if (store.vibrate) Notifier.buzz(this)
        store.checkinPending = true
        CheckInActivity.launch(this)
    }

    // ---------- every second: sleep time, app blocks, long videos ----------

    private lateinit var stopOverlay: StopOverlay
    private var emergencyUntil = 0L
    private var lastBlockAt = 0L
    private var checkinAwaySec = 0

    private val guardTicker = object : Runnable {
        override fun run() {
            if (!power.isInteractive) return
            guardSecond()
            handler.postDelayed(this, 1000L)
        }
    }

    private fun startGuard() {
        handler.removeCallbacks(guardTicker)
        handler.post(guardTicker)
    }

    private fun stopGuard() {
        handler.removeCallbacks(guardTicker)
        stopOverlay.hide()
    }

    private fun guardSecond() {
        SleepMode.sync(this)
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        // Lock screen, calls and a ringing alarm are never covered or counted.
        val free = km.isKeyguardLocked ||
            am.mode != AudioManager.MODE_NORMAL ||
            am.activePlaybackConfigurations.any { it.audioAttributes.usage == AudioAttributes.USAGE_ALARM }
        val front = frontPackage()

        if (SleepMode.isSleeping()) {
            val now = System.currentTimeMillis()
            val left = store.sleepLockUntil() - now
            if (left > 0) {
                val dialingOrClock = !stopOverlay.showing &&
                    (SystemClock.uptimeMillis() < emergencyUntil || isPhoneOrClock(front))
                if (free || dialingOrClock) {
                    stopOverlay.hide()
                } else {
                    setInShorts(false)
                    pauseMedia()
                    stopOverlay.show(left) { openDialer() }
                }
                return
            }
            stopOverlay.hide()
            if (!free && !isPhoneOrClock(front)) store.tickSleepUse(SleepMode.sleepEnd())
        } else {
            stopOverlay.hide()
        }

        if (front != null && blockIfNeeded(front)) return
        for (pkg in pipPackages()) if (blockIfNeeded(pkg)) return

        if (!km.isKeyguardLocked && am.isMusicActive && isWatchingLongVideo(front) && store.tickLongVideo()) {
            Notifier.youtubeBlocked(this)
            front?.let { blockIfNeeded(it) }
        }

        reopenCheckIn(free, front)
    }

    /** Sends the person home if this app is blocked right now. */
    private fun blockIfNeeded(pkg: String): Boolean {
        val sleeping = SleepMode.isSleeping() && pkg in SleepMode.BLOCKED_APPS
        val ytLeft = if (pkg == YOUTUBE) store.youtubeBlockRemainingMs() else 0L
        if (!sleeping && ytLeft == 0L) return false

        val now = SystemClock.uptimeMillis()
        if (now - lastBlockAt < 900L) return true
        lastBlockAt = now
        setInShorts(false)
        // Pause first, so the video does not carry on in a small picture-in-picture window.
        pauseMedia()
        performGlobalAction(GLOBAL_ACTION_HOME)
        val msg = if (sleeping) {
            "Sleep time - blocked until 06:30"
        } else {
            "YouTube is blocked - ${humanSpan(ytLeft / 1000)} left"
        }
        Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
        return true
    }

    private fun pauseMedia() {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (!am.isMusicActive) return
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
    }

    /** The app on top, ignoring keyboards, system bars, small windows and our own overlay. */
    private fun frontPackage(): String? {
        for (w in windows) {
            if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION || w.isInPictureInPictureMode) continue
            val root = w.root ?: continue
            val pkg = root.packageName?.toString()
            root.safeRecycle()
            if (pkg != null) return pkg
        }
        return null
    }

    private fun pipPackages(): List<String> = windows.filter { it.isInPictureInPictureMode }.mapNotNull { w ->
        val root = w.root
        val pkg = root?.packageName?.toString()
        root?.safeRecycle()
        pkg
    }

    /** YouTube in front (or in a small window) and not on Shorts. The caller checks that it is playing. */
    private fun isWatchingLongVideo(front: String?): Boolean {
        if (YOUTUBE in pipPackages()) return true
        if (front != YOUTUBE) return false
        val app = SupportedApps.forPackage(YOUTUBE) ?: return false
        val root = rootInActiveWindow ?: return false
        try {
            return root.packageName?.toString() == YOUTUBE && ShortsDetector.detect(root, app) == null
        } finally {
            root.safeRecycle()
        }
    }

    private fun isPhoneOrClock(pkg: String?): Boolean {
        if (pkg == null) return false
        val telecom = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        return pkg == telecom.defaultDialerPackage || pkg in SleepMode.PHONE_AND_CLOCK
    }

    private fun openDialer() {
        emergencyUntil = SystemClock.uptimeMillis() + 3_000L
        stopOverlay.hide()
        try {
            startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Throwable) {
        }
    }

    /** Leaving the check-in without writing anything brings it back after 5 seconds. */
    private fun reopenCheckIn(free: Boolean, front: String?) {
        if (!store.checkinPending || CheckInActivity.visible || free || isPhoneOrClock(front)) {
            checkinAwaySec = 0
            return
        }
        checkinAwaySec += 1
        if (checkinAwaySec >= 5) {
            checkinAwaySec = 0
            CheckInActivity.launch(this)
        }
    }

    // ---------- uninstall / switch-off gate ----------

    private var lastGateCheck = 0L
    private var lastGateRedirect = 0L
    private var gatePkg = ""
    private var gateTrailingPending = false

    private val gateTrailing = Runnable {
        gateTrailingPending = false
        if (gatePkg.isNotEmpty()) guardCheck(gatePkg)
    }

    /**
     * If the visible screen could uninstall or switch off ShortsGuard and the person has not
     * answered the questions yet, send them home and open the questionnaire. Returns true if it did.
     */
    private fun guardCheck(pkg: String): Boolean {
        if (!GateGuard.isCandidate(pkg)) return false
        if (store.gateOpen()) return false

        val now = SystemClock.uptimeMillis()
        gatePkg = pkg
        if (now - lastGateCheck < 250L) {
            if (!gateTrailingPending) {
                gateTrailingPending = true
                handler.postDelayed(gateTrailing, 300L)
            }
            return false
        }
        lastGateCheck = now

        val root = rootInActiveWindow ?: return false
        try {
            val rootPkg = root.packageName?.toString() ?: return false
            if (!GateGuard.isCandidate(rootPkg)) return false
            if (!GateGuard.touchesUs(root, rootPkg)) return false
        } finally {
            root.safeRecycle()
        }

        if (now - lastGateRedirect < 1500L) return true
        lastGateRedirect = now
        setInShorts(false)
        performGlobalAction(GLOBAL_ACTION_HOME)
        handler.postDelayed({ GateActivity.launch(this) }, 250L)
        return true
    }

    // ---------- detection ----------

    private fun isNeutral(pkg: String): Boolean =
        pkg == "com.android.systemui" || pkg.contains("inputmethod") || pkg.contains("keyboard")

    private fun evaluate() {
        lastEvalAt = SystemClock.uptimeMillis()
        val root = rootInActiveWindow ?: return
        try {
            val pkg = root.packageName?.toString() ?: return
            if (pkg == packageName) {
                setInShorts(false)
                return
            }
            val app = SupportedApps.forPackage(pkg)
            if (app == null || !store.isAppEnabled(app.id)) {
                if (!isNeutral(pkg)) setInShorts(false)
                return
            }
            val reason = ShortsDetector.detect(root, app)
            if (reason == null) {
                setInShorts(false)
                return
            }
            noteDetection("${app.label} - $reason")
            if (store.isBlockedNow()) {
                setInShorts(false)
                enforce(app)
            } else {
                setInShorts(true)
            }
        } finally {
            root.safeRecycle()
        }
    }

    private var lastNote = ""
    private fun noteDetection(text: String) {
        if (text != lastNote) {
            lastNote = text
            store.lastDetect = text
        }
    }

    // ---------- counting ----------

    private fun setInShorts(value: Boolean) {
        if (value == inShorts) return
        inShorts = value
        handler.removeCallbacks(ticker)
        if (value) handler.postDelayed(ticker, 1000L)
    }

    private fun onSecond() {
        if (!power.isInteractive) {
            setInShorts(false)
            return
        }
        when (store.tickSecond()) {
            TickResult.WARN -> Notifier.warn(this, store)
            TickResult.BLOCK -> {
                setInShorts(false)
                Notifier.cancelWarning(this)
                Notifier.blocked(this, store)
                performGlobalAction(GLOBAL_ACTION_HOME)
                handler.postDelayed({ BlockActivity.launch(this) }, 250L)
            }
            TickResult.ENFORCE -> {
                setInShorts(false)
                evaluate()
            }
            TickResult.NONE -> Unit
        }
    }

    // ---------- enforcement ----------

    private fun enforce(app: ShortApp) {
        val now = SystemClock.uptimeMillis()
        if (now - lastEnforceAt < 900L) return
        lastEnforceAt = now

        val left = humanSpan(store.snapshot().blockRemainingMs / 1000)
        Toast.makeText(applicationContext, "Shorts are blocked - $left left", Toast.LENGTH_SHORT).show()

        if (app.wholeApp) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK)
            handler.postDelayed({ recheckAfterBack(app) }, 650L)
        }
    }

    /** If "Back" did not get us out of the short-video screen, go to the home screen instead. */
    private fun recheckAfterBack(app: ShortApp) {
        val root = rootInActiveWindow ?: return
        try {
            val pkg = root.packageName?.toString() ?: return
            if (pkg in app.pkgs && ShortsDetector.detect(root, app) != null) {
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        } finally {
            root.safeRecycle()
        }
    }

    /** Used by the "I'm done" notification button. */
    fun leaveToHome() {
        setInShorts(false)
        performGlobalAction(GLOBAL_ACTION_HOME)
    }
}
