package com.shortsguard.app.data

/**
 * Describes how to recognise the "short video" part of each app.
 *
 * - wholeApp: the entire app is short-video (TikTok etc.), so being in it at all counts.
 * - idHints: fragments of view-ids that only exist on the full-screen short-video player.
 * - tabDesc/tabId: the bottom-tab ("Shorts" / "Reels") — if it is currently selected we are on that tab.
 *
 * These selectors are heuristics. Apps change their internal view ids from time to time,
 * so if a future update stops being detected, this is the one file to adjust.
 */
data class ShortApp(
    val id: String,
    val label: String,
    val blocks: String,
    val pkgs: List<String>,
    val wholeApp: Boolean = false,
    val experimental: Boolean = false,
    val idHints: List<String> = emptyList(),
    val tabDesc: String? = null,
    val tabId: String? = null,
)

object SupportedApps {
    val all: List<ShortApp> = listOf(
        ShortApp(
            id = "youtube",
            label = "YouTube",
            blocks = "Shorts tab and Shorts player",
            pkgs = listOf("com.google.android.youtube"),
            idHints = listOf(
                "reel_recycler",
                "reel_player_page",
                "reel_watch",
                "shorts_player",
                "shorts_container",
                "shorts_pager",
            ),
            tabDesc = "Shorts",
        ),
        ShortApp(
            id = "instagram",
            label = "Instagram",
            blocks = "Reels tab and Reels viewer",
            pkgs = listOf("com.instagram.android"),
            idHints = listOf(
                "clips_viewer",
                "clips_video_container",
                "root_clips_layout",
            ),
            tabDesc = "Reels",
            tabId = "clips_tab",
        ),
        ShortApp(
            id = "facebook",
            label = "Facebook",
            blocks = "Reels viewer",
            pkgs = listOf("com.facebook.katana", "com.facebook.lite"),
            experimental = true,
            idHints = listOf("reels_viewer", "reel_viewer", "reels_surface"),
        ),
        ShortApp(
            id = "tiktok",
            label = "TikTok",
            blocks = "Entire app",
            pkgs = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
            wholeApp = true,
        ),
        ShortApp(
            id = "others",
            label = "Likee, Kwai, Triller",
            blocks = "Entire apps",
            pkgs = listOf("video.like", "com.kwai.video", "co.triller.droid"),
            wholeApp = true,
        ),
    )

    fun forPackage(pkg: String): ShortApp? = all.firstOrNull { pkg in it.pkgs }
}
