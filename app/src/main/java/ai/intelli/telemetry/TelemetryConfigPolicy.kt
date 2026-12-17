package ai.intelli.telemetry

/** Resolved PostHog runtime settings produced only when provenance and token gates pass. */
data class ResolvedTelemetryConfig(
    val projectToken: String,
    val host: String,
    val releaseIdentifier: String,
    val isDebugBuild: Boolean
)

/**
 * Pure-Kotlin gatekeeper for telemetry configuration: isolates debug builds from production quotas,
 * disables telemetry on unofficial release repacks, and constructs variant-unique R8 map identifiers.
 */
object TelemetryConfigPolicy {
    private const val DEFAULT_OT_TARGET_SDK = 28

    fun resolveConfig(
        isDebug: Boolean,
        provenanceMatched: Boolean,
        releaseCertConfigured: Boolean,
        isOfficialRelease: Boolean,
        releaseToken: String,
        debugToken: String,
        host: String,
        applicationId: String,
        apkSuffix: String,
        targetSdk: Int,
        versionName: String,
        versionCode: Int
    ): ResolvedTelemetryConfig? {
        if (!provenanceMatched || !releaseCertConfigured) return null

        val trimmedHost = host.trim()
        if (trimmedHost.isEmpty()) return null

        val selectedToken = if (isDebug) {
            debugToken.trim()
        } else {
            if (!isOfficialRelease) return null
            releaseToken.trim()
        }
        if (selectedToken.isEmpty()) return null

        return ResolvedTelemetryConfig(
            projectToken = selectedToken,
            host = trimmedHost,
            releaseIdentifier = formatReleaseIdentifier(
                applicationId = applicationId,
                apkSuffix = apkSuffix,
                targetSdk = targetSdk,
                versionName = versionName,
                versionCode = versionCode
            ),
            isDebugBuild = isDebug
        )
    }

    fun formatReleaseIdentifier(
        applicationId: String,
        apkSuffix: String,
        targetSdk: Int,
        versionName: String,
        versionCode: Int
    ): String {
        val sdkSuffix = if (targetSdk != DEFAULT_OT_TARGET_SDK) "-sdk$targetSdk" else ""
        return "${applicationId}${apkSuffix}${sdkSuffix}@${versionName}+${versionCode}"
    }
}
