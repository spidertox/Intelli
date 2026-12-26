package ai.intelli.ui.chat

import ai.intelli.data.edith.EdithController
import ai.intelli.theme.AppFontScale
import ai.intelli.ui.opencode.OpenCodeSettingsPage
import ai.intelli.ui.opencode.OpenCodeUiEvents
import ai.intelli.ui.settings.SettingsSection
import ai.intelli.ui.settings.navigation.SettingsLaunch
import ai.intelli.ui.settings.navigation.SettingsRoute
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.flow.collect

/** Home links, setup and the external pet target Main. Edith and reconnect target
 * the focused window. In-window buttons address their own navigator directly. */
@Composable
internal fun ChatSettingsRequests(
    vm: ChatViewModel,
    visible: Boolean,
    floating: Boolean,
    onLaunch: (SettingsLaunch) -> Unit
) {
    val launch by rememberUpdatedState(onLaunch)
    val window = LocalWindowInfo.current
    val context = LocalContext.current
    LaunchedEffect(context) {
        if (AppFontScale.consumeReopenSettings(context)) launch(SettingsLaunch(SettingsSection.APPEARANCE))
    }

    val edith by EdithController.settingsRequest.collectAsState()
    val pending by vm.requestedSettingsSection.collectAsState()
    val canReceive = visible && window.isWindowFocused
    LaunchedEffect(canReceive, edith, pending) {
        if (canReceive) {
            val name = edith
            if (name != null && EdithController.consumeSettingsRequest(name)) launch(SettingsLaunch.named(name))
            val request = pending
            if (!floating && request != null && vm.consumeRequestedSettingsSection(request)) launch(request)
        }
    }
    // Reconnect in Settings on an OpenCode error card.
    LaunchedEffect(visible, window) {
        if (visible) OpenCodeUiEvents.openProviders.collect {
            if (window.isWindowFocused) launch(SettingsLaunch(SettingsRoute.OpenCode(OpenCodeSettingsPage.PROVIDERS)))
        }
    }
}
