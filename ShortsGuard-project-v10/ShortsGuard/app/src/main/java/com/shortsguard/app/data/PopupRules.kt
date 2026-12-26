package com.shortsguard.app.data

/** What each check-in button does. Plain Kotlin, so it can be tested without a phone. */
object PopupRules {
    enum class Choice { MATTERS, RESTING, WASTING }
    enum class Target { YOUTUBE, INSTAGRAM, X }

    private const val HOUR = 3_600_000L
    const val RATION_SEC = 30 * 60
    /** 30 minutes of YouTube / Instagram / X (1 minute of slack for timer drift). Adds up across check-ins until a 5-minute break. */
    const val SOCIAL_LIMIT_SEC = 29 * 60
    private const val EVENING_START = 19 * 60

    data class State(
        var youtubeUntil: Long = 0L,
        var instaXUntil: Long = 0L,
        var rationed: Boolean = false,
        var rationSec: Int = 0,
        var socialSec: Int = 0,
        var eveningStarted: Boolean = false,
        var eveningLeft: Int = 0,
    )

    fun blockedMs(s: State, t: Target, now: Long): Long =
        ((if (t == Target.YOUTUBE) s.youtubeUntil else s.instaXUntil) - now).coerceAtLeast(0L)

    /** The 30 minutes are used up: nothing opens until the check-in is answered again. */
    fun due(s: State): Boolean = s.rationed && s.rationSec >= RATION_SEC

    fun answer(s: State, choice: Choice, now: Long, minuteOfDay: Int) {
        val wasDue = due(s)
        var blocked = false
        fun block(youtube: Long, instaX: Long) {
            if (youtube > 0) s.youtubeUntil = maxOf(s.youtubeUntil, now + youtube)
            if (instaX > 0) s.instaXUntil = maxOf(s.instaXUntil, now + instaX)
            blocked = true
        }
        when (choice) {
            Choice.MATTERS ->
                if (wasDue || s.socialSec >= SOCIAL_LIMIT_SEC) block(6 * HOUR, 6 * HOUR)
            Choice.WASTING -> block(2 * HOUR, 2 * HOUR)
            Choice.RESTING ->
                if (minuteOfDay >= EVENING_START) {
                    if (!s.eveningStarted) {
                        s.eveningStarted = true
                        s.eveningLeft = 60 * 60
                    }
                } else {
                    block(HOUR * 7 / 2, 0L)
                }
        }
        if (blocked) s.rationed = true
        if (blocked || wasDue) s.rationSec = 0
        if (blocked) s.socialSec = 0
    }

    /**
     * One second on [target]. [longVideo] is true while a long YouTube video (or youtube.com) is on.
     * [elevenPm] is when sleep time starts tonight.
     */
    fun tick(s: State, target: Target, longVideo: Boolean, elevenPm: Long) {
        s.socialSec += 1
        if (target == Target.YOUTUBE && !longVideo) return
        if (s.rationed && s.rationSec < RATION_SEC) s.rationSec += 1
        if (target == Target.YOUTUBE && s.eveningLeft > 0) {
            s.eveningLeft -= 1
            if (s.eveningLeft == 0) s.youtubeUntil = maxOf(s.youtubeUntil, elevenPm)
        }
    }
}

/** "https://m.youtube.com/watch" -> YOUTUBE. A search that only mentions a site does not count. */
fun siteOf(address: String?): PopupRules.Target? {
    val host = address?.trim()?.lowercase()
        ?.substringAfter("://")?.substringBefore('/')?.substringBefore('?') ?: return null
    if (' ' in host) return null
    fun on(domain: String) = host == domain || host.endsWith(".$domain")
    return when {
        on("youtube.com") || on("youtu.be") -> PopupRules.Target.YOUTUBE
        on("instagram.com") -> PopupRules.Target.INSTAGRAM
        on("x.com") || on("twitter.com") -> PopupRules.Target.X
        else -> null
    }
}
