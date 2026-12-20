package com.bluetoothlab.presentation.settings

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bluetoothlab.core.navigation.UiActions
import com.bluetoothlab.core.ui.*
import com.bluetoothlab.core.ui.LabColors as C
import com.bluetoothlab.presentation.LabViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: LabViewModel, actions: UiActions) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val missing by vm.missingPermissions.collectAsStateWithLifecycle()
    val denied by vm.permanentlyDenied.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?" }

    ScreenColumn {
        ScreenTitle("SETTINGS", "APPLICATION PREFERENCES")

        LabCard {
            SectionLabel("GENERAL")
            InfoRow("Application theme", "Dark technical", mono = false)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Language", color = C.TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                GhostButton("SYSTEM LANGUAGE SETTINGS", actions.openLanguageSettings)
            }
            Toggle("Haptic feedback", s.haptics) { v -> vm.updateSettings { it.copy(haptics = v) } }
            Toggle("Animations", s.animations) { v -> vm.updateSettings { it.copy(animations = v) } }
        }

        LabCard {
            SectionLabel("BLUETOOTH")
            Toggle("Clean up automatically when the app closes", s.autoCleanup) { v -> vm.updateSettings { it.copy(autoCleanup = v) } }
            Text("Advertising timeout", color = C.TextSecondary, fontSize = 12.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Off", 60 to "1 min", 300 to "5 min", 900 to "15 min").forEach { (sec, label) ->
                    LabChip(label, s.advTimeoutSec == sec, { vm.updateSettings { it.copy(advTimeoutSec = sec) } })
                }
            }
            Text("Maximum simultaneous clients (extra connections are cancelled)", color = C.TextSecondary, fontSize = 12.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..4).forEach { n -> LabChip(n.toString(), s.maxClients == n, { vm.updateSettings { it.copy(maxClients = n) } }) }
            }
            Text("The GATT server is always closed when advertising stops.", color = C.TextSecondary, fontSize = 11.sp)
            SectionLabel("PERMISSION STATUS")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                listOf("BLUETOOTH_CONNECT", "BLUETOOTH_ADVERTISE").forEach { p ->
                    val ok = "android.permission.$p" !in missing
                    InfoRow(p, if (ok) "GRANTED" else "MISSING", valueColor = if (ok) C.Success else C.Warning)
                }
                if (missing.isNotEmpty()) GhostButton(if (denied) "OPEN APP SETTINGS" else "GRANT PERMISSIONS",
                    if (denied) actions.openAppSettings else actions.requestPermissions)
            } else Text("Legacy Bluetooth permissions are granted at install time on this Android version.", color = C.TextSecondary, fontSize = 12.sp)
        }

        LabCard {
            SectionLabel("ABOUT")
            InfoRow("Application version", version)
            InfoRow("Developer", "Bluetooth Lab project", mono = false)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton("OPEN-SOURCE LICENSES", { dialog = "licenses" })
                GhostButton("PRIVACY POLICY", { dialog = "privacy" })
            }
        }
    }

    dialog?.let { d ->
        AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = C.Card,
            title = { Text(if (d == "licenses") "Open-source licenses" else "Privacy policy", color = C.TextPrimary) },
            text = {
                Text(
                    if (d == "licenses")
                        "AndroidX (Core, Activity, Lifecycle, Navigation), Jetpack Compose and Material Icons, Kotlin and kotlinx.coroutines are licensed under the Apache License 2.0."
                    else
                        "Bluetooth Lab collects no personal data, has no network access and contains no analytics. Configuration is stored only on this device. " +
                            "While a client is connected its Bluetooth address and name are shown on screen and in the local event log; exported logs are shared only through the Android share sheet you choose.",
                    color = C.TextSecondary, fontSize = 13.sp,
                )
            },
            confirmButton = { TextButton({ dialog = null }) { Text("Close", color = C.Cyan) } },
        )
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = C.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(checked, onChange, colors = SwitchDefaults.colors(
            checkedThumbColor = C.Bg, checkedTrackColor = C.Cyan, uncheckedThumbColor = C.TextSecondary, uncheckedTrackColor = C.Elevated))
    }
}
