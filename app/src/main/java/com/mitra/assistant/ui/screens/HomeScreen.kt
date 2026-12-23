package com.mitra.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mitra.assistant.data.ConversationEntry
import com.mitra.assistant.data.MessageRole
import com.mitra.assistant.data.MitraUiState
import com.mitra.assistant.data.SpokenLanguage
import com.mitra.assistant.ui.components.AudioWaveformBar
import com.mitra.assistant.ui.components.JarvisVisualizer
import com.mitra.assistant.ui.components.SafetyConfirmationDialog
import com.mitra.assistant.ui.components.StatusBadge
import com.mitra.assistant.ui.theme.MitraColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    state: MitraUiState,
    onTogglePower: () -> Unit,
    onEmergencyStop: () -> Unit,
    onDirectListen: () -> Unit,
    onCycleLanguage: () -> Unit,
    onToggleDryRun: () -> Unit,
    onSendTextCommand: (String) -> Unit,
    onConfirmAction: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPermissions: () -> Unit
) {
    var typedCommand by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(state.history.size) {
        if (state.history.isNotEmpty()) {
            listState.animateScrollToItem(state.history.lastIndex)
        }
    }

    state.pendingConfirmation?.let { pending ->
        SafetyConfirmationDialog(
            confirmation = pending,
            onApprove = { onConfirmAction(true) },
            onDeny = { onConfirmAction(false) }
        )
    }

    val missingCorePerm = !state.permissions.microphoneGranted || !state.permissions.accessibilityEnabled

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MitraColors.Background)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // Header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "MITRA",
                    color = MitraColors.Cyan,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 4.sp
                )
                Text(
                    text = state.settings.aiProvider.displayName,
                    color = MitraColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row {
                IconButton(onClick = onOpenPermissions) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = "Permissions and Privacy",
                        tint = if (missingCorePerm) MitraColors.Amber else MitraColors.CyanSoft
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = MitraColors.TextPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Status indicator badges
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            StatusBadge(
                label = if (state.micActive) "MIC LIVE" else "MIC OFF",
                dotColor = if (state.micActive) MitraColors.Danger else MitraColors.TextSecondary,
                isActive = state.micActive
            )
            StatusBadge(
                label = when (state.settings.preferredLanguage) {
                    SpokenLanguage.AUTO -> "EN + TE"
                    SpokenLanguage.TELUGU -> "తెలుగు"
                    SpokenLanguage.ENGLISH -> "ENGLISH"
                    SpokenLanguage.MIXED -> "MIXED"
                },
                dotColor = MitraColors.Cyan,
                isActive = true,
                onClick = onCycleLanguage
            )
            StatusBadge(
                label = if (state.settings.dryRunMode) "DRY-RUN" else "LIVE ACT",
                dotColor = if (state.settings.dryRunMode) MitraColors.Amber else MitraColors.Success,
                isActive = state.settings.dryRunMode,
                onClick = onToggleDryRun
            )
        }

        // Visualizer + Central ON/OFF
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            JarvisVisualizer(
                phase = state.phase,
                audioLevel = state.audioLevel,
                isRunning = state.isRunning,
                onTogglePower = onTogglePower
            )
        }

        // Live status + partial transcript
        Text(
            text = state.statusText,
            color = if (state.lastError != null) MitraColors.Danger else MitraColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        if (state.partialTranscript.isNotBlank()) {
            Text(
                text = "\"${state.partialTranscript}\"",
                color = MitraColors.Cyan,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        AudioWaveformBar(
            audioLevel = state.audioLevel,
            isActive = state.micActive,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Direct Speak + Immediate Emergency Stop controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDirectListen,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MitraColors.Cyan)
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Speak Now", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onEmergencyStop,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.isRunning) MitraColors.Danger else MitraColors.SurfaceElevated,
                    contentColor = if (state.isRunning) Color.White else MitraColors.TextSecondary
                )
            ) {
                Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("STOP", fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Conversation History Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "ACTIVITY LOG",
                color = MitraColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp
            )
            if (state.history.isNotEmpty()) {
                IconButton(
                    onClick = onClearHistory,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Clear history",
                        tint = MitraColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Scrollable conversation history
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 6.dp)
        ) {
            if (state.history.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MitraColors.Surface)
                            .border(1.dp, MitraColors.SurfaceBorder, RoundedCornerShape(14.dp))
                            .padding(14.dp)
                    ) {
                        Text(
                            text = "Try saying \"Hey Mitra\" or typing below:",
                            color = MitraColors.Cyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "• \"Open YouTube\"  /  \"YouTube ఓపెన్ చెయ్\"\n" +
                                "• \"Increase volume\"  /  \"Volume పెంచు\"\n" +
                                "• \"Scroll down\"  /  \"కిందికి స్క్రోల్ చెయ్\"\n" +
                                "• \"Search Google for AI\"  /  \"Google లో AI గురించి సెర్చ్ చెయ్\"",
                            color = MitraColors.TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 19.sp
                        )
                    }
                }
            } else {
                items(state.history, key = { it.id }) { entry ->
                    ConversationBubble(entry)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Text command input (works even when microphone is OFF!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = typedCommand,
                onValueChange = { typedCommand = it },
                placeholder = {
                    Text(
                        "Type EN / తెలుగు command…",
                        fontSize = 13.sp,
                        color = MitraColors.TextSecondary
                    )
                },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MitraColors.Cyan,
                    unfocusedBorderColor = MitraColors.SurfaceBorder,
                    focusedContainerColor = MitraColors.Surface,
                    unfocusedContainerColor = MitraColors.Surface,
                    focusedTextColor = MitraColors.TextPrimary,
                    unfocusedTextColor = MitraColors.TextPrimary
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (typedCommand.isNotBlank()) {
                        onSendTextCommand(typedCommand.trim())
                        typedCommand = ""
                    }
                })
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = {
                    if (typedCommand.isNotBlank()) {
                        onSendTextCommand(typedCommand.trim())
                        typedCommand = ""
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MitraColors.ElectricBlue)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Send command",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun ConversationBubble(entry: ConversationEntry) {
    val isUser = entry.role == MessageRole.USER
    val timeStr = remember(entry.timestampMs) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(entry.timestampMs))
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Column(
            modifier = Modifier
                .clip(
                    RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isUser) 14.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 14.dp
                    )
                )
                .background(
                    when {
                        entry.isError -> MitraColors.Danger.copy(alpha = 0.16f)
                        isUser -> MitraColors.ElectricBlue.copy(alpha = 0.24f)
                        else -> MitraColors.SurfaceElevated
                    }
                )
                .border(
                    width = 1.dp,
                    color = when {
                        entry.isError -> MitraColors.Danger.copy(alpha = 0.55f)
                        entry.isDryRun -> MitraColors.Amber.copy(alpha = 0.55f)
                        isUser -> MitraColors.ElectricBlue.copy(alpha = 0.5f)
                        else -> MitraColors.SurfaceBorder
                    },
                    shape = RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isUser) 14.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 14.dp
                    )
                )
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Text(
                text = entry.text,
                color = MitraColors.TextPrimary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
            Spacer(Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${entry.language.nativeName} • $timeStr",
                    color = MitraColors.TextSecondary,
                    fontSize = 10.sp
                )
                if (!entry.actionSummary.isNullOrBlank()) {
                    Text(
                        text = entry.actionSummary,
                        color = if (entry.isDryRun) MitraColors.Amber else MitraColors.CyanSoft,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
