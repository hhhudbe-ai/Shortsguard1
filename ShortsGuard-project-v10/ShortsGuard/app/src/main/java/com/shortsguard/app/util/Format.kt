package com.shortsguard.app.util

import java.util.Locale

/** 75 -> "01:15", 3725 -> "1:02:05" */
fun clock(totalSec: Long): String {
    val s = totalSec.coerceAtLeast(0L)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
    } else {
        String.format(Locale.US, "%02d:%02d", m, sec)
    }
}

/** 600 -> "10 min", 9000 -> "2 h 30 min", 20 -> "20 sec" */
fun humanSpan(totalSec: Long): String {
    val s = totalSec.coerceAtLeast(0L)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    val parts = ArrayList<String>()
    if (h > 0) parts.add("$h h")
    if (m > 0) parts.add("$m min")
    if (h == 0L && m == 0L) parts.add("$sec sec")
    return parts.joinToString(" ")
}

fun humanSpan(totalSec: Int): String = humanSpan(totalSec.toLong())

/** Compact label for chart bars: 45 -> "45s", 600 -> "10m" */
fun shortMinutes(sec: Int): String = if (sec < 60) "${sec}s" else "${sec / 60}m"
