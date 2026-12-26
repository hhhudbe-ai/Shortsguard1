package com.shortsguard.app.service

import android.view.accessibility.AccessibilityNodeInfo

/**
 * Recognises the system screens that could remove or switch off ShortsGuard:
 *  - the uninstall confirmation dialog (package installer)
 *  - the app-info page and the accessibility-service page in Settings
 *
 * Detection is by the app name plus action words (English / Russian / Uzbek) or a switch control.
 * Phone makers word these screens differently, so this is a best effort, not a guarantee.
 */
object GateGuard {
    private const val NAME = "shortsguard"

    private val KEYWORDS = listOf(
        "uninstall", "force stop", "disable", "deactivate", "clear data", "clear storage",
        "use shortsguard", "use service",
        "\u0443\u0434\u0430\u043b\u0438\u0442\u044c", // удалить
        "\u043e\u0441\u0442\u0430\u043d\u043e\u0432\u0438\u0442\u044c", // остановить
        "\u043e\u0442\u043a\u043b\u044e\u0447\u0438\u0442\u044c", // отключить
        "\u043e\u0447\u0438\u0441\u0442\u0438\u0442\u044c", // очистить
        "\u0438\u0441\u043f\u043e\u043b\u044c\u0437\u043e\u0432\u0430\u0442\u044c shortsguard", // использовать shortsguard
        "o'chirish", "to'xtatish", "o'chirib", "ochirish",
    )

    fun isInstaller(pkg: String): Boolean = pkg.contains("packageinstaller", ignoreCase = true)

    fun isSettings(pkg: String): Boolean =
        pkg.contains("settings", ignoreCase = true) || pkg.contains("securitycenter", ignoreCase = true)

    /** Only the system uninstall dialog is watched. Settings screens are never touched. */
    fun isCandidate(pkg: String): Boolean = isInstaller(pkg)

    private val UNINSTALL = listOf(
        "uninstall", "delete",
        "\u0443\u0434\u0430\u043b\u0438\u0442\u044c", // удалить
        "o'chirib", "o'chirish", "ochirish",
    )

    private class State {
        var budget = 600
        var hasName = false
        var hasKeyword = false
        var hasSwitch = false
        var hasUninstall = false
    }

    fun touchesUs(root: AccessibilityNodeInfo, pkg: String): Boolean {
        val st = State()
        walk(root, st, 0)
        // Needs both the app name and "uninstall" wording, so installing an update
        // over the app (which shows the name but not "uninstall") is never blocked.
        return st.hasName && st.hasUninstall
    }

    private fun norm(cs: CharSequence?): String =
        (cs?.toString() ?: "").lowercase()
            .replace('\u2019', '\'')
            .replace('\u2018', '\'')
            .replace('\u02bb', '\'')
            .replace('\u02bc', '\'')

    private fun walk(node: AccessibilityNodeInfo, st: State, depth: Int) {
        if (st.budget <= 0 || depth > 40) return
        st.budget -= 1

        for (s in arrayOf(norm(node.text), norm(node.contentDescription))) {
            if (s.isEmpty()) continue
            if (s.contains(NAME)) st.hasName = true
            if (KEYWORDS.any { s.contains(it) }) st.hasKeyword = true
            if (UNINSTALL.any { s.contains(it) }) st.hasUninstall = true
        }
        val cls = node.className?.toString() ?: ""
        if (cls.contains("Switch", ignoreCase = true)) st.hasSwitch = true

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            walk(child, st, depth + 1)
            child.safeRecycle()
        }
    }
}
