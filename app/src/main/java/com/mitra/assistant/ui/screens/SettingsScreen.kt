package com.mitra.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mitra.assistant.data.AiProviderType
import com.mitra.assistant.data.MitraSettings
import com.mitra.assistant.data.MitraUiState
import com.mitra.assistant.data.RuntimeState
import com.mitra.assistant.data.SpokenLanguage
import com.mitra.assistant.data.WakeMode
import com.mitra.assistant.ui.theme.MitraColors
import com.mitra.assistant.voice.MitraTtsManager

@Composable
fun SettingsScreen(
    state: MitraUiState,
    onUpdateSettings: (MitraSettings) -> Unit,
    onSaveApiKey: (AiProviderType, String) -> Unit,
    onClearAllApiKeys: () -> Unit,
    onClearHistory: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val settings = state.settings
    var apiKeyDraft by remember(settings.aiProvider) {
        mutableStateOf(RuntimeState.getApiKey(settings.aiProvider))
    }
    var modelDraft by remember(settings.aiProvider) {
        mutableStateOf(settings.aiModel)
    }
    var endpointDraft by remember(settings.aiProvider) {
        mutableStateOf(settings.aiEndpoint)
    }
    var wakePhraseDraft by remember(settings.wakePhrase) {
        mutableStateOf(settings.wakePhrase)
    }
    var statusNotice by remember { mutableStateOf<String?>(null) }

    val previewTts = remember { MitraTtsManager(context) }
    DisposableEffect(Unit) {
        onDispose { previewTts.shutdown() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MitraColors.Background)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MitraColors.TextPrimary
                )
            }
            Text(
                text = "Mitra Settings",
                color = MitraColors.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        statusNotice?.let { notice ->
            Text(
                text = notice,
                color = MitraColors.CyanSoft,
                fontSize = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MitraColors.CyanSoft.copy(alpha = 0.12f))
                    .padding(10.dp)
            )
        }

        // Section 1: AI Provider (Freefall-inspired Pick a Model)
        SectionCard(title = "AI Brain Provider") {
            Text(
                text = if (state.secureStorageAvailable) {
                    "API keys are encrypted with Android Keystore (never logged or backed up)."
                } else {
                    "Warning: Device Keystore unavailable. API keys are held in memory for this session only."
                },
                color = if (state.secureStorageAvailable) MitraColors.CyanSoft else MitraColors.Amber,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(6.dp))

            AiProviderType.entries.forEach { provider ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            val updated = settings.copy(
                                aiProvider = provider,
                                aiModel = provider.defaultModel,
                                aiEndpoint = provider.defaultEndpoint
                            )
                            modelDraft = provider.defaultModel
                            endpointDraft = provider.defaultEndpoint
                            apiKeyDraft = RuntimeState.getApiKey(provider)
                            onUpdateSettings(updated)
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = settings.aiProvider == provider,
                        onClick = null,
                        colors = RadioButtonDefaults.colors(selectedColor = MitraColors.Cyan)
                    )
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(provider.displayName, color = MitraColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(provider.description, color = MitraColors.TextSecondary, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                }
            }

            if (settings.aiProvider != AiProviderType.LOCAL_RULE_ENGINE) {
                Spacer(Modifier.height(8.dp))
                MitraTextField(
                    label = "Model ID",
                    value = modelDraft,
                    onValueChange = { modelDraft = it }
                )
                Spacer(Modifier.height(6.dp))
                MitraTextField(
                    label = "Endpoint URL",
                    value = endpointDraft,
                    onValueChange = { endpointDraft = it }
                )
                if (settings.aiProvider.requiresApiKey || settings.aiProvider == AiProviderType.OLLAMA_LOCAL) {
                    Spacer(Modifier.height(6.dp))
                    MitraTextField(
                        label = if (settings.aiProvider.requiresApiKey) "API Key (Encrypted)" else "Optional Bearer Token",
                        value = apiKeyDraft,
                        onValueChange = { apiKeyDraft = it },
                        isSecret = true
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onSaveApiKey(settings.aiProvider, apiKeyDraft)
                            onUpdateSettings(
                                settings.copy(
                                    aiModel = modelDraft.trim().ifEmpty { settings.aiProvider.defaultModel },
                                    aiEndpoint = endpointDraft.trim().ifEmpty { settings.aiProvider.defaultEndpoint }
                                )
                            )
                            statusNotice = "Saved ${settings.aiProvider.displayName} configuration."
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MitraColors.ElectricBlue)
                    ) {
                        Text("Save Provider")
                    }
                    OutlinedButton(onClick = {
                        apiKeyDraft = ""
                        onClearAllApiKeys()
                        statusNotice = "All stored API keys removed."
                    }) {
                        Text("Clear Keys", color = MitraColors.Danger)
                    }
                }
            }
        }

        // Section 2: Language & Wake Word
        SectionCard(title = "Language & Wake Word") {
            Text("Preferred Language", color = MitraColors.TextSecondary, fontSize = 12.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(SpokenLanguage.AUTO, SpokenLanguage.ENGLISH, SpokenLanguage.TELUGU).forEach { lang ->
                    val selected = settings.preferredLanguage == lang
                    OutlinedButton(
                        onClick = { onUpdateSettings(settings.copy(preferredLanguage = lang)) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected) MitraColors.Cyan.copy(alpha = 0.16f) else Color.Transparent,
                            contentColor = if (selected) MitraColors.Cyan else MitraColors.TextSecondary
                        )
                    ) {
                        Text(lang.nativeName, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            MitraTextField(
                label = "Wake Phrase",
                value = wakePhraseDraft,
                onValueChange = { wakePhraseDraft = it }
            )
            Spacer(Modifier.height(4.dp))
            OutlinedButton(onClick = {
                onUpdateSettings(settings.copy(wakePhrase = wakePhraseDraft.trim().ifEmpty { "Hey Mitra" }))
                statusNotice = "Wake phrase updated."
            }) {
                Text("Apply Wake Phrase", color = MitraColors.Cyan, fontSize = 12.sp)
            }

            Spacer(Modifier.height(8.dp))
            Text("Wake Detection Mode", color = MitraColors.TextSecondary, fontSize = 12.sp)
            WakeMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUpdateSettings(settings.copy(wakeMode = mode)) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = settings.wakeMode == mode,
                        onClick = null,
                        colors = RadioButtonDefaults.colors(selectedColor = MitraColors.Cyan)
                    )
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(mode.displayName, color = MitraColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(mode.description, color = MitraColors.TextSecondary, fontSize = 11.sp)
                    }
                }
            }

            if (settings.wakeMode == WakeMode.ENERGY_VAD) {
                Text(
                    text = "Local VAD Sensitivity: ${settings.vadThresholdDb.toInt()} dB",
                    color = MitraColors.TextSecondary,
                    fontSize = 12.sp
                )
                Slider(
                    value = settings.vadThresholdDb,
                    onValueChange = { onUpdateSettings(settings.copy(vadThresholdDb = it)) },
                    valueRange = -50f..-10f,
                    colors = SliderDefaults.colors(thumbColor = MitraColors.Cyan, activeTrackColor = MitraColors.Cyan)
                )
            }

            SettingToggleRow(
                title = "Prefer offline speech recognition",
                subtitle = "Uses Android on-device model when installed",
                checked = settings.preferOfflineRecognition,
                onCheckedChange = { onUpdateSettings(settings.copy(preferOfflineRecognition = it)) }
            )
            SettingToggleRow(
                title = "Continuous listening",
                subtitle = "Automatically return to wake-word mode after each command",
                checked = settings.continuousListening,
                onCheckedChange = { onUpdateSettings(settings.copy(continuousListening = it)) }
            )
        }

        // Section 3: Voice Output (TTS)
        SectionCard(title = "Voice Response (TTS)") {
            SettingToggleRow(
                title = "Speak responses aloud",
                subtitle = "Natural English and Telugu speech feedback",
                checked = settings.speakResponses,
                onCheckedChange = { onUpdateSettings(settings.copy(speakResponses = it)) }
            )
            SettingToggleRow(
                title = "Concise voice replies",
                subtitle = "Avoid reading long text unnecessarily",
                checked = settings.conciseResponses,
                onCheckedChange = { onUpdateSettings(settings.copy(conciseResponses = it)) }
            )
            Text(
                text = "Speech speed: ${String.format("%.2fx", settings.ttsSpeechRate)}",
                color = MitraColors.TextSecondary,
                fontSize = 12.sp
            )
            Slider(
                value = settings.ttsSpeechRate,
                onValueChange = { onUpdateSettings(settings.copy(ttsSpeechRate = it)) },
                valueRange = 0.7f..1.6f,
                colors = SliderDefaults.colors(thumbColor = MitraColors.Cyan, activeTrackColor = MitraColors.Cyan)
            )
            Text(
                text = "Voice pitch: ${String.format("%.2fx", settings.ttsPitch)}",
                color = MitraColors.TextSecondary,
                fontSize = 12.sp
            )
            Slider(
                value = settings.ttsPitch,
                onValueChange = { onUpdateSettings(settings.copy(ttsPitch = it)) },
                valueRange = 0.8f..1.4f,
                colors = SliderDefaults.colors(thumbColor = MitraColors.Cyan, activeTrackColor = MitraColors.Cyan)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    previewTts.speak(
                        "Hello, I am Mitra. Ready for your command.",
                        SpokenLanguage.ENGLISH,
                        settings
                    ) {}
                }) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = MitraColors.Cyan)
                    Text("Test EN", color = MitraColors.Cyan, fontSize = 12.sp)
                }
                OutlinedButton(onClick = {
                    previewTts.speak(
                        "నమస్కారం, నేను మిత్ర. మీ ఆదేశం కోసం సిద్ధంగా ఉన్నాను.",
                        SpokenLanguage.TELUGU,
                        settings
                    ) {}
                }) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = MitraColors.Cyan)
                    Text("Test తెలుగు", color = MitraColors.Cyan, fontSize = 12.sp)
                }
            }
        }

        // Section 4: Safety & Privacy (Freefall Stay in Control)
        SectionCard(title = "Safety & Privacy") {
            SettingToggleRow(
                title = "Dry-Run Mode (Recommended First)",
                subtitle = "Shows what Mitra would do without clicking, typing, or changing settings",
                checked = settings.dryRunMode,
                onCheckedChange = { onUpdateSettings(settings.copy(dryRunMode = it)) }
            )
            SettingToggleRow(
                title = "Confirm sensitive actions",
                subtitle = "Always ask before sending messages, calling, deleting, or tapping Send/Pay",
                checked = settings.requireConfirmationForSensitive,
                onCheckedChange = { onUpdateSettings(settings.copy(requireConfirmationForSensitive = it)) }
            )
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    onClearHistory()
                    statusNotice = "Local conversation history cleared."
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MitraColors.Danger)
            ) {
                Text("Clear Local Conversation History", fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MitraColors.Surface)
            .border(1.dp, MitraColors.SurfaceBorder, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Text(
            text = title.uppercase(),
            color = MitraColors.Cyan,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp
        )
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = MitraColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = MitraColors.TextSecondary, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = MitraColors.Cyan
            )
        )
    }
}

@Composable
private fun MitraTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    isSecret: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
        singleLine = true,
        visualTransformation = if (isSecret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        leadingIcon = if (isSecret) {
            { Icon(Icons.Rounded.Lock, contentDescription = null, tint = MitraColors.Cyan) }
        } else null,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MitraColors.Cyan,
            unfocusedBorderColor = MitraColors.SurfaceBorder,
            focusedLabelColor = MitraColors.Cyan,
            unfocusedLabelColor = MitraColors.TextSecondary,
            focusedTextColor = MitraColors.TextPrimary,
            unfocusedTextColor = MitraColors.TextPrimary
        )
    )
}
