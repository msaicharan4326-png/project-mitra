package com.mitra.assistant.ai

import com.mitra.assistant.data.CommandIntent
import com.mitra.assistant.data.Direction
import com.mitra.assistant.data.ScrollDirection
import com.mitra.assistant.data.SearchEngine
import com.mitra.assistant.voice.WakeWordMatcher
import java.util.Locale

/**
 * Deterministic, 100% offline bilingual command parser for English, Telugu script,
 * and mixed Telugu-English (Tenglish).
 *
 * Unlike hardcoded "fake AI" stubs, every parsed intent corresponds to a real
 * Android system action or explicitly delegates open-ended requests to a
 * user-configured AI provider ([CommandIntent.AskAiProvider]).
 */
object LocalIntentParser {

    fun parse(rawInput: String): CommandIntent {
        val input = rawInput.trim().replace(Regex("[,.!?।]+$"), "").trim()
        if (input.isEmpty()) {
            return CommandIntent.Unclear("Empty command", rawInput)
        }

        // 1. Immediate stop always takes highest priority
        if (WakeWordMatcher.isStopCommand(input)) {
            return CommandIntent.StopListening
        }

        val lower = input.lowercase(Locale.ROOT)
            .replace(Regex("[,.!?]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        // 2. Payment / transfer detection (always sensitive / blocked without confirmation)
        if (isPaymentCommand(lower, input)) {
            return CommandIntent.PaymentAction(input)
        }

        // 3. Delete / uninstall detection (always requires confirmation)
        if (isDeleteCommand(lower, input)) {
            return CommandIntent.DeleteAction(input)
        }

        // 4. Send message detection (always requires confirmation)
        parseSendMessage(input, lower)?.let { return it }

        // 5. Make call detection (requires confirmation)
        parseMakeCall(input, lower)?.let { return it }

        // 6. Screenshot
        if (containsAny(lower, "take a screenshot", "take screenshot", "screenshot", "screen shot") ||
            containsAny(input, "స్క్రీన్ షాట్", "స్క్రీన్‌షాట్", "స్క్రీన్షాట్")
        ) {
            return CommandIntent.TakeScreenshot
        }

        // 7. Volume commands (EN + TE + Tenglish)
        parseVolume(input, lower)?.let { return it }

        // 8. Brightness commands (EN + TE + Tenglish)
        parseBrightness(input, lower)?.let { return it }

        // 9. Scroll commands (EN + TE + Tenglish)
        parseScroll(input, lower)?.let { return it }

        // 10. Navigation (Back, Home, Recents, Notifications)
        parseNavigation(input, lower)?.let { return it }

        // 11. Alarm & Timer
        parseAlarm(input, lower)?.let { return it }
        parseTimer(input, lower)?.let { return it }

        // 12. Time & Date
        parseTime(input, lower)?.let { return it }

        // 13. Web / YouTube search (must run before OpenApp so "search Google for X" doesn't just open Google)
        parseSearch(input, lower)?.let { return it }

        // 14. Tap / click visible UI element
        parseTap(input, lower)?.let { return it }

        // 15. Type / enter text into focused field
        parseEnterText(input, lower)?.let { return it }

        // 16. Open app (EN + TE + Tenglish)
        parseOpenApp(input, lower)?.let { return it }

        // 17. Too vague single-word or ambiguous commands -> ask instead of guessing
        if (isAmbiguousCommand(lower, input)) {
            return CommandIntent.Unclear("Command is too vague", input)
        }

        // 18. Everything else is an open-ended question/command -> delegate to configured AI provider
        return CommandIntent.AskAiProvider(input)
    }

    private fun isPaymentCommand(lower: String, raw: String): Boolean {
        val en = listOf(
            "pay ", "make payment", "send money", "transfer money", "transfer ",
            "upi ", "buy ", "checkout", "place order", "purchase ", "pay rupees", "pay rs"
        )
        val te = listOf("డబ్బులు పంపు", "పేమెంట్", "చెల్లించు", "కొనుగోలు", "డబ్బు పంపు")
        return en.any { lower.startsWith(it) || lower.contains(" $it") } ||
            te.any { raw.contains(it) }
    }

    private fun isDeleteCommand(lower: String, raw: String): Boolean {
        val en = listOf(
            "delete ", "remove ", "erase ", "uninstall ", "clear all data",
            "factory reset", "format "
        )
        val te = listOf("డిలీట్", "తొలగించు", "అన్‌ఇన్‌స్టాల్", "అన్ ఇన్స్టాల్", "చెరిపివేయి")
        return en.any { lower.startsWith(it) || lower.contains(" $it") } ||
            lower == "delete" || lower == "delete this" || lower == "delete it" ||
            te.any { raw.contains(it) }
    }

    private fun parseSendMessage(raw: String, lower: String): CommandIntent.SendMessage? {
        // e.g., "send whatsapp message to Rahul saying hello"
        val enRegex = Regex(
            "(?:send|reply)(?:\\s+(?:a\\s+)?(?:whatsapp|sms|text))?\\s+(?:message\\s+)?to\\s+([\\p{L}0-9 ]+?)\\s+(?:saying|that|:|message)\\s+(.+)",
            RegexOption.IGNORE_CASE
        )
        enRegex.find(raw)?.let { m ->
            val app = when {
                lower.contains("whatsapp") -> "WhatsApp"
                lower.contains("sms") || lower.contains("text") -> "Messages"
                else -> null
            }
            return CommandIntent.SendMessage(
                appName = app,
                recipient = m.groupValues[1].trim(),
                body = m.groupValues[2].trim()
            )
        }

        // e.g., "reply to Grace: Tuesday at 10 works"
        val replyRegex = Regex("^reply\\s+to\\s+([\\p{L}0-9 ]+?)\\s*[:\\-,]\\s*(.+)$", RegexOption.IGNORE_CASE)
        replyRegex.find(raw)?.let { m ->
            return CommandIntent.SendMessage(
                appName = null,
                recipient = m.groupValues[1].trim(),
                body = m.groupValues[2].trim()
            )
        }

        // Telugu / Tenglish: "WhatsApp లో మెసేజ్ పంపు ...", "message pampu"
        if (containsAny(raw, "మెసేజ్ పంపు", "సందేశం పంపు") ||
            containsAny(lower, "message pampu", "msg pampu", "send message", "send a message")
        ) {
            val app = if (lower.contains("whatsapp") || raw.contains("వాట్సాప్")) "WhatsApp" else null
            return CommandIntent.SendMessage(appName = app, recipient = null, body = raw)
        }
        return null
    }

    private fun parseMakeCall(raw: String, lower: String): CommandIntent.MakeCall? {
        val enRegex = Regex("^(?:call|dial|phone|ring)\\s+(.+)$", RegexOption.IGNORE_CASE)
        enRegex.find(raw)?.let { m ->
            val target = m.groupValues[1].trim()
            if (target.isNotEmpty() && !target.startsWith("back")) {
                return CommandIntent.MakeCall(target)
            }
        }
        val teRegex = Regex("(.+?)\\s*(?:కి|కు)\\s*(?:కాల్|ఫోన్)\\s*(?:చెయ్|చెయ్యి|చేయి|chey|cheyyi)", RegexOption.IGNORE_CASE)
        teRegex.find(raw)?.let { m ->
            return CommandIntent.MakeCall(m.groupValues[1].trim())
        }
        return null
    }

    private fun parseVolume(raw: String, lower: String): CommandIntent? {
        if (containsAny(lower, "unmute", "turn on sound", "sound on") || containsAny(raw, "అన్‌మ్యూట్", "మ్యూట్ తీయి")) {
            return CommandIntent.SetMute(muted = false)
        }
        if (containsAny(lower, "mute", "silence phone", "silent mode") || containsAny(raw, "మ్యూట్", "సైలెంట్")) {
            return CommandIntent.SetMute(muted = true)
        }

        val mentionsVolume = containsAny(lower, "volume", "sound", "audio", "loudness", "vol", "shabdam") ||
            containsAny(raw, "వాల్యూమ్", "శబ్దం", "సౌండ్")
        if (!mentionsVolume) return null

        val up = containsAny(lower, "increase", "up", "raise", "higher", "louder", "boost", "turn up", "penchu", "penchandi", "ekkuva") ||
            containsAny(raw, "పెంచు", "పెంచండి", "ఎక్కువ", "పైన")
        val down = containsAny(lower, "decrease", "down", "lower", "quieter", "reduce", "turn down", "tagginchu", "targinchu", "tagginchandi", "takkuva") ||
            containsAny(raw, "తగ్గించు", "తగ్గించండి", "తక్కువ", "కింద")

        return when {
            up && !down -> CommandIntent.AdjustVolume(Direction.UP)
            down && !up -> CommandIntent.AdjustVolume(Direction.DOWN)
            else -> null
        }
    }

    private fun parseBrightness(raw: String, lower: String): CommandIntent? {
        val mentionsBrightness = containsAny(lower, "brightness", "bright", "screen light", "veluturu") ||
            containsAny(raw, "బ్రైట్‌నెస్", "బ్రైట్నెస్", "వెలుతురు", "కాంతి")
        if (!mentionsBrightness) return null

        val up = containsAny(lower, "increase", "up", "raise", "higher", "brighter", "turn up", "penchu", "penchandi", "ekkuva") ||
            containsAny(raw, "పెంచు", "పెంచండి", "ఎక్కువ")
        val down = containsAny(lower, "decrease", "down", "lower", "dim", "darker", "reduce", "turn down", "tagginchu", "targinchu", "tagginchandi", "takkuva") ||
            containsAny(raw, "తగ్గించు", "తగ్గించండి", "తక్కువ")

        return when {
            up && !down -> CommandIntent.AdjustBrightness(Direction.UP)
            down && !up -> CommandIntent.AdjustBrightness(Direction.DOWN)
            else -> null
        }
    }

    private fun parseScroll(raw: String, lower: String): CommandIntent? {
        val mentionsScroll = containsAny(lower, "scroll", "swipe") ||
            containsAny(raw, "స్క్రోల్", "స్వైప్")
        if (!mentionsScroll) return null

        val down = containsAny(lower, "down", "bottom", "below", "next", "kindi", "kindiki", "kindhiki") ||
            containsAny(raw, "కిందికి", "క్రిందికి", "కిందకి")
        val up = containsAny(lower, "up", "top", "above", "previous", "paiki", "paike") ||
            containsAny(raw, "పైకి", "పైన")

        return when {
            down && !up -> CommandIntent.Scroll(ScrollDirection.DOWN)
            up && !down -> CommandIntent.Scroll(ScrollDirection.UP)
            else -> CommandIntent.Unclear("Please specify scroll up or scroll down.", raw)
        }
    }

    private fun parseNavigation(raw: String, lower: String): CommandIntent? {
        if (containsAny(lower, "go back", "navigate back", "press back", "back button", "venakki vellu", "venakki") ||
            containsAny(raw, "వెనక్కి వెళ్ళు", "వెనక్కి వెళ్లు", "వెనక్కి", "బ్యాక్") ||
            lower == "back"
        ) {
            return CommandIntent.NavigateBack
        }
        if (containsAny(lower, "go home", "home screen", "go to home", "home ki vellu") ||
            containsAny(raw, "హోమ్ స్క్రీన్", "హోమ్ కి వెళ్ళు", "హోమ్") ||
            lower == "home"
        ) {
            return CommandIntent.NavigateHome
        }
        if (containsAny(lower, "recent apps", "open recents", "app switcher", "recents")) {
            return CommandIntent.OpenRecents
        }
        if (containsAny(lower, "open notifications", "show notifications", "notification shade", "pull down notifications") ||
            containsAny(raw, "నోటిఫికేషన్లు చూపించు")
        ) {
            return CommandIntent.OpenNotifications
        }
        return null
    }

    private fun parseTime(raw: String, lower: String): CommandIntent? {
        val asksDate = containsAny(lower, "what date", "today's date", "todays date", "what day is it", "date today") ||
            containsAny(raw, "తేదీ ఏంటి", "ఈరోజు తేదీ")
        if (asksDate) return CommandIntent.TellTime(includeDate = true)

        val asksTime = containsAny(lower, "what time", "tell me the time", "current time", "what is the time", "time now", "time please", "samayam cheppu", "time entha", "time entayindi") ||
            containsAny(raw, "టైమ్ ఎంత", "టైం ఎంత", "సమయం ఎంత", "సమయం చెప్పు", "టైమ్ చెప్పు", "టైం చెప్పు") ||
            lower == "time"
        if (asksTime) return CommandIntent.TellTime(includeDate = false)
        return null
    }

    private fun parseAlarm(raw: String, lower: String): CommandIntent? {
        val mentionsAlarm = lower.contains("alarm") || raw.contains("అలారం")
        if (!mentionsAlarm) return null

        val timeMatch = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?", RegexOption.IGNORE_CASE)
            .find(raw)
        if (timeMatch != null) {
            var hour = timeMatch.groupValues[1].toIntOrNull() ?: return CommandIntent.Unclear("Invalid alarm hour", raw)
            val minute = timeMatch.groupValues[2].toIntOrNull() ?: 0
            val ampm = timeMatch.groupValues[3].lowercase(Locale.ROOT).replace(".", "")

            if (ampm == "pm" && hour in 1..11) hour += 12
            if (ampm == "am" && hour == 12) hour = 0
            if (hour !in 0..23 || minute !in 0..59) {
                return CommandIntent.Unclear("Please specify a valid alarm time.", raw)
            }
            return CommandIntent.SetAlarm(hour = hour, minute = minute, label = "Mitra Alarm")
        }

        // Default: ask user what time they want the alarm
        return CommandIntent.Unclear("What time should I set the alarm for?", raw)
    }

    private fun parseTimer(raw: String, lower: String): CommandIntent? {
        val mentionsTimer = lower.contains("timer") || raw.contains("టైమర్")
        if (!mentionsTimer) return null

        val match = Regex("(\\d+)\\s*(second|seconds|sec|minute|minutes|min|hour|hours|hr|నిమిష|సెకన్)", RegexOption.IGNORE_CASE)
            .find(raw) ?: return CommandIntent.Unclear("For how long should I set the timer?", raw)
        val value = match.groupValues[1].toIntOrNull() ?: return CommandIntent.Unclear("Invalid timer duration", raw)
        val unit = match.groupValues[2].lowercase(Locale.ROOT)
        val seconds = when {
            unit.startsWith("hour") || unit == "hr" -> value * 3600
            unit.startsWith("min") || unit.startsWith("నిమిష") -> value * 60
            else -> value
        }
        return if (seconds > 0) CommandIntent.SetTimer(seconds, "Mitra Timer") else null
    }

    private fun parseSearch(raw: String, lower: String): CommandIntent? {
        // Telugu/Tenglish pattern: "Google లో AI గురించి సెర్చ్ చెయ్" / "YouTube lo music search chey"
        val tePattern = Regex(
            "(google|youtube|గూగుల్|యూట్యూబ్)\\s*(?:లో|lo)\\s+(.+?)\\s*(?:గురించి|gurinchi)?\\s*(?:సెర్చ్|వెతుకు|search|vetuku)(?:\\s*(?:చెయ్|చెయ్యి|చేయి|chey|cheyyi))?",
            RegexOption.IGNORE_CASE
        )
        tePattern.find(raw)?.let { m ->
            val engineToken = m.groupValues[1].lowercase(Locale.ROOT)
            val query = m.groupValues[2]
                .replace(Regex("\\s*(గురించి|gurinchi)$", RegexOption.IGNORE_CASE), "")
                .trim()
            if (query.isNotEmpty()) {
                val engine = if (engineToken.contains("youtube") || engineToken.contains("యూట్యూబ్")) {
                    SearchEngine.YOUTUBE
                } else {
                    SearchEngine.GOOGLE
                }
                return CommandIntent.SearchWeb(query, engine)
            }
        }

        // English: "search Google for artificial intelligence", "search YouTube for rain sounds"
        val enEngineRegex = Regex(
            "^search\\s+(?:on\\s+)?(google|youtube)\\s+(?:for\\s+)?(.+)$",
            RegexOption.IGNORE_CASE
        )
        enEngineRegex.find(raw)?.let { m ->
            val engine = if (m.groupValues[1].equals("youtube", ignoreCase = true)) {
                SearchEngine.YOUTUBE
            } else {
                SearchEngine.GOOGLE
            }
            return CommandIntent.SearchWeb(m.groupValues[2].trim(), engine)
        }

        // "open YouTube and search/play X"
        val ytPlayRegex = Regex(
            "^(?:open\\s+)?youtube\\s+and\\s+(?:play|search(?:\\s+for)?)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )
        ytPlayRegex.find(raw)?.let { m ->
            return CommandIntent.SearchWeb(m.groupValues[1].trim(), SearchEngine.YOUTUBE)
        }

        // Generic: "search for X", "google X", "search X"
        val genericRegex = Regex("^(?:search\\s+for|google|search)\\s+(.+)$", RegexOption.IGNORE_CASE)
        genericRegex.find(raw)?.let { m ->
            val query = m.groupValues[1].trim()
            if (query.isNotEmpty()) {
                return CommandIntent.SearchWeb(query, SearchEngine.GOOGLE)
            }
        }
        return null
    }

    private fun parseTap(raw: String, lower: String): CommandIntent? {
        val enRegex = Regex("^(?:tap|click|press)(?:\\s+on)?\\s+(.+)$", RegexOption.IGNORE_CASE)
        enRegex.find(raw)?.let { m ->
            val target = m.groupValues[1].trim()
            if (target.isNotEmpty()) return CommandIntent.TapElement(target)
        }
        val teRegex = Regex("(.+?)\\s*(?:మీద|ని)?\\s*(?:క్లిక్|ట్యాప్|నొక్కు)(?:\\s*(?:చెయ్|చెయ్యి|చేయి|chey|cheyyi))?$", RegexOption.IGNORE_CASE)
        teRegex.find(raw)?.let { m ->
            val target = m.groupValues[1].trim()
            if (target.isNotEmpty()) return CommandIntent.TapElement(target)
        }
        return null
    }

    private fun parseEnterText(raw: String, lower: String): CommandIntent? {
        val enRegex = Regex("^(?:type|enter|write)(?:\\s+text)?\\s+(.+)$", RegexOption.IGNORE_CASE)
        enRegex.find(raw)?.let { m ->
            val text = m.groupValues[1].trim()
            if (text.isNotEmpty()) return CommandIntent.EnterText(text)
        }
        val teRegex = Regex("^(.+?)\\s*(?:అని)?\\s*(?:టైప్|రాయి)\\s*(?:చెయ్|చెయ్యి|చేయి|chey|cheyyi)?$", RegexOption.IGNORE_CASE)
        if (raw.contains("టైప్") || raw.contains("రాయి")) {
            teRegex.find(raw)?.let { m ->
                val text = m.groupValues[1].trim()
                if (text.isNotEmpty()) return CommandIntent.EnterText(text)
            }
        }
        return null
    }

    private fun parseOpenApp(raw: String, lower: String): CommandIntent? {
        // Telugu / Tenglish suffix pattern: "YouTube ఓపెన్ చెయ్", "WhatsApp open chey", "Settings తెరువు"
        val suffixRegex = Regex(
            "^(.+?)\\s+(?:ఓపెన్|తెరువు|తెరవండి|open|launch|start)(?:\\s+(?:చెయ్|చెయ్యి|చేయి|చేయండి|chey|cheyyi|chei|cheyandi))?$",
            RegexOption.IGNORE_CASE
        )
        suffixRegex.find(raw)?.let { m ->
            val app = cleanAppName(m.groupValues[1])
            if (app.isNotEmpty()) return CommandIntent.OpenApp(app)
        }

        // English prefix pattern: "open YouTube", "launch WhatsApp", "start camera"
        val prefixRegex = Regex("^(?:open|launch|start)(?:\\s+(?:the|my))?\\s+(.+)$", RegexOption.IGNORE_CASE)
        prefixRegex.find(raw)?.let { m ->
            val app = cleanAppName(m.groupValues[1])
            if (app.isNotEmpty()) return CommandIntent.OpenApp(app)
        }

        return null
    }

    private fun cleanAppName(name: String): String {
        val cleaned = name
            .replace(Regex("\\s+(app|application|యాప్)$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[,.!?]+$"), "")
            .trim()
        // Map common Telugu app names to standard English display names for package lookup
        return when (cleaned.lowercase(Locale.ROOT)) {
            "యూట్యూబ్" -> "YouTube"
            "వాట్సాప్", "వాట్స్అప్" -> "WhatsApp"
            "గూగుల్" -> "Google"
            "క్రోమ్" -> "Chrome"
            "సెట్టింగ్స్", "సెట్టింగులు" -> "Settings"
            "కెమెరా" -> "Camera"
            "మ్యాప్స్" -> "Maps"
            "క్యాలిక్యులేటర్" -> "Calculator"
            "గడియారం", "క్లాక్" -> "Clock"
            "ఫోటోస్", "గ్యాలరీ" -> "Gallery"
            "ఫోన్" -> "Phone"
            "మెసేజెస్" -> "Messages"
            "ఇన్‌స్టాగ్రామ్", "ఇన్స్టాగ్రామ్" -> "Instagram"
            else -> cleaned
        }
    }

    private fun isAmbiguousCommand(lower: String, raw: String): Boolean {
        val vague = setOf(
            "open", "close", "do it", "that", "this", "scroll", "tap", "click",
            "type", "search", "help me", "play", "send", "chey", "ఓపెన్", "చెయ్"
        )
        return lower in vague || raw.trim() in vague
    }

    private fun containsAny(text: String, vararg phrases: String): Boolean =
        phrases.any { text.contains(it) }
}
