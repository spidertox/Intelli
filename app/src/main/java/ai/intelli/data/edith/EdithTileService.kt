package ai.intelli.data.edith

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import ai.intelli.MainActivity
import ai.intelli.i18n.L

/**
 * The "Edith" Quick Settings tile: one tap talks to Edith from anywhere. While hands-free mode runs it starts
 * listening right away; while Intelli runs in the background it listens without opening the app
 * ([EdithTalkActivity]); otherwise it opens the app and starts listening there. On the lock screen the phone is
 * unlocked first.
 */
class EdithTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        EdithPreferences.init(this)
        qsTile?.apply {
            state = if (EdithPreferences.enabled.value) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = "Edith"
            if (Build.VERSION.SDK_INT >= 29) subtitle = if (EdithPreferences.handsFree.value) L.edith.tileService.handsFree else if (EdithPreferences.enabled.value) L.edith.tileService.tapToTalk else L.edith.tileService.off
            updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        EdithPreferences.init(this)
        if (EdithController.isAttached && EdithPreferences.enabled.value && EdithPreferences.handsFree.value) {
            val talk = { runCatching { startService(Intent(this, EdithService::class.java).setAction(EdithService.ACTION_TALK)) }; Unit }
            // from the lock screen only after unlocking: whoever holds a locked phone must not talk to Edith
            if (isLocked) unlockAndRun { talk() } else talk()
            return
        }
        if (EdithController.isAttached && EdithPreferences.enabled.value && EdithPreferences.voiceAssistant.value) {
            // Intelli is running: an invisible screen starts Edith's microphone and closes, the app stays in the back
            val talk = Intent(this, EdithTalkActivity::class.java).setAction(EdithLauncher.ACTION_TALK).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (isLocked) unlockAndRun { open(talk, 76) } else open(talk, 76)
            return
        }
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_TALK, EdithPreferences.enabled.value)
        // MainActivity is exported: it starts listening only for an intent the app signed
        ai.intelli.data.security.AppIntentKey.sign(this, intent, ai.intelli.data.security.AppIntentKey.EDITH_TALK)
        open(intent, 77)
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open(intent: Intent, code: Int) {
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        /** MainActivity starts listening when it is opened with this extra. */
        const val EXTRA_TALK = "ai.intelli.edith.EXTRA_TALK"
    }
}
