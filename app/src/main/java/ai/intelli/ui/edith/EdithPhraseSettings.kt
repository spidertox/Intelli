package ai.intelli.ui.edith

import ai.intelli.data.edith.EdithPreferences as P
import ai.intelli.i18n.L
import ai.intelli.ui.settings.SettingsSection
import ai.intelli.ui.settings.components.*
import ai.intelli.ui.settings.search.SearchableSetting
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ai.intelli.ui.settings.home.DirectoryLinks
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import ai.intelli.data.edith.EdithController
import ai.intelli.data.edith.EdithPhrases as J
import ai.intelli.ui.settings.search.searchDependency
import ai.intelli.ui.settings.search.searchableSetting
import android.widget.Toast
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun WakeEdith(open: (SettingsSection) -> Unit) {
    val context = LocalContext.current
    val enabled by P.enabled.state.collectAsState()
    val phraseMode = P.hotword.state.collectAsState().value == "phrase"
    searchDependency(!phraseMode, "edith.settings.trigger", L.edith.settings.trigger) {
        it == "settings.targets.wake" || it == "settings.assistants.match"
    }
    SettingsCardRow {
        EdithHint(L.settings.assistants.listeningWarning)
        SearchableSetting(SettingsSection.EDITH_WAKE, L.edith.settings.trigger, keywords = "wake phrase hotword button", edith = "edith_trigger") {
            SettingsChoice(L.edith.settings.trigger, P.hotword.state.collectAsState().value,
                listOf("push" to L.edith.settings.buttonTileHeadset, "phrase" to L.edith.settings.wakePhraseToo), P.hotword::set)
        }
        if (phraseMode) {
            SettingsRule()
            SearchableSetting(SettingsSection.EDITH_WAKE, L.settings.targets.wake, edith = "edith_wake_phrase") {
                val raw by P.wakePhrase.state.collectAsState()
                val list = raw.split(',', '|').map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(P.wakePhrase.default) }
                Phrases(L.settings.targets.wake, list, wake = true) { P.wakePhrase.set(it.joinToString(", ")) }
            }
            SettingsRule()
            SearchableSetting(SettingsSection.EDITH_WAKE, L.settings.assistants.match, edith = "edith_wake_match") {
                SettingsChoice(L.settings.assistants.match, P.wakeMatch.state.collectAsState().value,
                    listOf("phrase" to L.edith.settings.wholePhrase, "name" to L.edith.settings.theNameAlone), P.wakeMatch::set)
            }
            EdithHint(L.edith.settings.heyEdithOpenMyProjectStarts)
        }
    }
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_WAKE, L.edith.settings.handsFreeMode,
            hint = L.edith.settings.keepsEdithMicrophoneServiceRunningSo, keywords = "screen off background microphone") {
            SettingsSwitch(L.edith.settings.handsFreeMode, P.handsFree.state.collectAsState().value,
                EdithController::setHandsFree, enabled = enabled,
                hint = if (enabled) L.edith.settings.keepsEdithMicrophoneServiceRunningSo else L.edith.settings.turnOnEdithFirstSettingsEdith)
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_WAKE, L.edith.settings.headsetButton, hint = L.edith.settings.withHandsFreeOnOnePress, keywords = "earphones bluetooth media", edith = "edith_headset_button") {
            SettingsSwitch(L.edith.settings.headsetButton, P.headsetButton.state.collectAsState().value, P.headsetButton::set, hint = L.edith.settings.withHandsFreeOnOnePress)
        }
    }
    if (!enabled) DirectoryLinks(SettingsSection.EDITH to Icons.Outlined.Mic, open = open)
    else if (!EdithController.hasMic()) DirectoryLinks(SettingsSection.EDITH_SETUP to Icons.Outlined.Checklist, open = open)
    SettingsCardRow {
        EdithHint(L.edith.settings.quickSettingsTilePullDownThe)
        EdithHint(L.edith.settings.alsoLongPressTheIntelliIcon)
        EdithInset {
            TextButton(modifier = Modifier.searchableSetting(SettingsSection.EDITH_WAKE, L.common.addToHomeScreen,
                keywords = "shortcut launcher icon"), onClick = {
                ai.intelli.data.edith.EdithLauncher.askPin(context) {
                    Toast.makeText(it, L.edith.settings.thisLauncherCantAddShortcutsLong, Toast.LENGTH_LONG).show()
                }
            }) { Text(L.common.addToHomeScreen) }
        }
    }
}

@Composable
internal fun SendPhrases() {
    val send by P.sendPhrasesOn.state.collectAsState()
    val cancel by P.cancelPhrasesOn.state.collectAsState()
    val sendList = J.parse(P.sendPhrases.state.collectAsState().value)
    val cancelList = J.parse(P.cancelPhrases.state.collectAsState().value)
    searchDependency(!send, "edith.settings.sendWithAPhrase", L.edith.settings.sendWithAPhrase) { it == "edith.settings.sendPhrases" }
    searchDependency(!cancel, "edith.settings.cancelWithAPhrase", L.edith.settings.cancelWithAPhrase) { it == "edith.settings.cancelPhrases" }
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_SEND, L.edith.settings.sendWithAPhrase, hint = L.edith.settings.endWithOneOfTheseAnd, keywords = "send word voice command", edith = "edith_send_phrases_on") {
            SettingsSwitch(L.edith.settings.sendWithAPhrase, P.sendPhrasesOn.state.collectAsState().value, P.sendPhrasesOn::set, hint = L.edith.settings.endWithOneOfTheseAnd)
        }
        if (send) SearchableSetting(SettingsSection.EDITH_SEND, L.edith.settings.sendPhrases, edith = "edith_send_phrases") {
            Phrases(L.edith.settings.sendPhrases, sendList, cancelList, J.SUGGESTED_SEND) { P.sendPhrases.set(J.format(it)) }
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_SEND, L.edith.settings.cancelWithAPhrase, hint = L.edith.settings.endWithOneOfTheseAnd2, keywords = "discard word voice command", edith = "edith_cancel_phrases_on") {
            SettingsSwitch(L.edith.settings.cancelWithAPhrase, P.cancelPhrasesOn.state.collectAsState().value, P.cancelPhrasesOn::set, hint = L.edith.settings.endWithOneOfTheseAnd2)
        }
        if (cancel) SearchableSetting(SettingsSection.EDITH_SEND, L.edith.settings.cancelPhrases, edith = "edith_cancel_phrases") {
            Phrases(L.edith.settings.cancelPhrases, cancelList, sendList, J.SUGGESTED_CANCEL) { P.cancelPhrases.set(J.format(it)) }
        }
        if (send || cancel) EdithHint(L.edith.settings.aPhraseOnlyCountsAtThe)
    }
}

@Composable
internal fun Shortcuts() {
    val shortcuts = listOf(P.cmdStop, P.cmdBye, P.cmdRepeat, P.cmdSlower, P.cmdFaster, P.cmdQuietOn, P.cmdQuietOff, P.cmdNewSession, P.interruptPhrases)
    val lists = shortcuts.map { J.parse(it.state.collectAsState().value) }
    @Composable fun shortcut(index: Int, name: String, id: String) {
        val others = lists.filterIndexed { i, _ -> i != index }.flatten()
        Phrases(name, lists[index], others, J.SUGGESTED_SHORTCUTS[id].orEmpty()) {
            shortcuts[index].set(J.format(it))
        }
    }
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_SHORTCUTS, L.edith.settings.voiceShortcuts, hint = L.edith.settings.yourOwnPhrasesThatActAt, keywords = "commands phrases stop repeat interrupt") {
            SettingsGroupLabel(L.edith.settings.voiceShortcuts)
        }
        EdithHint(L.edith.settings.yourOwnPhrasesThatActAt)
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_SHORTCUTS, L.edith.settings.stopEverything) {
            shortcut(0, L.edith.settings.stopEverything, "stop")
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_SHORTCUTS, L.edith.settings.endTheConversation) {
            shortcut(1, L.edith.settings.endTheConversation, "bye")
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_SHORTCUTS, L.edith.settings.repeatTheLastAnswer) {
            shortcut(2, L.edith.settings.repeatTheLastAnswer, "repeat")
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_SHORTCUTS, L.edith.settings.speakSlower) {
            shortcut(3, L.edith.settings.speakSlower, "slower")
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_SHORTCUTS, L.edith.settings.speakFaster) {
            shortcut(4, L.edith.settings.speakFaster, "faster")
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_SHORTCUTS, L.edith.settings.quietModeOn) {
            shortcut(5, L.edith.settings.quietModeOn, "quiet_on")
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_SHORTCUTS, L.edith.settings.quietModeOff) {
            shortcut(6, L.edith.settings.quietModeOff, "quiet_off")
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_SHORTCUTS, L.edith.settings.startANewSession) {
            shortcut(7, L.edith.settings.startANewSession, "new_session")
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_SHORTCUTS, L.edith.settings.interruptEdithWorkStartsAMessage) {
            shortcut(8, L.edith.settings.interruptEdithWorkStartsAMessage, "interrupt")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Phrases(
    title: String, phrases: List<String>, other: List<String> = emptyList(), defaults: List<String> = emptyList(),
    wake: Boolean = false, change: (List<String>) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var input by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val normalized = J.normalize(input)
    val error = when {
        normalized.isEmpty() -> null
        phrases.any { J.normalize(it) == normalized } -> L.edith.settings.pIsAlreadyInTheList(normalized)
        normalized in other -> L.settings.assistants.duplicate
        else -> null
    }
    EdithInset {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L.settings.targets.phraseCount(title, phrases.size), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) L.common.done else L.common.edit) }
        }
        if (!expanded) return@EdithInset
        if (phrases.isEmpty()) Text(L.edith.settings.noPhrasesYet)
        FlowRow {
            phrases.forEach { phrase ->
                TextButton(onClick = {
                    if (phrases.size == 1) confirm = true else change(phrases - phrase)
                }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(phrase, Modifier.weight(1f, fill = false))
                    Icon(Icons.Outlined.Close, L.common.remove)
                }
            }
        }
        SettingsField(L.edith.settings.addAWordOrAWhole, input, Modifier.fillMaxWidth(), error = error) { input = it }
        if (normalized.isNotEmpty() && J.isRisky(normalized)) Text(L.settings.assistants.shortPhrase)
        val missing = defaults.map(J::normalize).filter { it !in phrases && it !in other }
        FlowRow {
            TextButton(enabled = normalized.isNotBlank() && error == null, onClick = {
                change(phrases + normalized)
                input = ""
            }) { Text(L.common.add) }
            if (missing.isNotEmpty()) TextButton(onClick = { change(phrases + missing) }) {
                Text(L.settings.targets.suggestions(missing.size))
            }
            if (phrases.isNotEmpty()) TextButton(onClick = { confirm = true }) { Text(L.edith.settings.removeAll) }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text(title) },
        text = { Text(if (wake) L.settings.assistants.resetWake else L.settings.assistants.clearPhrases) },
        confirmButton = { TextButton(onClick = {
            change(if (wake) listOf(P.wakePhrase.default) else emptyList())
            confirm = false
        }) { Text(if (wake) L.settings.dialog.reset else L.edith.settings.removeAll) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(L.common.cancel) } })
}
