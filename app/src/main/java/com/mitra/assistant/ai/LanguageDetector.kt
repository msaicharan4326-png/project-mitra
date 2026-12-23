package com.mitra.assistant.ai

import com.mitra.assistant.data.SpokenLanguage
import java.util.Locale

/**
 * Detects whether an utterance is English, Telugu (script), or mixed Telugu-English
 * (including transliterated Tenglish like "YouTube open chey" or "volume penchu").
 */
object LanguageDetector {

    private val teluguUnicodeRange = '\u0C00'..'\u0C7F'

    private val tenglishKeywords = setOf(
        "chey", "cheyyi", "chei", "cheyandi", "chesko",
        "penchu", "penchandi", "tagginchu", "tagginchandi", "targinchu",
        "kindi", "kindiki", "kindhiki", "paiki", "paike",
        "venakki", "venakaki", "vellu", "vellandi",
        "teruvu", "teruvandi", "movu", "aapu", "aapandi", "aagipo",
        "gurinchi", "cheppu", "cheppandi", "entha", "entidi", "entayindi",
        "pettu", "pettandi", "pampu", "pampandi", "teeyi", "teeyandi",
        "nokku", "nokkandi", "lo", "ki", "ku", "nenu", "naaku", "naa",
        "okka", "koncham", "manchidi", "chudu", "chupinchu", "raayi",
        "vinu", "vinadam", "veluturu", "shabdam", "samayam", "ninna", "repu"
    )

    fun detect(text: String, preferred: SpokenLanguage = SpokenLanguage.AUTO): SpokenLanguage {
        if (preferred == SpokenLanguage.ENGLISH && !containsTeluguScript(text) && !hasTenglishMarkers(text)) {
            return SpokenLanguage.ENGLISH
        }
        if (preferred == SpokenLanguage.TELUGU && !containsLatinWords(text)) {
            return SpokenLanguage.TELUGU
        }

        val hasTelugu = containsTeluguScript(text)
        val hasLatin = containsLatinWords(text)
        val hasTenglish = hasTenglishMarkers(text)

        return when {
            hasTelugu && hasLatin -> SpokenLanguage.MIXED
            hasTelugu -> SpokenLanguage.TELUGU
            hasTenglish && hasLatin -> SpokenLanguage.MIXED
            preferred == SpokenLanguage.TELUGU -> SpokenLanguage.TELUGU
            else -> SpokenLanguage.ENGLISH
        }
    }

    fun containsTeluguScript(text: String): Boolean =
        text.any { it in teluguUnicodeRange }

    fun containsLatinWords(text: String): Boolean =
        Regex("[A-Za-z]{2,}").containsMatchIn(text)

    fun hasTenglishMarkers(text: String): Boolean {
        val tokens = text.lowercase(Locale.ROOT)
            .split(Regex("[^a-z]+"))
            .filter { it.isNotEmpty() }
        return tokens.any { it in tenglishKeywords }
    }

    fun bcp47For(language: SpokenLanguage): String = when (language) {
        SpokenLanguage.TELUGU -> "te-IN"
        SpokenLanguage.ENGLISH, SpokenLanguage.MIXED, SpokenLanguage.AUTO -> "en-IN"
    }
}
