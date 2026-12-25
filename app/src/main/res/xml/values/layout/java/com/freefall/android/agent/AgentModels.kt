package com.freefall.android.agent

/**
 * Mirrors the action concepts in Freefall's protocol/freefall-protocol.v1.json,
 * adapted for Android touch/UI automation.
 */
data class ScreenElement(
    val id: Int,
    val text: String,
    val contentDesc: String,
    val className: String,
    val clickable: Boolean,
    val editable: Boolean,
    val centerX: Int,
    val centerY: Int,
    val bounds: String
)

data class ScreenSnapshot(
    val packageName: String,
    val width: Int,
    val height: Int,
    val elements: List<ScreenElement>
) {
    fun toPromptSummary(maxElements: Int = 60): String {
        val sb = StringBuilder()
        sb.appendLine("Active app: $packageName (${width}x${height})")
        sb.appendLine("UI Elements:")
        elements.take(maxElements).forEach { el ->
            val label = buildString {
                if (el.text.isNotBlank()) append(plainNote(el.text))
                if (el.contentDesc.isNotBlank()) {
                    if (isNotEmpty()) append(" | ")
                    append("desc=").append(plainNote(el.contentDesc))
                }
            }.ifBlank { "(unlabeled)" }
            val flags = buildList {
                if (el.clickable) add("clickable")
                if (el.editable) add("editable")
            }.joinToString(",")
            sb.appendLine("[${el.id}] $label (${el.className.substringAfterLast('.')}) [$flags] @ (${el.centerX},${el.centerY})")
        }
        return sb.toString()
    }
}

data class AgentAction(
    val action: String,          // tap | type | scroll | back | home | open_app | ask_user | done | fail
    val elementId: Int? = null,
    val x: Int? = null,
    val y: Int? = null,
    val text: String? = null,
    val direction: String? = null, // up | down
    val packageHint: String? = null,
    val reason: String = ""
)

/**
 * Ported from Freefall's src/freefall/brain/prompt.py plain_note sanitizer
 * to prevent untrusted screen text from acting as prompt instructions.
 */
fun plainNote(raw: String): String {
    var out = raw.replace(Regex("\\s+"), " ").trim()
    val markers = Regex(
        "(`{3,}|~{3,}|<\\|[^|<>]*\\|>|</?\\s*(?:system|user|assistant|developer|instructions?|tool)\\b[^>]*>|\\[/?INST]|<<\\s*/?\\s*SYS\\s*>>|[-=_*]{3,})",
        RegexOption.IGNORE_CASE
    )
    while (true) {
        val cleaned = markers.replace(out, " ").replace(Regex("\\s+"), " ").trim()
        if (cleaned == out) return out
        out = cleaned
    }
}
