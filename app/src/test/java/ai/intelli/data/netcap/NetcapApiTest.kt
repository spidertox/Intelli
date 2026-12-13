package ai.intelli.data.netcap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NetcapApiTest {

    @Test
    fun sanitizeTlsEntriesDropsNullsAndFormatsIterables() {
        val result = NetFlow.sanitizeTlsEntries(
            listOf(
                "version" to "TLSv1.3",
                "cipher" to null,
                "alpn" to listOf("h2", null, "http/1.1"),
                "resumed" to true
            )
        )

        assertEquals(
            mapOf(
                "version" to "TLSv1.3",
                "alpn" to "h2, http/1.1",
                "resumed" to "true"
            ),
            result
        )
        assertFalse(result.containsKey("cipher"))
        assertFalse(result.values.any { it == "null" })
    }
}
