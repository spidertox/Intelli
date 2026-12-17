package ai.intelli.telemetry

import ai.intelli.BuildConfig
import ai.intelli.SimpleTelemetryId
import android.app.Application
import android.content.Context
import com.posthog.PersonProfiles
import com.posthog.PostHog
import com.posthog.android.PostHogAndroid
import com.posthog.android.PostHogAndroidConfig
import java.util.UUID

/**
 * Single telemetry, feature-flag, error-tracking, and session-replay entrypoint for Intelli.
 * Safe no-op on unauthorized repacks, `:crash` processes, and debug builds without a debug token.
 */
object IntelliTelemetry {
    @Volatile
    private var initialized = false

    @Synchronized
    fun init(
        application: Application,
        isOfficialRelease: Boolean,
        provenanceMatched: Boolean,
        releaseCertConfigured: Boolean
    ) {
        TelemetryPreference.init(application)
        if (initialized) return

        val resolved = TelemetryConfigPolicy.resolveConfig(
            isDebug = BuildConfig.DEBUG,
            provenanceMatched = provenanceMatched,
            releaseCertConfigured = releaseCertConfigured,
            isOfficialRelease = isOfficialRelease,
            releaseToken = BuildConfig.POSTHOG_PROJECT_TOKEN,
            debugToken = BuildConfig.POSTHOG_DEBUG_PROJECT_TOKEN,
            host = BuildConfig.POSTHOG_HOST,
            applicationId = BuildConfig.APPLICATION_ID,
            apkSuffix = BuildConfig.APK_SUFFIX,
            targetSdk = BuildConfig.APP_TARGET_SDK,
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE
        ) ?: return

        val hashedDeviceId = SimpleTelemetryId.getUniqueUserId(application)
        val stableAnonymousUuid = UUID.nameUUIDFromBytes(hashedDeviceId.toByteArray(Charsets.UTF_8))
        val userEnabled = TelemetryPreference.isEnabled(application)

        val config = PostHogAndroidConfig(
            projectToken = resolved.projectToken,
            host = resolved.host
        ).apply {
            debug = BuildConfig.DEBUG
            optOut = !userEnabled
            captureApplicationLifecycleEvents = true
            captureDeepLinks = true
            captureScreenViews = true
            captureElementInteractions = true
            captureRageClicks = true
            captureDeadClicks = true
            preloadFeatureFlags = true
            sendFeatureFlagEvent = true
            surveys = false
            reuseAnonymousId = true
            getAnonymousId = { stableAnonymousUuid }
            personProfiles = PersonProfiles.IDENTIFIED_ONLY
            setDefaultPersonProperties = true
            errorTrackingConfig.autoCapture = true
            errorTrackingConfig.captureNativeCrashes = true
            sessionReplay = true
            sessionReplayConfig.maskAllTextInputs = true
            sessionReplayConfig.maskAllImages = true
            sessionReplayConfig.captureLogcat = false
            sessionReplayConfig.captureTouches = true
            sessionReplayConfig.throttleDelayMs = 1000L
            sessionReplayConfig.screenshotCompressionQuality = 30
            releaseIdentifier = resolved.releaseIdentifier
            addBeforeSend(IntelliBeforeSend(application.packageName))
        }

        PostHogAndroid.setup(application, config)
        initialized = true
        if (!userEnabled) {
            runCatching { PostHog.optOut() }
        } else if (resolved.isDebugBuild) {
            runCatching { PostHog.register("is_debug", true) }
        }
    }

    fun capture(event: String, properties: Map<String, Any> = emptyMap()) {
        if (!initialized) return
        runCatching {
            PostHog.capture(
                event = event,
                properties = properties.ifEmpty { null }
            )
        }
    }

    fun screen(screenName: String, properties: Map<String, Any> = emptyMap()) {
        if (!initialized) return
        runCatching {
            PostHog.screen(
                screenTitle = screenName,
                properties = properties.ifEmpty { null }
            )
        }
    }

    fun captureException(throwable: Throwable, properties: Map<String, Any> = emptyMap()) {
        if (!initialized) return
        runCatching {
            PostHog.captureException(
                throwable = throwable,
                properties = properties.ifEmpty { null }
            )
        }
    }

    fun addBreadcrumb(message: String, metadata: Map<String, Any> = emptyMap()) {
        if (!initialized) return
        runCatching {
            PostHog.addExceptionStep(
                message = message,
                properties = metadata.ifEmpty { null }
            )
        }
    }

    fun isFeatureEnabled(key: String, defaultValue: Boolean = false): Boolean {
        if (!initialized) return defaultValue
        return runCatching {
            PostHog.isFeatureEnabled(key = key, defaultValue = defaultValue)
        }.getOrDefault(defaultValue)
    }

    fun getFeatureFlag(key: String): Any? {
        if (!initialized) return null
        return runCatching { PostHog.getFeatureFlag(key = key) }.getOrNull()
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        TelemetryPreference.setEnabled(context, enabled)
        if (!initialized) return
        runCatching {
            if (enabled) {
                PostHog.optIn()
                if (BuildConfig.DEBUG) PostHog.register("is_debug", true)
            } else {
                PostHog.optOut()
            }
        }
    }
}
