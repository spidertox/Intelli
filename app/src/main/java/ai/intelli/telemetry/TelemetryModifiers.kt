package ai.intelli.telemetry

import android.view.View
import androidx.compose.ui.Modifier
import com.posthog.android.postHogAutocaptureNoCapture
import com.posthog.android.replay.PostHogMaskModifier.postHogMask

/**
 * Redacts this Compose subtree from PostHog Session Replay screenshots and excludes its child
 * interactions from automatic UI event, rage-click, and dead-click capture.
 */
fun Modifier.maskSensitiveTelemetry(): Modifier =
    this.postHogMask().postHogAutocaptureNoCapture()

/**
 * Marks a native Android [View] (such as `TerminalView`) as masked in PostHog Session Replay
 * and excluded from PostHog UI interaction autocapture.
 */
fun View.markTelemetrySensitive() {
    tag = "ph-no-capture"
    setTag(com.posthog.android.R.id.posthog_autocapture_no_capture, true)
}
