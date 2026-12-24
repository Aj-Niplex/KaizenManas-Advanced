package me.rerere.rikkahub.data.model

import kotlinx.serialization.Serializable

@Serializable
data class ChatSuggestion(
    val label: String,
    val prompt: String,
) {
    /**
     * Encodes into a single String compatible with [Conversation.chatSuggestions]: `List<String>`
     * so no Room database migration is needed.
     */
    fun encode(): String {
        val cleanLabel = label.normalizeSingleLine()
        val cleanPrompt = prompt.normalizeSingleLine()
        return if (cleanLabel.isBlank() || cleanLabel == cleanPrompt) {
            cleanPrompt
        } else {
            "$cleanLabel $SEPARATOR $cleanPrompt"
        }
    }

    companion object {
        const val SEPARATOR = "|||"
        const val MAX_SUGGESTIONS = 3

        private const val FALLBACK_LABEL_MAX_CHARS = 32
        private val LIST_PREFIX_REGEX = Regex("""^\s*(?:[-*•]|\d+[.)])\s+""")
        private val CODE_FENCE_REGEX = Regex("""^```[\w-]*\s*$""")
        private val WHITESPACE_REGEX = Regex("""\s+""")

        /**
         * Decodes a stored suggestion string.
         * Fully backward compatible with plain strings from older DB rows or custom user prompts.
         */
        fun decode(raw: String): ChatSuggestion {
            val trimmed = raw.trim()
            val sepIndex = trimmed.indexOf(SEPARATOR)
            if (sepIndex > 0) {
                val label = trimmed.substring(0, sepIndex).normalizeSingleLine()
                val prompt = trimmed.substring(sepIndex + SEPARATOR.length).normalizeSingleLine()
                if (label.isNotBlank() && prompt.isNotBlank()) {
                    return ChatSuggestion(label = label, prompt = prompt)
                }
            }
            val clean = trimmed.normalizeSingleLine()
            return ChatSuggestion(
                label = deriveFallbackLabel(clean),
                prompt = clean,
            )
        }

        /**
         * Parses raw model output into up to [maxCount] rich suggestions.
         * Handles:
         * - Preferred format: `Short Label ||| Full actionable prompt.`
         * - Plain newline-separated lines (legacy/custom user prompts)
         * - Accidental markdown bullets, numbering, or code fences
         */
        fun parseModelOutput(raw: String, maxCount: Int = MAX_SUGGESTIONS): List<ChatSuggestion> {
            return raw
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotBlank() && !CODE_FENCE_REGEX.matches(it) }
                .map { line -> line.replace(LIST_PREFIX_REGEX, "").trim() }
                .filter { it.isNotBlank() }
                .map { line -> decode(line) }
                .filter { it.prompt.isNotBlank() }
                .distinctBy { it.label.lowercase() to it.prompt.lowercase() }
                .take(maxCount)
                .toList()
        }

        private fun deriveFallbackLabel(text: String): String {
            if (text.length <= FALLBACK_LABEL_MAX_CHARS) return text
            val shortened = text.take(FALLBACK_LABEL_MAX_CHARS)
            val lastSpace = shortened.lastIndexOf(' ')
            val cut = if (lastSpace >= FALLBACK_LABEL_MAX_CHARS / 2) {
                shortened.substring(0, lastSpace)
            } else {
                shortened
            }
            return cut.trimEnd(',', '.', ';', ':') + "…"
        }

        private fun String.normalizeSingleLine(): String =
            trim().replace(WHITESPACE_REGEX, " ").trim()
    }
}
