package com.obey.spike

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** One installed, launchable app. */
data class LaunchableApp(val label: String, val packageName: String)

class SpikeActivity : ComponentActivity() {

    /** Bumped on every resume so permission state is re-read after visiting Settings. */
    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SpikeScreen(resumeTick = resumeTick)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick += 1
    }
}

@Composable
private fun SpikeScreen(resumeTick: Int) {
    val context = LocalContext.current

    // resumeTick is read here purely so returning from Settings recomputes these.
    val hasUsageAccess = remember(resumeTick) { context.hasUsageAccess() }
    val hasOverlay = remember(resumeTick) { Settings.canDrawOverlays(context) }

    val foregroundPackage by SpikeState.foregroundPackage.collectAsState()
    val targetPackage by SpikeState.targetPackage.collectAsState()
    val serviceRunning by SpikeState.serviceRunning.collectAsState()
    val pollCount by SpikeState.pollCount.collectAsState()

    var showPicker by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* The service still runs if denied; only the notification is hidden. */ }

    if (showPicker) {
        AppPickerDialog(
            onPick = {
                SpikeState.targetPackage.value = it.packageName
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Obey — API spike", style = MaterialTheme.typography.headlineSmall)

        // ---- 1. Usage access -------------------------------------------------
        StepCard(
            title = "1. Usage access",
            granted = hasUsageAccess,
            buttonLabel = "Open usage access settings",
            onClick = {
                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            },
        )

        // ---- 2. Overlay ------------------------------------------------------
        StepCard(
            title = "2. Draw over other apps",
            granted = hasOverlay,
            buttonLabel = "Open overlay settings",
            onClick = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}"),
                    ),
                )
            },
        )

        // ---- 3. Notifications (API 33+) --------------------------------------
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Button(
                onClick = {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("3. Allow notification (for the service)") }
        }

        // ---- 4. Target app ---------------------------------------------------
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("4. Target app", fontWeight = FontWeight.Bold)
                Text(
                    text = targetPackage ?: "none picked yet",
                    fontFamily = FontFamily.Monospace,
                )
                Button(onClick = { showPicker = true }) { Text("Pick target app") }
            }
        }

        // ---- 5. Service ------------------------------------------------------
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("5. Monitor service", fontWeight = FontWeight.Bold)
                Text("Running: $serviceRunning    Polls: $pollCount")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = hasUsageAccess,
                        onClick = {
                            val intent = Intent(context, ForegroundAppMonitorService::class.java)
                            context.startForegroundService(intent)
                        },
                    ) { Text("Start") }

                    TextButton(onClick = {
                        context.stopService(
                            Intent(context, ForegroundAppMonitorService::class.java),
                        )
                    }) { Text("Stop") }
                }
                if (!hasUsageAccess) {
                    Text(
                        "Grant usage access first.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        // ---- 6. Live readout -------------------------------------------------
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("6. Foreground app (updates every 2s)", fontWeight = FontWeight.Bold)
                Text(
                    text = foregroundPackage ?: "—",
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "Leave this screen and open the target app to trigger the overlay.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun StepCard(
    title: String,
    granted: Boolean,
    buttonLabel: String,
    onClick: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(if (granted) "GRANTED" else "DENIED")
            }
            if (!granted) {
                Button(onClick = onClick) { Text(buttonLabel) }
            }
        }
    }
}

@Composable
private fun AppPickerDialog(
    onPick: (LaunchableApp) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val apps = remember { context.launchableApps() }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Pick target app", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
        LazyColumn {
            items(apps) { app ->
                TextButton(
                    onClick = { onPick(app) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        Text(app.label)
                        Text(
                            app.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Usage access can't be checked with checkSelfPermission -- it's an app-op, not a
 * normal permission. This is the documented way to read it.
 */
private fun Context.hasUsageAccess(): Boolean {
    val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            packageName,
        )
    } else {
        @Suppress("DEPRECATION")
        appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            packageName,
        )
    }
    return mode == AppOpsManager.MODE_ALLOWED
}

/** Launchable apps, visible thanks to the <queries> block in the manifest. */
private fun Context.launchableApps(): List<LaunchableApp> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    // The ResolveInfoFlags overload is API 33+; this int overload works from 26.
    @Suppress("DEPRECATION")
    return packageManager.queryIntentActivities(intent, 0)
        .map {
            LaunchableApp(
                label = it.loadLabel(packageManager).toString(),
                packageName = it.activityInfo.packageName,
            )
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
}
