package com.kuttybot.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.kuttybot.app.R

/** Permission groups, asked only when a feature needs them (never all at launch). */
object Perms {
    val ble: Array<String> =
        if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    val mic = arrayOf(Manifest.permission.RECORD_AUDIO)
    val cam = arrayOf(Manifest.permission.CAMERA)
    val notif: Array<String> = if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()

    fun granted(ctx: Context, perms: Array<String>) = perms.all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }
}

/** Runs [run]'s action once the permissions are granted (asks if needed). */
class PermissionRunner internal constructor(
    private val ctx: Context,
    private val ask: (Array<String>, (Boolean) -> Unit) -> Unit
) {
    fun run(perms: Array<String>, onDenied: (() -> Unit)? = null, onGranted: () -> Unit) {
        if (perms.isEmpty() || Perms.granted(ctx, perms)) { onGranted(); return }
        ask(perms) { ok ->
            if (ok) onGranted()
            else if (onDenied != null) onDenied()
            else Toast.makeText(ctx, R.string.perm_denied, Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
fun rememberPermissionRunner(): PermissionRunner {
    val ctx = LocalContext.current
    val pending = remember { arrayOfNulls<(Boolean) -> Unit>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val cb = pending[0]; pending[0] = null
        cb?.invoke(res.isNotEmpty() && res.values.all { it })
    }
    return remember(launcher) {
        PermissionRunner(ctx) { perms, cb -> pending[0] = cb; launcher.launch(perms) }
    }
}
