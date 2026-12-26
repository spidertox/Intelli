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
import ai.intelli.data.edith.EdithAvatar
import ai.intelli.ui.components.AppDropdownMenu
import ai.intelli.ui.components.rememberFilePickerLauncher
import ai.intelli.ui.settings.search.searchDependency
import ai.intelli.ui.settings.search.searchableSetting
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun ScreenPreview() {
    val size by P.orbSize.state.collectAsState()
    val style by P.orbStyle.state.collectAsState()
    val status by P.showActivity.state.collectAsState()
    val transcript by P.showTranscript.state.collectAsState()
    SettingsPreview {
        Text(if (style == "floating") L.edith.settings.floatingCard else L.edith.settings.fullScreen)
        Row(Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (size != "hidden") IdleOrb(idleOrbSize(size), 0, false)
            Column {
                if (size == "hidden") Text(L.edith.settings.hidden)
                if (status) Text(L.settings.assistants.working, style = MaterialTheme.typography.labelLarge)
                if (transcript) Text(L.settings.assistants.speech)
            }
        }
    }
}

@Composable
internal fun ConversationDisplay() {
    ScreenPreview()
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_CONVERSATION, L.edith.settings.keepTheScreenOn, hint = L.edith.settings.whileItsActiveWhileEdithListens, keywords = "awake display wake lock", edith = "edith_keep_screen_on") {
            SettingsChoice(L.edith.settings.keepTheScreenOn, P.keepScreenOn.state.collectAsState().value,
                listOf("always" to L.edith.settings.whileEdithIsOn, "active" to L.edith.settings.whileItsActive, "off" to L.common.never), P.keepScreenOn::set)
        }
        EdithHint(L.edith.settings.whileItsActiveWhileEdithListens)
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_CONVERSATION, L.settings.assistants.display, edith = "edith_orb_style") {
            SettingsChoice(L.settings.assistants.display, P.orbStyle.state.collectAsState().value,
                listOf("floating" to L.edith.settings.floatingCard, "fullscreen" to L.edith.settings.fullScreen), P.orbStyle::set)
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_CONVERSATION, L.edith.settings.orbWhileIdle, hint = L.edith.settings.dragTheOrbAnywhereItRests, keywords = "size bubble hide tiny", edith = "edith_idle_orb") {
            SettingsChoice(L.edith.settings.orbWhileIdle, P.orbSize.state.collectAsState().value,
                listOf("tiny" to L.edith.settings.tiny, "small" to L.edith.settings.small, "normal" to L.edith.settings.normal, "hidden" to L.edith.settings.hidden), P.orbSize::set)
        }
        EdithHint(L.edith.settings.dragTheOrbAnywhereItRests)
    }
    SettingsCardRow {
        SearchableSetting(SettingsSection.EDITH_CONVERSATION, L.edith.settings.vibrateWhenListeningStarts, keywords = "haptic buzz", edith = "edith_haptics") {
            SettingsSwitch(L.edith.settings.vibrateWhenListeningStarts, P.haptics.state.collectAsState().value, P.haptics::set)
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_CONVERSATION, L.edith.settings.showWhatEdithIsDoing, hint = L.edith.settings.aSlimStatusLineCheckingThe, keywords = "activity status line", edith = "edith_show_activity") {
            SettingsSwitch(L.edith.settings.showWhatEdithIsDoing, P.showActivity.state.collectAsState().value, P.showActivity::set, hint = L.edith.settings.aSlimStatusLineCheckingThe)
        }
        SettingsRule()
        SearchableSetting(SettingsSection.EDITH_CONVERSATION, L.edith.settings.showWhatEdithHeardAndSaid, keywords = "transcript captions subtitles", edith = "edith_show_transcript") {
            SettingsSwitch(L.edith.settings.showWhatEdithHeardAndSaid, P.showTranscript.state.collectAsState().value, P.showTranscript::set)
        }
    }
}

@Composable
internal fun OutsideApp() {
    val context = LocalContext.current
    val floating by P.floating.state.collectAsState()
    var canDraw by remember { mutableStateOf(android.provider.Settings.canDrawOverlays(context)) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) canDraw = android.provider.Settings.canDrawOverlays(context)
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    searchDependency(canDraw, "edith.settings.floatOverOtherApps", L.edith.settings.floatOverOtherApps) {
        it == "common.allow"
    }
    val openOverlaySettings = {
        runCatching {
            context.startActivity(
                android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${context.packageName}"))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        Unit
    }
    SettingsCardRow {
        SearchableSetting(
            SettingsSection.EDITH_OUTSIDE, L.edith.settings.floatOverOtherApps, hint = L.edith.settings.outsideIntelliTheOrbFloatsOver,
            keywords = "overlay draw orb bubble"
        ) {
            SettingsSwitch(
                L.edith.settings.floatOverOtherApps,
                floating, onChange = { on ->
                    P.floating.set(on)
                    if (on) P.floatingHidden.set(false)
                    if (on && !canDraw) openOverlaySettings()
                }, hint = L.edith.settings.outsideIntelliTheOrbFloatsOver
            )
        }
        EdithHint(if (canDraw) L.common.allowed else L.edith.settings.needsDisplayOverOtherAppsFor)
        if (!canDraw) EdithInset {
            TextButton(onClick = openOverlaySettings, modifier = Modifier.searchableSetting(
                SettingsSection.EDITH_OUTSIDE, L.common.allow, keywords = "overlay permission")) { Text(L.common.allow) }
        }
    }
}

@Composable
internal fun EdithAvatarSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val on by P.avatarEnabled.state.collectAsState()
    val fill by P.avatarScale.state.collectAsState()
    val version by EdithAvatar.version.collectAsState()
    var previews by remember { mutableStateOf<Map<EdithAvatar.Slot, androidx.compose.ui.graphics.ImageBitmap>>(emptyMap()) }
    var loaded by remember(version) { mutableStateOf(false) }
    LaunchedEffect(version) {
        previews = EdithAvatar.loadAll()
        loaded = true
    }
    // survives the activity being recreated while the system picker is open
    var pickFor by rememberSaveable { mutableStateOf<EdithAvatar.Slot?>(null) }
    var crop by remember { mutableStateOf<Pair<EdithAvatar.Slot, android.graphics.Bitmap>?>(null) }
    var removing by remember { mutableStateOf<EdithAvatar.Slot?>(null) }
    var menuFor by remember { mutableStateOf<EdithAvatar.Slot?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    val picker = rememberFilePickerLauncher(ActivityResultContracts.GetContent()) { uri ->
        val slot = pickFor
        pickFor = null
        if (uri == null || slot == null) return@rememberFilePickerLauncher
        busy = true
        scope.launch {
            val bmp = EdithAvatar.decodeSource(context, uri)
            busy = false
            if (bmp == null) toast(L.edith.settings.avatarCouldNotRead) else crop = slot to bmp
        }
    }
    val folderPicker = rememberFilePickerLauncher(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberFilePickerLauncher
        busy = true
        scope.launch {
            val n = EdithAvatar.importFolder(context, uri)
            busy = false
            if (n > 0) {
                if (!P.avatarEnabled.value) P.avatarEnabled.set(true)
                toast(L.edith.settings.avatarImported(n))
            } else {
                toast(L.edith.settings.avatarNoneFound)
            }
        }
    }
    fun pick(slot: EdithAvatar.Slot) {
        pickFor = slot
        try { picker.launch("image/*") } catch (_: Throwable) { pickFor = null; toast(L.edith.settings.avatarNoPicker) }
    }
    fun label(slot: EdithAvatar.Slot) = when (slot) {
        EdithAvatar.Slot.IDLE -> L.edith.settings.avatarIdle
        EdithAvatar.Slot.LISTENING -> L.edith.settings.avatarListening
        EdithAvatar.Slot.THINKING -> L.edith.settings.avatarThinking
        EdithAvatar.Slot.SPEAKING -> L.edith.settings.avatarSpeaking
        EdithAvatar.Slot.ATTENTION -> L.edith.settings.avatarAttention
        EdithAvatar.Slot.BANNER -> L.edith.settings.avatarBanner
    }

    SettingsCardRow {
        SearchableSetting(
            SettingsSection.EDITH_AVATAR, L.edith.settings.customAvatar, hint = L.edith.settings.customAvatarHint,
            keywords = "picture image photo face orb"
        ) {
            SettingsSwitch(L.edith.settings.customAvatar, on, P.avatarEnabled::set, hint = L.edith.settings.customAvatarHint)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EdithAvatar.Slot.entries.forEach { slot ->
                val img = previews[slot]
                val target = when (slot) {
                    EdithAvatar.Slot.IDLE -> Modifier.searchableSetting(SettingsSection.EDITH_AVATAR, L.edith.settings.avatarIdle)
                    EdithAvatar.Slot.LISTENING -> Modifier.searchableSetting(SettingsSection.EDITH_AVATAR, L.edith.settings.avatarListening)
                    EdithAvatar.Slot.THINKING -> Modifier.searchableSetting(SettingsSection.EDITH_AVATAR, L.edith.settings.avatarThinking)
                    EdithAvatar.Slot.SPEAKING -> Modifier.searchableSetting(SettingsSection.EDITH_AVATAR, L.edith.settings.avatarSpeaking)
                    EdithAvatar.Slot.ATTENTION -> Modifier.searchableSetting(SettingsSection.EDITH_AVATAR, L.edith.settings.avatarAttention)
                    EdithAvatar.Slot.BANNER -> Modifier.searchableSetting(SettingsSection.EDITH_AVATAR, L.edith.settings.avatarBanner)
                }
                Column(target.width(84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box {
                        Box(
                            Modifier.size(52.dp).clip(androidx.compose.foundation.shape.CircleShape)
                                .semantics { contentDescription = label(slot) }
                                .border(1.dp, MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.CircleShape)
                                .clickable(enabled = !busy) { if (img != null) menuFor = slot else pick(slot) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (img != null) androidx.compose.foundation.Image(img, null, Modifier.fillMaxSize())
                            else Icon(Icons.Outlined.Add, L.common.add)
                        }
                        AppDropdownMenu(expanded = menuFor == slot, onDismissRequest = { menuFor = null }) {
                            DropdownMenuItem(text = { Text(L.common.change) }, onClick = { menuFor = null; pick(slot) })
                            DropdownMenuItem(text = { Text(L.edith.settings.avatarAdjust) }, onClick = {
                                menuFor = null
                                busy = true
                                scope.launch {
                                    val src = EdithAvatar.loadSource(slot)
                                    busy = false
                                    if (src == null) toast(L.edith.settings.avatarCouldNotRead) else crop = slot to src
                                }
                            })
                            DropdownMenuItem(text = { Text(L.common.remove) }, onClick = {
                                menuFor = null
                                removing = slot
                            })
                        }
                    }
                    Text(label(slot), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        EdithHint(L.edith.settings.avatarSlotsHint)
        if (on && EdithAvatar.Slot.IDLE !in previews) EdithHint(L.edith.settings.avatarNoIdleHint)
        searchDependency(!on || (loaded && previews.isEmpty()), "edith.settings.customAvatar", L.edith.settings.customAvatar) {
            it == "edith.settings.avatarSize"
        }
        if (on && previews.isNotEmpty()) EdithInset {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.searchableSetting(SettingsSection.EDITH_AVATAR, L.edith.settings.avatarSize, keywords = "avatar scale").weight(1f)) {
                    SettingsSlider(L.edith.settings.avatarSize, fill, 0.6f..1f, 0,
                        format = { L.settings.shell.percent((it * 100).roundToInt()) },
                        adjustment = .01f, onChange = P.avatarScale::set)
                }
                Spacer(Modifier.width(12.dp))
                IdleOrb(54.dp, 0, false)
            }
        }
        TextButton(modifier = Modifier.padding(horizontal = 8.dp).searchableSetting(
            SettingsSection.EDITH_AVATAR, L.edith.settings.avatarImportFolder, hint = L.edith.settings.avatarImportFolderHint,
            keywords = "avatar pictures images"
        ), enabled = !busy, onClick = {
            try { folderPicker.launch(null) } catch (_: Throwable) { toast(L.edith.settings.avatarNoPicker) }
        }) { Text(L.edith.settings.avatarImportFolder) }
        EdithHint(L.edith.settings.avatarImportFolderHint)
    }

    removing?.let { slot ->
        AlertDialog(onDismissRequest = { removing = null }, title = { Text(label(slot)) },
            text = { Text(L.settings.assistants.removePicture) },
            confirmButton = { TextButton(onClick = {
                removing = null
                scope.launch { EdithAvatar.remove(slot) }
            }) { Text(L.common.remove) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(L.common.cancel) } })
    }
    crop?.let { (slot, bmp) ->
        AvatarCropDialog(bmp, onDismiss = { crop = null }) { source, round ->
            crop = null
            scope.launch {
                if (EdithAvatar.save(slot, source, round)) {
                    if (!P.avatarEnabled.value) P.avatarEnabled.set(true)
                } else {
                    toast(L.edith.settings.avatarCouldNotSave)
                }
            }
        }
    }
}
