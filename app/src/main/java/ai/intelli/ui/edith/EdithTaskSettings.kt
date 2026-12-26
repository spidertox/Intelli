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
import ai.intelli.ui.settings.search.searchDependency
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role

@Composable
internal fun TaskResults(open: (SettingsSection) -> Unit) {
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_RESULTS, L.edith.settings.whenATaskFinishesFailsOr, keywords = "task news announce routing", edith = "edith_event_routing") {
            SettingsChoice(L.edith.settings.whenATaskFinishesFailsOr, P.eventRouting.state.collectAsState().value,
                listOf("model" to L.edith.settings.edithDecides, "speak" to L.edith.settings.justTellMe), P.eventRouting::set)
        }
        EdithHint(if (P.eventRouting.state.collectAsState().value == "model") L.edith.settings.edithReadsTheResultTellsYou else L.edith.settings.edithJustAnnouncesItReleaseBuild)
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_RESULTS, L.edith.settings.approvalsInsideTasks, keywords = "permission allow", edith = "edith_task_approvals") {
            SettingsChoice(L.edith.settings.approvalsInsideTasks, P.taskApprovals.state.collectAsState().value,
                listOf("policy" to L.edith.settings.useMyApprovalRules, "edith" to L.edith.settings.edithDecides), P.taskApprovals::set)
        }
        EdithHint(if (P.taskApprovals.state.collectAsState().value == "edith") L.edith.settings.edithApprovesWhatClearlyServesThe else L.settings.assistants.approvalRules)
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_RESULTS, L.edith.settings.reportATaskWithNoProgress, keywords = "stall stuck minutes", edith = "edith_stall_minutes") {
            SettingsChoice(L.edith.settings.reportATaskWithNoProgress, P.stallMinutes.state.collectAsState().value.toString(),
                listOf("0" to L.common.never, "5" to L.vscreen.settingsCard.minutes(5), "10" to L.vscreen.settingsCard.minutes(10), "20" to L.vscreen.settingsCard.minutes(20), "45" to L.vscreen.settingsCard.minutes(45)), P.stallMinutes.value.toString()) { P.stallMinutes.set(it.toInt()) }
        }
    }
    DirectoryLinks(SettingsSection.EDITH_APPROVALS to Icons.Outlined.VerifiedUser, open = open)
}

@Composable
internal fun Announcements() {
    val done by P.announceDone.state.collectAsState()
    searchDependency(!done, "edith.settings.sayWhenAnyOtherChatFinishes", L.edith.settings.sayWhenAnyOtherChatFinishes) {
        it == "edith.settings.notForTheChatImLooking"
    }
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_ANNOUNCEMENTS, L.edith.settings.sayWhenAnyOtherChatFinishes, hint = L.edith.settings.chatTitleIsDonePleaseCheck, keywords = "announce done finished", edith = "edith_announce_done") {
            SettingsSwitch(L.edith.settings.sayWhenAnyOtherChatFinishes, P.announceDone.state.collectAsState().value, P.announceDone::set, hint = L.edith.settings.chatTitleIsDonePleaseCheck)
        }
        if (done) {
            SettingsRule()
            SearchableSetting(SettingsSection.EDITH_ANNOUNCEMENTS, L.edith.settings.notForTheChatImLooking, keywords = "announce offscreen current") {
                SettingsSwitch(L.edith.settings.notForTheChatImLooking, P.announceOffscreenOnly.state.collectAsState().value, P.announceOffscreenOnly::set)
            }
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_ANNOUNCEMENTS, L.edith.settings.alsoReadTheStartOfThe, hint = L.edith.settings.forAnnouncementsWithoutAModelTurn, keywords = "summary announce reply", edith = "edith_announce_summary") {
            SettingsSwitch(L.edith.settings.alsoReadTheStartOfThe, P.announceSummary.state.collectAsState().value, P.announceSummary::set, hint = L.edith.settings.forAnnouncementsWithoutAModelTurn)
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_ANNOUNCEMENTS, L.edith.settings.warnWhenThe5HourUsage, hint = L.edith.settings.oncePerWindowAtAbout15, keywords = "limit quota", edith = "edith_announce_usage_low") {
            SettingsSwitch(L.edith.settings.warnWhenThe5HourUsage, P.announceUsageLow.state.collectAsState().value, P.announceUsageLow::set, hint = L.edith.settings.oncePerWindowAtAbout15)
        }
    }
}

@Composable
internal fun CommandCenter() {
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_COMMAND_CENTER, L.edith.settings.commandCenter, hint = L.edith.settings.openTheEdithTabInThe, keywords = "manager autopilot") {
            SettingsGroupLabel(L.edith.settings.commandCenter)
        }
        SearchableSetting(SettingsSection.EDITH_COMMAND_CENTER, L.edith.settings.readRepliesOutLoudInNew, hint = L.edith.settings.eachChatHasItsOwnVoice, keywords = "speak voice") {
            SettingsSwitch(L.edith.settings.readRepliesOutLoudInNew, P.managerSpeakDefault.state.collectAsState().value, P.managerSpeakDefault::set, hint = L.edith.settings.eachChatHasItsOwnVoice)
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_COMMAND_CENTER, L.edith.settings.whenEdithSleepsOrPollsWhile, keywords = "wait guard") {
            SettingsChoice(L.edith.settings.whenEdithSleepsOrPollsWhile, P.waitGuard.state.collectAsState().value,
                listOf("interrupt" to L.edith.settings.stopItHandItTheNews, "remind" to L.edith.settings.onlyRemindIt, "off" to L.edith.settings.leaveIt), P.waitGuard::set)
        }
        EdithHint(when (P.waitGuard.state.collectAsState().value) {
            "interrupt" -> L.edith.settings.aTurnThatWaitsSleepWait
            "remind" -> L.edith.settings.theNextMessageTellsItNot
            else -> L.edith.settings.noGuardNewsWaitsUntilEdith
        })
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_COMMAND_CENTER, L.edith.settings.collectNewsBeforeSendingIt, hint = L.edith.settings.whateverComesInMeanwhileAndEverything, keywords = "batch delay events") {
            SettingsChoice(L.edith.settings.collectNewsBeforeSendingIt, P.eventBatchMs.state.collectAsState().value.toString(),
                listOf("0" to L.edith.settings.atOnce, "2000" to L.queue.seconds(2), "5000" to L.queue.seconds(5), "15000" to L.queue.seconds(15)), P.eventBatchMs.value.toString()) { P.eventBatchMs.set(it.toInt()) }
        }
        EdithHint(L.edith.settings.whateverComesInMeanwhileAndEverything)
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_COMMAND_CENTER, L.edith.settings.autopilotGivesUpAfter, hint = L.edith.settings.withAutopilotOnEdithIsNudged, keywords = "nudges retries") {
            SettingsChoice(L.edith.settings.autopilotGivesUpAfter, P.autopilotMaxNudges.state.collectAsState().value.toString(),
                listOf("2" to L.settings.targets.nudges(2), "4" to L.settings.targets.nudges(4), "8" to L.settings.targets.nudges(8), "15" to L.settings.targets.nudges(15)), P.autopilotMaxNudges.value.toString()) { P.autopilotMaxNudges.set(it.toInt()) }
        }
        EdithHint(L.edith.settings.withAutopilotOnEdithIsNudged)
    }
}

@Composable
internal fun Approvals() {
    val policy by P.permissionPolicy.state.collectAsState()
    var confirmAll by remember { mutableStateOf(false) }
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_APPROVALS, L.settings.assistants.policy, edith = "edith_permission_policy") {
            Column(Modifier.selectableGroup()) {
                SettingsGroupLabel(L.settings.assistants.policy)
                listOf(
                    Triple("ask_each", L.edith.settings.askMeEachTime, L.edith.settings.edithReadsEachRequestOutIt),
                    Triple("auto_readonly", L.edith.settings.autoReadOnly, L.edith.settings.readingFilesAndSearchingIsApproved),
                    Triple("auto_except_risky", L.edith.settings.autoExceptRisky, L.edith.settings.everythingIsApprovedExceptRiskyActions),
                    Triple("auto_all", L.edith.settings.autoEverything, L.edith.settings.nothingIsAskedUseOnlyIf)
                ).forEachIndexed { i, (id, label, detail) ->
                    if (i > 0) SettingsRule()
                    Row(Modifier.fillMaxWidth().settingsFocusRing().selectable(policy == id, role = Role.RadioButton) {
                        if (id == "auto_all") confirmAll = true else P.permissionPolicy.set(id)
                    }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(label, style = MaterialTheme.typography.titleMedium)
                            Text(detail, style = MaterialTheme.typography.bodySmall)
                        }
                        RadioButton(selected = policy == id, onClick = null)
                    }
                }
                EdithHint(L.edith.settings.policyEdithOwnToolsNeverNeed("").trim())
            }
        }
    }
    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text(L.edith.settings.approveEverythingAutomatically) },
            text = { Text(L.edith.settings.agentsWillRunCommandsEditFiles) },
            confirmButton = { TextButton(onClick = { P.permissionPolicy.set("auto_all"); confirmAll = false }) { Text(L.edith.settings.yesApproveEverything) } },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text(L.common.cancel) } }
        )
    }
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_APPROVALS, L.edith.settings.letEdithChangeAppSettings, hint = L.edith.settings.themeChatFontSizeFloatingBubble, keywords = "permission theme font", edith = "edith_allow_setting_changes") {
            SettingsSwitch(L.edith.settings.letEdithChangeAppSettings, P.allowSettingChanges.state.collectAsState().value, P.allowSettingChanges::set, hint = L.edith.settings.themeChatFontSizeFloatingBubble)
        }
    }
}
