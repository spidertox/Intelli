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

    // Exception/stack-frame keys whose exact identifiers are needed for PostHog R8 symbolication.
    private val preservedFrameKeys = setOf(
        "map_id",
        "platform",
        "mechanism",
        "type",
        "module",
        "function"
    )

    private val framePathKeys = setOf(
        "filename",
        "abs_path"
    )

    fun sanitizeProperties(properties: MutableMap<String, Any>, packageName: String? = null) {
        val keys = properties.keys.toList()
        for (key in keys) {
            val raw = properties[key] ?: continue
            val sanitized = sanitizeEntry(key, raw, packageName) ?: continue
            properties[key] = sanitized
        }
    }

    private fun sanitizeEntry(key: String?, value: Any?, packageName: String?): Any? {
        if (value is String && key != null) {
            return when (key) {
                in preservedFrameKeys -> value
                in framePathKeys -> TextScrubber.scrubPath(value, packageName)
                in urlKeys -> TextScrubber.scrubUrl(value, packageName)
                else -> TextScrubber.scrub(value, packageName)
            }
        }
        return sanitizeValue(value, packageName)
    }

    private fun sanitizeValue(value: Any?, packageName: String?): Any? = when (value) {
        null -> null
        is String -> TextScrubber.scrub(value, packageName)
        is Map<*, *> -> {
            val out = LinkedHashMap<Any?, Any?>(value.size)
            for ((k, v) in value) {
                out[k] = sanitizeEntry(k as? String, v, packageName)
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
