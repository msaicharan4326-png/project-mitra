package com.mitra.assistant.ai

import com.mitra.assistant.data.CommandIntent
import com.mitra.assistant.data.SafetyLevel
import java.util.Locale

/**
 * Enforces privacy and device-security policies before any command executes.
 * Never allows bypassing authentication, passwords, or payment confirmations.
 */
object ActionSafetyPolicy {

    private val sensitiveButtonKeywords = listOf(
        "send", "delete", "remove", "erase", "uninstall", "pay", "buy",
        "purchase", "checkout", "place order", "transfer", "confirm payment",
        "submit order", "factory reset", "sign out", "logout", "deactivate",
        "పంపు", "డిలీట్", "తొలగించు", "చెల్లించు", "కొను"
    )

    private val blockedKeywords = listOf(
        "password", "passcode", "pin", "otp", "cvv", "card number", "unlock phone",
        "bypass", "disable lock", "enter pin", "upi pin",
        "పాస్‌వర్డ్", "పాస్వర్డ్", "పిన్", "ఓటీపీ"
    )

    fun evaluate(intent: CommandIntent, requireConfirmation: Boolean = true): SafetyLevel {
        return when (intent) {
            is CommandIntent.PaymentAction -> SafetyLevel.BLOCKED
            is CommandIntent.SendMessage -> if (requireConfirmation) SafetyLevel.REQUIRES_CONFIRMATION else SafetyLevel.SAFE
            is CommandIntent.MakeCall -> if (requireConfirmation) SafetyLevel.REQUIRES_CONFIRMATION else SafetyLevel.SAFE
            is CommandIntent.DeleteAction -> SafetyLevel.REQUIRES_CONFIRMATION // Always confirm destructive deletes
            is CommandIntent.EnterText -> {
                val lower = intent.text.lowercase(Locale.ROOT)
                val hintLower = intent.targetHint.orEmpty().lowercase(Locale.ROOT)
                when {
                    blockedKeywords.any { lower.contains(it) || hintLower.contains(it) } -> SafetyLevel.BLOCKED
                    else -> SafetyLevel.SAFE
                }
            }
            is CommandIntent.TapElement -> {
                val lower = intent.targetText.lowercase(Locale.ROOT)
                when {
                    blockedKeywords.any { lower.contains(it) } -> SafetyLevel.BLOCKED
                    sensitiveButtonKeywords.any { lower.contains(it) } && requireConfirmation ->
                        SafetyLevel.REQUIRES_CONFIRMATION
                    else -> SafetyLevel.SAFE
                }
            }
            else -> SafetyLevel.SAFE
        }
    }

    fun isSensitiveUiLabel(label: String?): Boolean {
        if (label.isNullOrBlank()) return false
        val lower = label.lowercase(Locale.ROOT)
        return sensitiveButtonKeywords.any { lower == it || lower.contains(it) }
    }

    fun confirmationSummary(intent: CommandIntent): Pair<String, String> = when (intent) {
        is CommandIntent.SendMessage -> {
            val target = intent.recipient?.let { "to $it" } ?: "in ${intent.appName ?: "messaging app"}"
            "Confirm Sending Message" to "Send message $target:\n\"${intent.body}\""
        }
        is CommandIntent.MakeCall ->
            "Confirm Phone Call" to "Open dialer/call for: ${intent.target}?"
        is CommandIntent.DeleteAction ->
            "Confirm Delete Action" to "You asked to perform a potentially destructive action:\n\"${intent.description}\"\n\nProceed?"
        is CommandIntent.TapElement ->
            "Confirm Sensitive Tap" to "Tap screen element labeled \"${intent.targetText}\"?"
        else ->
            "Confirm Action" to "Proceed with this action?"
    }
}
