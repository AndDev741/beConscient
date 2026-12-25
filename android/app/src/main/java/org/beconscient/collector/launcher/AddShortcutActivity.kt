package org.beconscient.collector.launcher

import android.content.pm.LauncherApps
import android.content.pm.LauncherApps.PinItemRequest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import org.beconscient.collector.AppGraph

/**
 * Answers "Add to home screen" from other apps. Browsers install web apps this
 * way, and Android offers it only when the default home app has this screen.
 */
class AddShortcutActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val request = runCatching { getSystemService(LauncherApps::class.java).getPinItemRequest(intent) }.getOrNull()
        val shortcut = request?.takeIf { it.isValid && it.requestType == PinItemRequest.REQUEST_TYPE_SHORTCUT }?.shortcutInfo
        if (shortcut == null) {
            finish()
            return
        }
        val app = InstalledApps.fromShortcut(shortcut)
        val from = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(app.packageName, 0)).toString()
        }.getOrDefault(app.packageName)
        setContent {
            LauncherTheme {
                AlertDialog(
                    onDismissRequest = ::finish,
                    title = { Text("Add ${app.label}?") },
                    text = { Text("From $from. It goes on your home screen and in all apps.") },
                    confirmButton = {
                        TextButton(onClick = {
                            if (runCatching { request.accept() }.getOrDefault(false)) {
                                AppGraph.get(this).launcher.pin(app.id)
                            }
                            finish()
                        }) { Text("Add") }
                    },
                    dismissButton = { TextButton(onClick = ::finish) { Text("Cancel") } },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        }
    }
}
