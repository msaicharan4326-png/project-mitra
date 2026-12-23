package com.mitra.assistant.accessibility

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import com.mitra.assistant.data.ActionExecutionResult
import com.mitra.assistant.data.CommandIntent
import com.mitra.assistant.data.Direction
import com.mitra.assistant.data.ScrollDirection
import com.mitra.assistant.data.SearchEngine
import com.mitra.assistant.data.SpokenLanguage
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Executes parsed [CommandIntent] actions using real Android APIs and
 * [MitraAccessibilityService]. Fully honors Dry-Run mode.
 */
class ActionExecutor(private val context: Context) {

    private val appContext = context.applicationContext

    fun execute(
        intent: CommandIntent,
        language: SpokenLanguage,
        dryRun: Boolean,
        aiReplyOverride: String? = null
    ): ActionExecutionResult {
        val isTelugu = language == SpokenLanguage.TELUGU

        if (dryRun && intent !is CommandIntent.ReplyOnly && intent !is CommandIntent.Unclear &&
            intent !is CommandIntent.StopListening && intent !is CommandIntent.TellTime
        ) {
            val preview = describeAction(intent)
            return ActionExecutionResult(
                success = true,
                spokenMessage = if (isTelugu) {
                    "డ్రై-రన్ మోడ్: $preview"
                } else {
                    "Dry-run: Would $preview"
                },
                uiSummary = "DRY RUN • $preview",
                isDryRun = true
            )
        }

        return when (intent) {
            is CommandIntent.OpenApp -> openApp(intent.appName, isTelugu)
            is CommandIntent.AdjustVolume -> adjustVolume(intent.direction, isTelugu)
            is CommandIntent.SetMute -> setMute(intent.muted, isTelugu)
            is CommandIntent.AdjustBrightness -> adjustBrightness(intent.direction, intent.delta, isTelugu)
            is CommandIntent.Scroll -> performScroll(intent.direction, isTelugu)
            is CommandIntent.NavigateBack -> performWithAccessibility(isTelugu) { it.performBack() }
            is CommandIntent.NavigateHome -> performWithAccessibility(isTelugu) { it.performHome() }
            is CommandIntent.OpenRecents -> performWithAccessibility(isTelugu) { it.performRecents() }
            is CommandIntent.OpenNotifications -> performWithAccessibility(isTelugu) { it.openNotifications() }
            is CommandIntent.TakeScreenshot -> performWithAccessibility(isTelugu) { it.takeSystemScreenshot() }
            is CommandIntent.TapElement -> performWithAccessibility(isTelugu) { it.tapElementByText(intent.targetText) }
            is CommandIntent.EnterText -> performWithAccessibility(isTelugu) { it.enterText(intent.text, intent.targetHint) }
            is CommandIntent.SearchWeb -> searchWeb(intent.query, intent.engine, isTelugu)
            is CommandIntent.TellTime -> tellTime(intent.includeDate, isTelugu)
            is CommandIntent.SetAlarm -> setAlarm(intent.hour, intent.minute, intent.label, isTelugu)
            is CommandIntent.SetTimer -> setTimer(intent.seconds, intent.label, isTelugu)
            is CommandIntent.SendMessage -> prepareMessage(intent, isTelugu)
            is CommandIntent.MakeCall -> openDialer(intent.target, isTelugu)
            is CommandIntent.DeleteAction -> ActionExecutionResult(
                success = false,
                spokenMessage = if (isTelugu) {
                    "సురక్షిత కారణాల వల్ల ఆటోమేటిక్ డిలీట్ కోసం స్క్రీన్‌పై 'Delete' బటన్‌ను మీరే ధృవీకరించాలి."
                } else {
                    "Confirmed deletion request. For your safety, please tap the final Delete button directly in the app."
                },
                uiSummary = "Manual final confirmation required for delete"
            )
            is CommandIntent.PaymentAction -> ActionExecutionResult(
                success = false,
                spokenMessage = if (isTelugu) {
                    "భద్రతా కారణాల వల్ల పేమెంట్స్ లేదా మనీ ట్రాన్స్‌ఫర్‌లను మిత్రా చేయదు. దయచేసి మీరే పూర్తి చేయండి."
                } else {
                    "For your security, Mitra never executes payments or transfers. Please complete payments manually."
                },
                uiSummary = "Blocked by payment security policy"
            )
            is CommandIntent.StopListening -> ActionExecutionResult(
                success = true,
                spokenMessage = if (isTelugu) "సరే, ఆపుతున్నాను." else "Stopping now.",
                uiSummary = "Emergency stop triggered"
            )
            is CommandIntent.ReplyOnly -> ActionExecutionResult(
                success = true,
                spokenMessage = aiReplyOverride ?: intent.spokenResponse,
                uiSummary = intent.actionNote ?: "AI reply"
            )
            is CommandIntent.Unclear -> ActionExecutionResult(
                success = false,
                spokenMessage = if (isTelugu) {
                    "క్షమించండి, నాకు స్పష్టంగా అర్థం కాలేదు. దయచేసి మళ్ళీ చెప్పండి."
                } else {
                    intent.reason.ifBlank { "I didn't quite catch that. Could you repeat or clarify?" }
                },
                uiSummary = "Clarification requested"
            )
            is CommandIntent.AskAiProvider -> ActionExecutionResult(
                success = false,
                spokenMessage = "Please configure an AI provider in Settings for open-ended questions.",
                uiSummary = "No AI provider configured"
            )
        }
    }

    private fun openApp(requestedName: String, isTelugu: Boolean): ActionExecutionResult {
        val pm = appContext.packageManager
        val normalizedQuery = requestedName.trim().lowercase(Locale.ROOT)

        // Check known package aliases first for instant launch
        val knownPkg = KNOWN_PACKAGES[normalizedQuery]
        if (knownPkg != null) {
            pm.getLaunchIntentForPackage(knownPkg)?.let { launchIntent ->
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(launchIntent)
                return ActionExecutionResult(
                    true,
                    if (isTelugu) "$requestedName ఓపెన్ చేస్తున్నాను." else "Opening $requestedName.",
                    "Opened $requestedName"
                )
            }
        }

        // Special case for Android Settings
        if (normalizedQuery == "settings" || normalizedQuery == "సెట్టింగ్స్") {
            val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
            return ActionExecutionResult(
                true,
                if (isTelugu) "Settings ఓపెన్ చేస్తున్నాను." else "Opening Settings.",
                "Opened Settings"
            )
        }

        // Search all launchable apps (respects <queries> in manifest)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val bestMatch = resolved.firstOrNull {
            it.loadLabel(pm).toString().equals(requestedName, ignoreCase = true)
        } ?: resolved.firstOrNull {
            it.loadLabel(pm).toString().lowercase(Locale.ROOT).contains(normalizedQuery)
        }

        return if (bestMatch != null) {
            val pkg = bestMatch.activityInfo.packageName
            val appLabel = bestMatch.loadLabel(pm).toString()
            val launch = pm.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(launch)
                ActionExecutionResult(
                    true,
                    if (isTelugu) "$appLabel ఓపెన్ చేస్తున్నాను." else "Opening $appLabel.",
                    "Opened $appLabel"
                )
            } else {
                ActionExecutionResult(false, "Found $appLabel, but it cannot be launched.", "Launch failed")
            }
        } else {
            ActionExecutionResult(
                false,
                if (isTelugu) "$requestedName యాప్ కనిపించలేదు." else "I couldn't find $requestedName installed on this device.",
                "App not found: $requestedName"
            )
        }
    }

    private fun adjustVolume(direction: Direction, isTelugu: Boolean): ActionExecutionResult {
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ActionExecutionResult(false, "Audio service unavailable.", "Volume error")
        val flag = if (direction == Direction.UP) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        // Adjust twice for noticeable feedback
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, flag, AudioManager.FLAG_SHOW_UI)
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, flag, 0)
        val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val pct = (current * 100) / max
        return ActionExecutionResult(
            true,
            if (direction == Direction.UP) {
                if (isTelugu) "వాల్యూమ్ $pct శాతం పెంచాను." else "Volume up to $pct%."
            } else {
                if (isTelugu) "వాల్యూమ్ $pct శాతం తగ్గించాను." else "Volume down to $pct%."
            },
            "Media volume: $pct%"
        )
    }

    private fun setMute(muted: Boolean, isTelugu: Boolean): ActionExecutionResult {
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ActionExecutionResult(false, "Audio service unavailable.", "Mute error")
        val flag = if (muted) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, flag, AudioManager.FLAG_SHOW_UI)
        return ActionExecutionResult(
            true,
            if (muted) {
                if (isTelugu) "మ్యూట్ చేశాను." else "Media muted."
            } else {
                if (isTelugu) "అన్‌మ్యూట్ చేశాను." else "Media unmuted."
            },
            if (muted) "Muted" else "Unmuted"
        )
    }

    private fun adjustBrightness(direction: Direction, delta: Int, isTelugu: Boolean): ActionExecutionResult {
        if (!Settings.System.canWrite(appContext)) {
            return ActionExecutionResult(
                success = false,
                spokenMessage = if (isTelugu) {
                    "బ్రైట్‌నెస్ మార్చడానికి Modify System Settings అనుమతి అవసరం."
                } else {
                    "Please grant Modify System Settings permission to adjust brightness."
                },
                uiSummary = "Needs WRITE_SETTINGS permission",
                needsPermission = "WRITE_SETTINGS"
            )
        }
        return runCatching {
            val cr = appContext.contentResolver
            Settings.System.putInt(
                cr,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val current = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
            val next = if (direction == Direction.UP) {
                (current + delta).coerceIn(10, 255)
            } else {
                (current - delta).coerceIn(10, 255)
            }
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, next)
            val pct = (next * 100) / 255
            ActionExecutionResult(
                true,
                if (direction == Direction.UP) {
                    if (isTelugu) "బ్రైట్‌నెస్ $pct శాతం పెంచాను." else "Brightness up to $pct%."
                } else {
                    if (isTelugu) "బ్రైట్‌నెస్ $pct శాతం తగ్గించాను." else "Brightness down to $pct%."
                },
                "Brightness: $pct%"
            )
        }.getOrElse {
            ActionExecutionResult(false, "Could not adjust brightness: ${it.message}", "Brightness error")
        }
    }

    private fun performScroll(direction: ScrollDirection, isTelugu: Boolean): ActionExecutionResult =
        performWithAccessibility(isTelugu) { it.scroll(direction) }

    private fun performWithAccessibility(
        isTelugu: Boolean,
        block: (MitraAccessibilityService) -> ScreenActionResult
    ): ActionExecutionResult {
        val service = MitraAccessibilityService.instance
            ?: return ActionExecutionResult(
                success = false,
                spokenMessage = if (isTelugu) {
                    "స్క్రీన్ కంట్రోల్ కోసం Permissions లో Mitra Accessibility Service ఆన్ చేయండి."
                } else {
                    "Enable Mitra Accessibility Service in Permissions to control the screen."
                },
                uiSummary = "Needs Accessibility Service",
                needsPermission = "ACCESSIBILITY"
            )
        val res = block(service)
        return ActionExecutionResult(
            success = res.ok,
            spokenMessage = res.message,
            uiSummary = res.message
        )
    }

    private fun searchWeb(query: String, engine: SearchEngine, isTelugu: Boolean): ActionExecutionResult {
        val encoded = URLEncoder.encode(query, "UTF-8")
        return runCatching {
            val intent = when (engine) {
                SearchEngine.YOUTUBE -> Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=$encoded")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                SearchEngine.GOOGLE -> Intent(Intent.ACTION_WEB_SEARCH).apply {
                    putExtra(SearchManager.QUERY, query)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            if (intent.resolveActivity(appContext.packageManager) != null) {
                appContext.startActivity(intent)
            } else {
                val browserFallback = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/search?q=$encoded")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(browserFallback)
            }
            val label = if (engine == SearchEngine.YOUTUBE) "YouTube" else "Google"
            ActionExecutionResult(
                true,
                if (isTelugu) "$label లో $query గురించి సెర్చ్ చేస్తున్నాను." else "Searching $label for $query.",
                "Searched $label: $query"
            )
        }.getOrElse {
            ActionExecutionResult(false, "Could not launch search.", "Search failed")
        }
    }

    private fun tellTime(includeDate: Boolean, isTelugu: Boolean): ActionExecutionResult {
        val locale = if (isTelugu) Locale("te", "IN") else Locale.getDefault()
        val now = Date()
        val formatted = if (includeDate) {
            SimpleDateFormat("EEEE, d MMMM yyyy", locale).format(now)
        } else {
            SimpleDateFormat("h:mm a", locale).format(now)
        }
        val spoken = if (includeDate) {
            if (isTelugu) "ఈరోజు తేదీ $formatted." else "Today is $formatted."
        } else {
            if (isTelugu) "ఇప్పుడు సమయం $formatted." else "It is $formatted."
        }
        return ActionExecutionResult(true, spoken, formatted)
    }

    private fun setAlarm(hour: Int, minute: Int, label: String?, isTelugu: Boolean): ActionExecutionResult {
        return runCatching {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, label ?: "Mitra Alarm")
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            val timeStr = String.format(Locale.ROOT, "%02d:%02d", hour, minute)
            ActionExecutionResult(
                true,
                if (isTelugu) "$timeStr కి అలారం ఓపెన్ చేస్తున్నాను." else "Setting alarm for $timeStr.",
                "Alarm: $timeStr"
            )
        }.getOrElse {
            ActionExecutionResult(false, "No Clock app found to set an alarm.", "Alarm failed")
        }
    }

    private fun setTimer(seconds: Int, label: String?, isTelugu: Boolean): ActionExecutionResult {
        return runCatching {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                putExtra(AlarmClock.EXTRA_MESSAGE, label ?: "Mitra Timer")
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            ActionExecutionResult(
                true,
                if (isTelugu) "$seconds సెకన్ల టైమర్ ఓపెన్ చేస్తున్నాను." else "Opening timer for $seconds seconds.",
                "Timer: ${seconds}s"
            )
        }.getOrElse {
            ActionExecutionResult(false, "No Clock app found to set a timer.", "Timer failed")
        }
    }

    private fun prepareMessage(intent: CommandIntent.SendMessage, isTelugu: Boolean): ActionExecutionResult {
        return runCatching {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, intent.body)
                if (intent.appName.equals("WhatsApp", ignoreCase = true)) {
                    setPackage("com.whatsapp")
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(Intent.createChooser(shareIntent, "Send via").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            ActionExecutionResult(
                true,
                if (isTelugu) "మెసేజ్ సిద్ధంగా ఉంది. దయచేసి యాప్‌లో 'Send' నొక్కండి." else "Message draft ready. Tap Send in the app to complete.",
                "Prepared message draft"
            )
        }.getOrElse {
            ActionExecutionResult(false, "Could not open messaging app.", "Message draft failed")
        }
    }

    private fun openDialer(target: String, isTelugu: Boolean): ActionExecutionResult {
        return runCatching {
            val digitsOnly = target.filter { it.isDigit() || it == '+' }
            val dialIntent = if (digitsOnly.length >= 3) {
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digitsOnly"))
            } else {
                Intent(Intent.ACTION_DIAL)
            }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(dialIntent)
            ActionExecutionResult(
                true,
                if (isTelugu) "$target కోసం డయలర్ ఓపెన్ చేస్తున్నాను." else "Opening dialer for $target.",
                "Opened dialer: $target"
            )
        }.getOrElse {
            ActionExecutionResult(false, "Could not open phone dialer.", "Dialer failed")
        }
    }

    private fun describeAction(intent: CommandIntent): String = when (intent) {
        is CommandIntent.OpenApp -> "open ${intent.appName}"
        is CommandIntent.AdjustVolume -> "turn volume ${intent.direction.name.lowercase()}"
        is CommandIntent.SetMute -> if (intent.muted) "mute audio" else "unmute audio"
        is CommandIntent.AdjustBrightness -> "turn brightness ${intent.direction.name.lowercase()}"
        is CommandIntent.Scroll -> "scroll ${intent.direction.name.lowercase()}"
        is CommandIntent.NavigateBack -> "navigate back"
        is CommandIntent.NavigateHome -> "go to home screen"
        is CommandIntent.OpenRecents -> "open recent apps"
        is CommandIntent.OpenNotifications -> "open notifications"
        is CommandIntent.TakeScreenshot -> "take a screenshot"
        is CommandIntent.TapElement -> "tap \"${intent.targetText}\""
        is CommandIntent.EnterText -> "enter text \"${intent.text}\""
        is CommandIntent.SearchWeb -> "search ${intent.engine.name} for \"${intent.query}\""
        is CommandIntent.SetAlarm -> String.format(Locale.ROOT, "set alarm for %02d:%02d", intent.hour, intent.minute)
        is CommandIntent.SetTimer -> "set timer for ${intent.seconds}s"
        is CommandIntent.SendMessage -> "prepare message \"${intent.body}\""
        is CommandIntent.MakeCall -> "open dialer for ${intent.target}"
        is CommandIntent.DeleteAction -> "ask confirmation to delete"
        is CommandIntent.PaymentAction -> "block payment action"
        else -> "process command"
    }

    companion object {
        private val KNOWN_PACKAGES = mapOf(
            "youtube" to "com.google.android.youtube",
            "whatsapp" to "com.whatsapp",
            "chrome" to "com.android.chrome",
            "google" to "com.google.android.googlequicksearchbox",
            "gmail" to "com.google.android.gm",
            "maps" to "com.google.android.apps.maps",
            "google maps" to "com.google.android.apps.maps",
            "instagram" to "com.instagram.android",
            "spotify" to "com.spotify.music",
            "telegram" to "org.telegram.messenger",
            "calculator" to "com.google.android.calculator",
            "camera" to "com.android.camera",
            "clock" to "com.google.android.deskclock",
            "photos" to "com.google.android.apps.photos"
        )
    }
}
