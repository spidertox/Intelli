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
import ai.intelli.ui.settings.search.searchableSetting
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun Personality() {
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_PERSONALITY, L.edith.settings.edithSpeaksAs, hint = L.edith.settings.theGrammaticalGenderEdithUsesFor, keywords = "gender persona female male", edith = "edith_persona") {
            SettingsChoice(L.edith.settings.edithSpeaksAs, P.persona.state.collectAsState().value,
                listOf("" to L.edith.settings.notSet, "female" to L.edith.settings.female, "male" to L.edith.settings.male, "neutral" to L.edith.settings.neutral), P.persona::set)
        }
        EdithHint(L.edith.settings.theGrammaticalGenderEdithUsesFor)
    }
    SettingsPreview {
        Text(when (P.persona.state.collectAsState().value) {
            "female" -> L.settings.assistants.femaleExample
            "male" -> L.settings.assistants.maleExample
            else -> L.settings.assistants.neutralExample
        })
    }
    SettingsCardRow {
        EdithInset {
            OutlinedTextField(P.aboutUser.state.collectAsState().value, { P.aboutUser.set(it.take(2000)) },
                Modifier.fillMaxWidth().searchableSetting(SettingsSection.EDITH_PERSONALITY,
                    L.edith.settings.aboutYouAndExtraInstructions, hint = L.edith.settings.sentWithTheFirstMessageOf,
                    keywords = "instructions notes prompt name"),
                label = { Text(L.edith.settings.aboutYouAndExtraInstructions) }, minLines = 3, maxLines = 8)
            Text(L.settings.assistants.personalSharing, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun Visibility() {
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_VISIBILITY, L.edith.settings.edithChatsInTheChatList, keywords = "show hide all chats") {
            SettingsChoice(L.edith.settings.edithChatsInTheChatList, P.edithInAll.state.collectAsState().value,
                listOf("none" to L.edith.settings.onlyUnderEdith, "text" to L.edith.settings.myEdithChatsInAllToo, "all" to L.edith.settings.allEdithChatsInAllToo), P.edithInAll::set)
        }
    }
    val visibility by P.edithInAll.state.collectAsState()
    SettingsPreview {
        Text(L.settings.assistants.edithTab, style = MaterialTheme.typography.labelLarge)
        Text(L.settings.assistants.typedChat)
        Text(L.settings.assistants.voiceChat)
        HorizontalDivider()
        Text(L.settings.assistants.allTab, style = MaterialTheme.typography.labelLarge)
        Text(L.settings.assistants.workChat)
        if (visibility in listOf("text", "all")) Text(L.settings.assistants.typedChat)
        if (visibility == "all") Text(L.settings.assistants.voiceChat)
    }
}

@Composable
internal fun EdithContext(open: (SettingsSection) -> Unit) {
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_CONTEXT, L.edith.settings.sendLiveContextWithEveryMessage, hint = L.edith.settings.screenProjectChatOnScreenTasks, keywords = "context prompt screen", edith = "edith_context_in_prompt") {
            SettingsSwitch(L.edith.settings.sendLiveContextWithEveryMessage, P.contextInPrompt.state.collectAsState().value, P.contextInPrompt::set, hint = L.edith.settings.screenProjectChatOnScreenTasks)
        }
    }
    SettingsCardRow {
        EdithInset {
            Text(L.settings.assistants.edithOnly, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(P.memory.state.collectAsState().value, { P.memory.set(it.take(4000)) },
                Modifier.fillMaxWidth().searchableSetting(SettingsSection.EDITH_CONTEXT,
                    L.edith.settings.edithMemoryEdithCanEditThis, keywords = "notes remember"),
                label = { Text(L.edith.settings.edithMemoryEdithCanEditThis) }, minLines = 3, maxLines = 8)
        }
    }
    DirectoryLinks(SettingsSection.AGENT_MEMORY to Icons.Outlined.Psychology, open = open)
}

@Composable
internal fun FreshChat() {
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_FRESH, L.edith.settings.startAFreshChatAfterIdle, keywords = "new session rotate minutes", edith = "edith_rotate_idle_minutes") {
            SettingsChoice(L.edith.settings.startAFreshChatAfterIdle, P.rotateIdleMinutes.state.collectAsState().value.toString(),
                listOf("0" to L.common.never, "5" to L.vscreen.settingsCard.minutes(5), "15" to L.vscreen.settingsCard.minutes(15), "30" to L.vscreen.settingsCard.minutes(30), "60" to L.privateSpace.settings.hours(1), "180" to L.privateSpace.settings.hours(3)), P.rotateIdleMinutes.value.toString()) { P.rotateIdleMinutes.set(it.toInt()) }
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_FRESH, L.edith.settings.startAFreshChatAfterThis, keywords = "new session rotate messages", edith = "edith_rotate_max_messages") {
            SettingsChoice(L.edith.settings.startAFreshChatAfterThis, P.rotateMaxMessages.state.collectAsState().value.toString(),
                listOf("0" to L.common.never, "10" to "10", "20" to "20", "40" to "40", "80" to "80"), P.rotateMaxMessages.value.toString()) { P.rotateMaxMessages.set(it.toInt()) }
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_FRESH, L.edith.settings.carryTheConversationOver, hint = L.edith.settings.aNewChatStartsWithThe, keywords = "summary new session") {
            SettingsSwitch(L.edith.settings.carryTheConversationOver, P.carryOver.state.collectAsState().value, P.carryOver::set, hint = L.edith.settings.aNewChatStartsWithThe)
        }
    }
    val context = LocalContext.current
    SettingsCardRow {
        EdithInset {
            Text(L.edith.settings.currentChatMessages(P.currentChatMessages.state.collectAsState().value))
            TextButton(modifier = Modifier.searchableSetting(SettingsSection.EDITH_FRESH,
                L.edith.settings.startAFreshChatNow, keywords = "new session reset"), onClick = {
                EdithController.newSession(carry = P.carryOver.value)
                Toast.makeText(context, L.edith.settings.theNextMessageStartsANew, Toast.LENGTH_SHORT).show()
            }) { Text(L.edith.settings.startAFreshChatNow) }
        }
    }
}
