package ai.intelli.ui.edith

import ai.intelli.data.edith.EdithPreferences as P
import ai.intelli.i18n.L
import ai.intelli.ui.settings.SettingsSection
import ai.intelli.ui.settings.components.*
import ai.intelli.ui.settings.search.SearchableSetting
import androidx.compose.runtime.*
import ai.intelli.ui.settings.home.DirectoryLinks
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import ai.intelli.data.edith.EdithVoice
import ai.intelli.ui.settings.speech.VoiceSettings
import ai.intelli.ui.settings.speech.VoiceTest

@Composable
internal fun VoiceOutput(open: (SettingsSection) -> Unit) {
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_VOICE, L.edith.settings.quietMode, hint = L.edith.settings.edithShowsItsAnswersOnThe, keywords = "silent mute text only", edith = "edith_quiet_mode") {
            SettingsSwitch(L.edith.settings.quietMode, P.quietMode.state.collectAsState().value, P.quietMode::set, hint = L.edith.settings.edithShowsItsAnswersOnThe)
        }
    }
    val voice by P.voices.current.collectAsState()
    VoiceTest(P.voices, voice, P.ttsRate.state.collectAsState().value, P.ttsPitch.state.collectAsState().value,
        SettingsSection.EDITH_VOICE)
    EdithVoice.lastError.collectAsState().value?.let { EdithNote(L.speech.lastEdith(it)) }
    DirectoryLinks(SettingsSection.EDITH_ENGINE to Icons.Outlined.SettingsVoice,
        SettingsSection.EDITH_DELIVERY to Icons.Outlined.Speed, open = open)
}

@Composable
internal fun VoiceEngine() {
    VoiceSettings(P.voices, chat = false)
}

@Composable
internal fun Delivery() {
    val profile by P.voices.current.collectAsState()
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_DELIVERY, L.common.speed, keywords = "voice rate talking fast slow", edith = "edith_voice_speed") {
            EdithInset {
                if (profile.provider == ai.intelli.data.audio.speech.VoiceProvider.ELEVEN) EdithHint(L.speech.elevenSpeed)
                SettingsSlider(L.common.speed, P.ttsRate.state.collectAsState().value.toFloat(), 0.5f..2f, 0,
                    format = { L.settings.assistants.speedValue("%.1f".format(it)) }, adjustment = .1f, numericButtons = true, onChange = { P.ttsRate.set(it) })
            }
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_DELIVERY, L.edith.settings.pitch, keywords = "voice tone high low", edith = "edith_voice_pitch") {
            EdithInset {
                if (!profile.hasPitch) EdithHint(L.speech.pitchFallback)
                SettingsSlider(L.edith.settings.pitch, P.ttsPitch.state.collectAsState().value.toFloat(), 0.5f..2f, 0,
                    format = { "%.1f".format(it) }, adjustment = .1f, numericButtons = true, onChange = { P.ttsPitch.set(it) })
            }
        }
    }
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_DELIVERY, L.edith.settings.speakProgressUpdates, hint = L.edith.settings.edithSaysAShortLineWhile, keywords = "status announce long work", edith = "edith_speak_progress") {
            SettingsSwitch(L.edith.settings.speakProgressUpdates, P.speakProgress.state.collectAsState().value, P.speakProgress::set, hint = L.edith.settings.edithSaysAShortLineWhile)
        }
    }
}
