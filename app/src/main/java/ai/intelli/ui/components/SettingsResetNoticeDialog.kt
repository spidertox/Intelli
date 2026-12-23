package ai.intelli.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import ai.intelli.theme.ClaudeTerracotta
import ai.intelli.i18n.L

/**
 * Shown once after the settings file was found damaged and rebuilt
 * ([ai.intelli.data.preferences.AuthPreferences.rebuildSettings]): what happened, what came back, what to check.
 */
@Composable
fun SettingsResetNoticeDialog(onDismiss: () -> Unit) {
    AlertDialog(
        // shown once: only OK (or Back) closes it, a stray tap outside must not hide it for good
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(dismissOnClickOutside = false),
        title = { Text(L.components.settingsResetNotice.settingsWereReset) },
        text = { Text(L.components.settingsResetNotice.intellisSettingsFileOnThisPhone) },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = ClaudeTerracotta)) {
                Text(L.common.ok, fontWeight = FontWeight.Bold)
            }
        }
    )
}
