package com.mitra.assistant.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mitra.assistant.data.MitraUiState
import com.mitra.assistant.ui.theme.MitraColors

/**
 * Freefall-inspired guided permission setup screen walking the user through
 * each Android permission clearly and opening the exact Settings page.
 */
@Composable
fun PermissionsScreen(
    state: MitraUiState,
    onRequestMicrophone: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val perms = state.permissions

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MitraColors.Background)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MitraColors.TextPrimary
                )
            }
            Text(
                text = "Permissions & Setup",
                color = MitraColors.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onRefresh) {
                Text("Refresh", fontSize = 12.sp, color = MitraColors.Cyan)
            }
        }

        Text(
            text = "Mitra only uses each permission while active and strictly respects Android security. " +
                "No audio is secretly recorded or uploaded.",
            color = MitraColors.TextSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )

        PermissionStepCard(
            step = "1. Microphone Access (Required)",
            description = "Allows Mitra to hear 'Hey Mitra' and your voice commands only when you turn Mitra ON.",
            granted = perms.microphoneGranted,
            actionLabel = if (perms.microphoneGranted) "Granted" else "Grant Mic",
            onAction = onRequestMicrophone
        )

        PermissionStepCard(
            step = "2. Persistent Notification (Required on Android 13+)",
            description = "Displays a visible listening indicator and instant STOP button whenever the mic is active.",
            granted = perms.notificationsGranted,
            actionLabel = if (perms.notificationsGranted) "Granted" else "Allow Notifications",
            onAction = onRequestNotifications
        )

        PermissionStepCard(
            step = "3. Accessibility Screen Control (Recommended)",
            description = "Enables scrolling, tapping visible buttons, navigating back, entering text, and system screenshots. " +
                "Never bypasses lock screens, passwords, or payments.",
            granted = perms.accessibilityEnabled,
            actionLabel = if (perms.accessibilityEnabled) "Enabled" else "Open Accessibility",
            onAction = {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        )

        PermissionStepCard(
            step = "4. Background Battery Reliability (Optional)",
            description = "Prevents Android from pausing the foreground listening service while Mitra is turned ON.",
            granted = perms.batteryOptimizationIgnored,
            actionLabel = if (perms.batteryOptimizationIgnored) "Unrestricted" else "Battery Settings",
            onAction = {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        )

        // Security note about removed permissions
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MitraColors.Surface)
                .border(1.dp, MitraColors.Success.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text(
                text = "Least-Privilege Security Hardening",
                color = MitraColors.Success,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Mitra does NOT request WRITE_SETTINGS, WAKE_LOCK, ACCESS_NETWORK_STATE, Contacts, SMS, Call Log, Storage, or Location permissions. Brightness commands safely open Android Display Settings instead.",
                color = MitraColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }

        // Diagnostics Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MitraColors.Surface)
                .border(1.dp, MitraColors.SurfaceBorder, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text(
                text = "On-Device Speech Recognition",
                color = MitraColors.Cyan,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (perms.onDeviceRecognizerAvailable) {
                    "Supported on this device! Download English (India) and Telugu offline packs in Android Settings -> System -> Languages -> On-device speech recognition for 100% offline wake-word."
                } else {
                    "Device uses standard Android SpeechRecognizer (EXTRA_PREFER_OFFLINE enabled). Download offline packs inside Google App -> Settings -> Voice -> Offline speech recognition."
                },
                color = MitraColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun PermissionStepCard(
    step: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MitraColors.Surface)
            .border(
                1.dp,
                if (granted) MitraColors.Success.copy(alpha = 0.45f) else MitraColors.SurfaceBorder,
                RoundedCornerShape(14.dp)
            )
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (granted) MitraColors.Success else MitraColors.Amber
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = step,
                color = MitraColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            color = MitraColors.TextSecondary,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onAction,
            enabled = !granted || step.contains("Accessibility") || step.contains("Battery"),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (granted) MitraColors.SurfaceElevated else MitraColors.ElectricBlue,
                contentColor = if (granted) MitraColors.Success else Color.White
            )
        ) {
            Text(actionLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
