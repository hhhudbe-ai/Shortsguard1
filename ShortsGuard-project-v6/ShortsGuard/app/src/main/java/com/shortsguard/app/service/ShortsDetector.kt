package com.shortsguard.app.service

import android.view.accessibility.AccessibilityNodeInfo
import com.shortsguard.app.data.ShortApp

object ShortsDetector {

    private const val MAX_NODES = 700
    private const val MAX_DEPTH = 45

    /** Returns a short human-readable reason if the current screen is short-video, otherwise null. */
    fun detect(root: AccessibilityNodeInfo, app: ShortApp): String? {
        if (app.wholeApp) return "whole app"
        val budget = intArrayOf(MAX_NODES)
        return scan(root, app, budget, 0)
    }

    private fun scan(node: AccessibilityNodeInfo, app: ShortApp, budget: IntArray, depth: Int): String? {
        if (budget[0] <= 0 || depth > MAX_DEPTH) return null
        budget[0] = budget[0] - 1

        val fullId = node.viewIdResourceName
        val shortId = fullId?.substringAfter(":id/", fullId)

        if (shortId != null) {
            for (hint in app.idHints) {
                if (shortId.contains(hint, ignoreCase = true)) return "view id: $shortId"
            }
        }

        val tab = app.tabDesc
        if (tab != null && node.isSelected) {
            val idOk = app.tabId == null || (shortId != null && shortId.endsWith(app.tabId, ignoreCase = true))
            if (idOk) {
                val desc = node.contentDescription?.toString()
                if (desc != null && desc.startsWith(tab, ignoreCase = true)) return "selected tab: $desc"
            }
        }

        val count = node.childCount
        for (i in 0 until count) {
            val child = node.getChild(i) ?: continue
            val hit = scan(child, app, budget, depth + 1)
            child.safeRecycle()
            if (hit != null) return hit
        }
        return null
    }
}

@Suppress("DEPRECATION")
fun AccessibilityNodeInfo.safeRecycle() {
    try {
        recycle()
    } catch (_: Throwable) {
        // recycle() is a no-op on new Android versions; ignore anything odd.
    }
}
