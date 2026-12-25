package com.freefall.android.agent

/**
 * Lightweight safety gate inspired by Freefall's safety/ module.
 * Flags high-risk actions (payments, deletions, sending messages, uninstalls)
 * so the agent pauses and asks the user instead of executing blindly.
 */
object SafetyGuard {
    private val riskyKeywords = listOf(
        "pay", "payment", "upi", "send money", "transfer", "checkout", "buy now",
        "delete", "remove account", "uninstall", "factory reset", "erase",
        "send", "confirm order", "place order", "call "
    )

    fun isRisky(action: AgentAction, targetElement: ScreenElement?): String? {
        if (action.action in listOf("done", "fail", "ask_user", "back", "home", "scroll")) {
            return null
        }
        val combined = buildString {
            append(action.reason).append(' ')
            append(action.text.orEmpty()).append(' ')
            append(targetElement?.text.orEmpty()).append(' ')
            append(targetElement?.contentDesc.orEmpty())
        }.lowercase()

        val hit = riskyKeywords.firstOrNull { combined.contains(it) }
        return hit?.let { "Sensitive action detected ('$it'). Ask user to confirm before continuing." }
    }
}
