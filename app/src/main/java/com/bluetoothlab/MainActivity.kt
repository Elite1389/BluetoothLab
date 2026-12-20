package com.bluetoothlab

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.bluetoothlab.core.navigation.AppRoot
import com.bluetoothlab.core.navigation.UiActions
import com.bluetoothlab.core.ui.LabTheme
import com.bluetoothlab.domain.model.Severity
import com.bluetoothlab.presentation.LabViewModel

class MainActivity : ComponentActivity() {
    private val container get() = (application as LabApp).container
    private val vm: LabViewModel by viewModels { LabViewModel.Factory(container) }

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // "Don't ask again" shows up as: still missing and no rationale to show.
        val permanent = container.permissions.missingNow().any { !shouldShowRequestPermissionRationale(it) }
        vm.onPermissionResult(permanent)
    }

    private val enableBluetoothLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode != RESULT_OK) container.logger.log("BLUETOOTH", "USER DECLINED TO ENABLE BLUETOOTH", Severity.WARNING)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val actions = UiActions(
            requestPermissions = {
                val req = container.permissions.required
                if (req.isNotEmpty()) permissionLauncher.launch(req)
            },
            enableBluetooth = {
                if (container.permissions.missingNow().isNotEmpty()) permissionLauncher.launch(container.permissions.required)
                else enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            },
            openAppSettings = {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            },
            shareText = { text ->
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Bluetooth Lab event log")
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                startActivity(Intent.createChooser(send, "Export log"))
            },
            openLanguageSettings = {
                val i = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                    Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", packageName, null))
                else Intent(Settings.ACTION_LOCALE_SETTINGS)
                runCatching { startActivity(i) }
            },
        )
        setContent {
            LabTheme {
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshPermissions() }
                AppRoot(vm, actions)
            }
        }
    }
}
