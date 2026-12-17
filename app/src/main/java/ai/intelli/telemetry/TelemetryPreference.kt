package ai.intelli.telemetry

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * User preference controlling PostHog analytics, error tracking, feature flags, and session replay.
 * Enabled by default on authorized builds; users can opt out anytime in Settings → About.
 */
object TelemetryPreference {
    private const val PREFS_NAME = "anti_gem_sync_prefs"
    private const val KEY = "telemetry_enabled"

    @Volatile
    private var sp: SharedPreferences? = null
    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled

    @Synchronized
    fun init(context: Context) {
        if (sp != null) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp = prefs
        _enabled.value = prefs.getBoolean(KEY, true)
    }

    fun isEnabled(context: Context): Boolean {
        init(context)
        return _enabled.value
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        init(context)
        if (enabled == _enabled.value) return
        _enabled.value = enabled
        sp?.edit()?.putBoolean(KEY, enabled)?.apply()
    }
}
