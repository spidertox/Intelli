package ai.intelli.telemetry

import ai.intelli.crash.TextScrubber
import com.posthog.PostHogBeforeSend
import com.posthog.PostHogEvent

/**
 * Pure-Kotlin sanitization rules applied before any PostHog event is queued or transmitted:
 * strips OAuth/query tokens from URL properties and redacts secrets, paths, emails, and IPs
 * inside `$exception_list`, breadcrumbs, and string properties.
 */
object IntelliTelemetrySanitizer {
    private val urlKeys = setOf(
        "\$current_url",
        "\$deeplink_url",
        "\$referrer",
        "\$referring_domain",
        "url",
        "referrer"
    )

    fun sanitizeProperties(properties: MutableMap<String, Any>, packageName: String? = null) {
        val keys = properties.keys.toList()
        for (key in keys) {
            val raw = properties[key] ?: continue
            val sanitized: Any = if (key in urlKeys && raw is String) {
                TextScrubber.stripUrlSecrets(raw)
            } else {
                sanitizeValue(raw, packageName) ?: continue
            }
            properties[key] = sanitized
        }
    }

    private fun sanitizeValue(value: Any?, packageName: String?): Any? = when (value) {
        null -> null
        is String -> TextScrubber.scrub(value, packageName)
        is Map<*, *> -> {
            val out = LinkedHashMap<Any?, Any?>(value.size)
            for ((k, v) in value) {
                val keyStr = k as? String
                out[k] = if (keyStr != null && keyStr in urlKeys && v is String) {
                    TextScrubber.stripUrlSecrets(v)
                } else {
                    sanitizeValue(v, packageName)
                }
            }
            out
        }
        is Iterable<*> -> value.map { sanitizeValue(it, packageName) }
        is Array<*> -> value.map { sanitizeValue(it, packageName) }
        else -> value
    }
}

/** PostHog [PostHogBeforeSend] adapter wiring [IntelliTelemetrySanitizer] into every outgoing event. */
class IntelliBeforeSend(private val packageName: String) : PostHogBeforeSend {
    override fun run(event: PostHogEvent): PostHogEvent {
        runCatching {
            event.properties?.let { IntelliTelemetrySanitizer.sanitizeProperties(it, packageName) }
        }
        return event
    }
}
