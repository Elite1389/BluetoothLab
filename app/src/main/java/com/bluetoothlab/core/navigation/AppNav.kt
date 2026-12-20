package com.bluetoothlab.core.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.bluetoothlab.core.ui.LabColors as C
import com.bluetoothlab.presentation.LabViewModel
import com.bluetoothlab.presentation.dashboard.DashboardScreen
import com.bluetoothlab.presentation.device.DeviceScreen
import com.bluetoothlab.presentation.gatt.GattScreen
import com.bluetoothlab.presentation.monitor.MonitorScreen
import com.bluetoothlab.presentation.settings.SettingsScreen

class UiActions(
    val requestPermissions: () -> Unit,
    val enableBluetooth: () -> Unit,
    val openAppSettings: () -> Unit,
    val shareText: (String) -> Unit,
    val openLanguageSettings: () -> Unit,
)

enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Dashboard("dashboard", "Dashboard", Icons.Filled.Dashboard),
    Device("device", "Device", Icons.Filled.Tune),
    Gatt("gatt", "GATT Lab", Icons.Filled.Science),
    Monitor("monitor", "Monitor", Icons.Filled.MonitorHeart),
    Settings("settings", "Settings", Icons.Filled.Settings),
}

@Composable
fun AppRoot(vm: LabViewModel, actions: UiActions) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: Tab.Dashboard.route
    fun go(t: Tab) = nav.navigate(t.route) {
        popUpTo(Tab.Dashboard.route) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    Scaffold(
        containerColor = C.Bg,
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().background(C.Secondary).border(1.dp, C.Border).navigationBarsPadding().height(64.dp),
            ) {
                Tab.entries.forEach { t ->
                    val sel = route == t.route
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clickable { go(t) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.fillMaxWidth(0.5f).height(2.dp).background(if (sel) C.Cyan else androidx.compose.ui.graphics.Color.Transparent))
                        Spacer(Modifier.height(10.dp))
                        Icon(t.icon, t.label, tint = if (sel) C.Cyan else C.TextSecondary, modifier = Modifier.size(22.dp))
                        Text(t.label, color = if (sel) C.Cyan else C.TextSecondary, fontSize = 10.sp)
                    }
                }
            }
        },
    ) { pad ->
        NavHost(nav, Tab.Dashboard.route, Modifier.padding(pad)) {
            composable(Tab.Dashboard.route) { DashboardScreen(vm, actions) { go(Tab.Settings) } }
            composable(Tab.Device.route) { DeviceScreen(vm) }
            composable(Tab.Gatt.route) { GattScreen(vm) }
            composable(Tab.Monitor.route) { MonitorScreen(vm, actions) }
            composable(Tab.Settings.route) { SettingsScreen(vm, actions) }
        }
    }
}
