package ai.intelli.data.agent.acp

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Saved preferences for the universal ACP agent adapter (active profile, model, and mode choices). */
class AcpPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _selectedProfileId = MutableStateFlow(prefs.getString(KEY_PROFILE, "") ?: "")
    val selectedProfileId: StateFlow<String> = _selectedProfileId.asStateFlow()

    private val _autoApprove = MutableStateFlow(prefs.getBoolean(KEY_AUTO_APPROVE, false))
    val autoApprove: StateFlow<Boolean> = _autoApprove.asStateFlow()

    fun setProfileId(id: String) {
        prefs.edit().putString(KEY_PROFILE, id).apply()
        _selectedProfileId.value = id
    }

    fun modelFor(profileId: String): String =
        prefs.getString(KEY_MODEL_PREFIX + profileId, "") ?: ""

    fun setModelFor(profileId: String, modelId: String) {
        if (profileId.isBlank()) return
        prefs.edit().putString(KEY_MODEL_PREFIX + profileId, modelId).apply()
    }

    fun modeFor(profileId: String): String =
        prefs.getString(KEY_MODE_PREFIX + profileId, "") ?: ""

    fun setModeFor(profileId: String, modeId: String) {
        if (profileId.isBlank()) return
        prefs.edit().putString(KEY_MODE_PREFIX + profileId, modeId).apply()
    }

    fun setAutoApprove(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_APPROVE, enabled).apply()
        _autoApprove.value = enabled
    }

    companion object {
        private const val PREFS = "acp_agent_prefs"
        private const val KEY_PROFILE = "selected_profile"
        private const val KEY_MODEL_PREFIX = "model_"
        private const val KEY_MODE_PREFIX = "mode_"
        private const val KEY_AUTO_APPROVE = "auto_approve"
    }
}
