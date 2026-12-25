package com.shortsguard.app.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shortsguard.app.data.GuardStore
import com.shortsguard.app.notify.Notifier
import com.shortsguard.app.service.ShortsGuardService
import com.shortsguard.app.ui.theme.ShortsGuardTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifier.ensureChannels(this)
        setContent {
            ShortsGuardTheme {
                AppRoot()
            }
        }
    }
}

// ---------- setup state ----------

data class SetupState(
    val accessibility: Boolean,
    val notifications: Boolean,
    val battery: Boolean,
) {
    val complete: Boolean get() = accessibility && notifications && battery
    val doneCount: Int get() = listOf(accessibility, notifications, battery).count { it }
}

data class SetupActions(
    val accessibility: () -> Unit,
    val appInfo: () -> Unit,
    val notifications: () -> Unit,
    val battery: () -> Unit,
)

fun readSetup(ctx: Context): SetupState =
    SetupState(
        accessibility = isAccessibilityOn(ctx),
        notifications = notificationsGranted(ctx),
        battery = batteryUnrestricted(ctx),
    )

fun isAccessibilityOn(ctx: Context): Boolean {
    val enabled = Settings.Secure.getString(
        ctx.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ) ?: return false
    val cn = ComponentName(ctx, ShortsGuardService::class.java)
    val long = cn.flattenToString()
    val short = cn.flattenToShortString()
    return enabled.split(':').any { it.equals(long, ignoreCase = true) || it.equals(short, ignoreCase = true) }
}

fun notificationsGranted(ctx: Context): Boolean {
    if (Build.VERSION.SDK_INT < 33) return true
    return ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
}

fun batteryUnrestricted(ctx: Context): Boolean {
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(ctx.packageName)
}

private fun Context.launch(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Throwable) {
        // Some phones lack a particular settings screen; fall back to the general one.
        try {
            startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Throwable) {
        }
    }
}

// ---------- root ----------

@Composable
fun AppRoot() {
    val ctx = LocalContext.current
    val store = remember { GuardStore.get(ctx) }

    val ticker = remember {
        flow {
            while (true) {
                emit(store.snapshot())
                delay(1000L)
            }
        }
    }
    val snap by ticker.collectAsStateWithLifecycle(initialValue = store.snapshot())

    var setup by remember { mutableStateOf(readSetup(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { setup = readSetup(ctx) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { setup = readSetup(ctx) }

    val actions = SetupActions(
        accessibility = { ctx.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
        appInfo = {
            ctx.launch(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", ctx.packageName, null))
            )
        },
        notifications = {
            if (Build.VERSION.SDK_INT >= 33) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                ctx.launch(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                )
            }
        },
        battery = {
            // Small system dialog: "Allow ShortsGuard to always run in the background?"
            ctx.launch(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    .setData(Uri.parse("package:${ctx.packageName}"))
            )
        },
    )

    var tab by rememberSaveable { mutableIntStateOf(0) }
    val items = listOf(
        "Today" to Icons.Rounded.Today,
        "Apps" to Icons.Rounded.Apps,
        "Settings" to Icons.Rounded.Settings,
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                items.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = { Icon(item.second, contentDescription = item.first) },
                        label = { Text(item.first) },
                    )
                }
            }
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (tab) {
            0 -> TodayScreen(snap, setup, actions, modifier)
            1 -> AppsScreen(modifier)
            else -> SettingsScreen(snap, modifier)
        }
    }
}
