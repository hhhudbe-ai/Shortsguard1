package com.shortsguard.app.data

/**
 * The questions a person must answer before ShortsGuard can be uninstalled or switched off.
 * Index 0 is the "why" question that always comes first; then 15 reflection questions.
 */
object GateQuestions {
    val items: List<String> = listOf(
        "Why do you want to remove or switch off ShortsGuard right now? Be honest about what exactly is bothering you.",
        "What did you want ShortsGuard to protect you from when you installed it, and why did that matter to you?",
        "Describe the last time you scrolled short videos for much longer than you planned. How did you feel afterwards?",
        "What would you honestly have done with the time you spent on Shorts and Reels this past week?",
        "Which goal or responsibility in your life suffers most when you lose time to short videos? Explain how.",
        "Is the real problem ShortsGuard, or the urge to keep scrolling? Describe what you feel right before you want to turn it off.",
        "What happened in the last hour that makes you want to remove it now? Is it stress, boredom, loneliness, or something else?",
        "If you delete the app, what exactly will you do differently tomorrow morning? Describe your first hour in detail.",
        "Imagine one month from now if you keep scrolling with no limits at all. What does a normal day look like?",
        "Imagine one month from now if you keep this app running. What has improved, and what are you proud of?",
        "Which people in your life would be worried or disappointed if they saw how much time you give to short videos? Why?",
        "Name three useful things you could do in the next twenty minutes instead of scrolling, and say which one you will choose.",
        "What would you tell a close friend who wanted to delete a tool that was helping them, for the same reason you gave?",
        "Have you tried changing your habits or taking a real break instead of removing the app? What stopped you?",
        "What promise did you make to yourself when you installed this app, and are you really willing to break it? Explain.",
        "Write a short message to your future self about why you are making this decision and what you want him to remember.",
    )
}

object GateRules {
    const val MIN_CHARS = 100
    const val MIN_WORDS = 15
    const val MIN_UNIQUE = 8

    private val spaces = Regex("\\s+")

    private fun clean(text: String): String = text.trim().replace(spaces, " ")

    fun cleanLength(text: String): Int = clean(text).length

    /** Returns null when the answer is acceptable, otherwise a short hint for the person. */
    fun problem(text: String, others: List<String>): String? {
        val t = clean(text)
        if (t.length < MIN_CHARS) return "${MIN_CHARS - t.length} more characters to go."
        val words = t.split(' ').filter { w -> w.any { it.isLetterOrDigit() } }
        if (words.size < MIN_WORDS) return "Write real sentences - at least $MIN_WORDS words."
        if (words.map { it.lowercase() }.toSet().size < MIN_UNIQUE) return "Too repetitive. Say something different."
        if (others.any { clean(it).equals(t, ignoreCase = true) }) return "You already used this answer. Answer this question on its own."
        return null
    }
}
