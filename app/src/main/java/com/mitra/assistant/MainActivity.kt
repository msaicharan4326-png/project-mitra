package com.mitra.assistant

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.mitra.assistant.data.RuntimeState
import com.mitra.assistant.data.SpokenLanguage
import com.mitra.assistant.ui.screens.HomeScreen
import com.mitra.assistant.ui.screens.PermissionsScreen
import com.mitra.assistant.ui.screens.SettingsScreen
import com.mitra.assistant.ui.theme.ProjectMitraTheme
import com.mitra.assistant.voice.MitraForegroundService

class MainActivity : ComponentActivity() {

    private var startAfterMicGrant = false

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        RuntimeState.refreshPermissions(this)
        if (granted && startAfterMicGrant) {
            startAfterMicGrant = false
            requestNotificationsIfNeededAndStart()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        RuntimeState.refreshPermissions(this)
        if (startAfterMicGrant) {
            startAfterMicGrant = false
            MitraForegroundService.start(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RuntimeState.init(this)
        handleShortcutIntent(intent)

        setContent {
            ProjectMitraTheme {
                val navController = rememberNavController()
                val state by RuntimeState.uiState.collectAsState()

                NavHost(navController = navController, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            state = state,
                            onTogglePower = {
                                if (state.isRunning) {
                                    MitraForegroundService.stop(this@MainActivity)
                                } else {
                                    ensureMicAndStart()
                                }
                            },
                            onEmergencyStop = {
                                MitraForegroundService.stop(this@MainActivity)
                            },
                            onDirectListen = {
                                if (state.isRunning) {
                                    MitraForegroundService.triggerDirectCommand(this@MainActivity)
                                } else {
                                    ensureMicAndStart()
                                }
                            },
                            onCycleLanguage = {
                                val next = when (state.settings.preferredLanguage) {
                                    SpokenLanguage.AUTO -> SpokenLanguage.ENGLISH
                                    SpokenLanguage.ENGLISH -> SpokenLanguage.TELUGU
                                    SpokenLanguage.TELUGU -> SpokenLanguage.AUTO
                                    SpokenLanguage.MIXED -> SpokenLanguage.AUTO
                                }
                                RuntimeState.updateSettings(state.settings.copy(preferredLanguage = next))
                                MitraForegroundService.notifySettingsChanged(this@MainActivity)
                            },
                            onToggleDryRun = {
                                RuntimeState.updateSettings(
                                    state.settings.copy(dryRunMode = !state.settings.dryRunMode)
                                )
                                MitraForegroundService.notifySettingsChanged(this@MainActivity)
                            },
                            onSendTextCommand = { text ->
                                MitraForegroundService.submitTextCommand(this@MainActivity, text)
                            },
                            onConfirmAction = { approved ->
                                MitraForegroundService.confirmPending(this@MainActivity, approved)
                            },
                            onClearHistory = { RuntimeState.clearHistory() },
                            onOpenSettings = { navController.navigate("settings") },
                            onOpenPermissions = { navController.navigate("permissions") }
                        )
                    }

                    composable("settings") {
                        SettingsScreen(
                            state = state,
                            onUpdateSettings = { updated ->
                                RuntimeState.updateSettings(updated)
                                MitraForegroundService.notifySettingsChanged(this@MainActivity)
                            },
                            onSaveApiKey = { provider, key ->
                                RuntimeState.saveApiKey(provider, key)
                            },
                            onClearAllApiKeys = {
                                RuntimeState.clearAllApiKeys()
                            },
                            onClearHistory = {
                                RuntimeState.clearHistory()
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable("permissions") {
                        PermissionsScreen(
                            state = state,
                            onRequestMicrophone = {
                                startAfterMicGrant = false
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onRequestNotifications = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    startAfterMicGrant = false
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onRefresh = { RuntimeState.refreshPermissions(this@MainActivity) },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        RuntimeState.refreshPermissions(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShortcutIntent(intent)
    }

    private fun handleShortcutIntent(intent: Intent?) {
        // Security invariant: never auto-start the microphone from an external Intent.
        // Only explicit user taps inside Mitra or the system Quick Settings tile start listening.
        if (intent?.action == ACTION_STOP_MITRA) {
            MitraForegroundService.stop(this)
        }
    }

    private fun ensureMicAndStart() {
        RuntimeState.refreshPermissions(this)
        val perms = RuntimeState.uiState.value.permissions
        if (!perms.microphoneGranted) {
            startAfterMicGrant = true
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        requestNotificationsIfNeededAndStart()
    }

    private fun requestNotificationsIfNeededAndStart() {
        val perms = RuntimeState.uiState.value.permissions
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !perms.notificationsGranted) {
            startAfterMicGrant = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        MitraForegroundService.start(this)
    }

    companion object {
        const val ACTION_STOP_MITRA = "com.mitra.assistant.ACTION_STOP_MITRA"
    }
}
