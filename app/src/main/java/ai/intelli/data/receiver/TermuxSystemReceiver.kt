package ai.intelli.data.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import ai.intelli.data.local.TermuxStorageSetupManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ai.intelli.i18n.L

open class TermuxSystemReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return

        when {
            action.endsWith(".app.request_storage_permissions") || action == "ai.intelli.app.request_storage_permissions" -> {
                handleStorageSetup(context)
            }
            action.endsWith(".app.reload_style") || action == "ai.intelli.app.reload_style" -> {
                val reloadTarget = intent.getStringExtra(action) ?: intent.getStringExtra("ai.intelli.app.reload_style")
                if (reloadTarget == "storage") {
                    handleStorageSetup(context)
                } else {
                    val pending = goAsync()
                    CoroutineScope(Dispatchers.Main.immediate).launch {
                        try {
                            val result = ai.intelli.theme.ThemeTerminal.reloadStyle(context)
                            Toast.makeText(
                                context,
                                if (result.fontInvalid) L.receiver.termuxSystemReceiver.invalidFontFallback
                                else L.receiver.termuxSystemReceiver.terminalStyleReloaded,
                                Toast.LENGTH_SHORT
                            ).show()
                        } finally {
                            pending.finish()
                        }
                    }
                }
            }
        }
    }

    private fun handleStorageSetup(context: Context) {
        if (TermuxStorageSetupManager.hasStoragePermission(context)) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val success = TermuxStorageSetupManager.setupStorageSymlinks(context)
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            context,
                            if (success) L.receiver.termuxSystemReceiver.storageSymlinksSetupInStorage else L.receiver.termuxSystemReceiver.failedSettingUpStorageSymlinks,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } finally {
                    pending.finish()
                }
            }
        } else {
            TermuxStorageSetupManager.requestStoragePermission(context)
        }
    }
}
