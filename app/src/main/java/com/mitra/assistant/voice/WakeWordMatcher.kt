package com.mitra.assistant.voice

import java.util.Locale

data class WakeWordResult(
    val detected: Boolean,
    val trailingCommand: String = "",
    val matchedPhrase: String = ""
)

/**
 * Pure Kotlin matcher for bilingual wake words (English, Telugu script, Tenglish)
 * and immediate stop phrases.
 */
object WakeWordMatcher {

    private val defaultWakeVariants = listOf(
        "hey mitra",
        "hey mithra",
        "hey meetra",
        "hi mitra",
        "hi mithra",
        "hello mitra",
        "ok mitra",
        "okay mitra",
        "a mitra",
        "హే మిత్ర",
        "హే మిత్రా",
        "హాయ్ మిత్ర",
        "హలో మిత్ర",
        "ఓకే మిత్ర",
        "మిత్ర",
        "మిత్రా"
    )

    private val stopPhrases = listOf(
        "stop listening",
        "mitra stop",
        "mithra stop",
        "emergency stop",
        "stop mitra",
        "turn off mitra",
        "turn off listening",
        "go to sleep",
        "stop assistant",
        "cancel everything",
        "ఆపు",
        "స్టాప్",
        "మిత్ర ఆపు",
        "మిత్రా ఆపు",
        "మిత్ర స్టాప్",
        "వినడం ఆపు",
        "ఆగిపో",
        "aapu",
        "mitra aapu",
        "vinadam aapu"
    )

    fun matchWakeWord(utterance: String, customWakePhrase: String = "Hey Mitra"): WakeWordResult {
        val raw = utterance.trim()
        if (raw.isEmpty()) return WakeWordResult(false)

        val normalized = normalize(raw)
        val candidates = buildList {
            val customNorm = normalize(customWakePhrase)
            if (customNorm.isNotEmpty()) add(customNorm)
            addAll(defaultWakeVariants.map { normalize(it) })
        }.distinct().sortedByDescending { it.length }

        for (phrase in candidates) {
            val idx = normalized.indexOf(phrase)
            if (idx >= 0) {
                // Ensure we match on word boundary where applicable (ASCII words)
                val beforeOk = idx == 0 || !normalized[idx - 1].isLetterOrDigit()
                val afterIdx = idx + phrase.length
                val afterOk = afterIdx >= normalized.length || !normalized[afterIdx].isLetterOrDigit()
                if (beforeOk && afterOk) {
                    val trailing = extractTrailingText(raw, phrase)
                    return WakeWordResult(
                        detected = true,
                        trailingCommand = trailing,
                        matchedPhrase = phrase
                    )
                }
            }
        }
        return WakeWordResult(false)
    }

    fun isStopCommand(utterance: String): Boolean {
        val norm = normalize(utterance)
        if (norm.isEmpty()) return false
        return stopPhrases.any { phrase ->
            val p = normalize(phrase)
            norm == p || norm.startsWith("$p ") || norm.endsWith(" $p") ||
                (p.length >= 6 && norm.contains(p))
        }
    }

    private fun extractTrailingText(original: String, normalizedPhrase: String): String {
        val tokens = normalizedPhrase.split(" ").filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return ""

        // Walk original string tokens preserving Telugu script & original casing
        val rawParts = original.trim().split(Regex("[\\s,.:;!?]+")).filter { it.isNotEmpty() }
        for (start in 0..rawParts.size - tokens.size) {
            val match = tokens.indices.all { offset ->
                normalize(rawParts[start + offset]) == tokens[offset]
            }
            if (match) {
                return rawParts.drop(start + tokens.size).joinToString(" ").trim()
            }
        }
        return ""
    }

    private fun normalize(input: String): String {
        return input
            .lowercase(Locale.ROOT)
            .replace(Regex("[,.!?;:'\"()\\[\\]{}\\-]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
