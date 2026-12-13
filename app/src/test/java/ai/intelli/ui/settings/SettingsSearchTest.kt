package ai.intelli.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {

    private val sampleEntries = listOf(
        SearchableSettingsEntry(
            item = "THEMES",
            title = "Themes",
            subtitle = "Light and dark mode and the theme gallery",
            keywords = settingsKeywordsFor("THEMES")
        ),
        SearchableSettingsEntry(
            item = "APPEARANCE",
            title = "Appearance",
            subtitle = "Text sizes and chat controls",
            keywords = settingsKeywordsFor("APPEARANCE")
        ),
        SearchableSettingsEntry(
            item = "SERVERS",
            title = "Where agents run",
            subtitle = "This phone, bridge, or Ubuntu chroot",
            keywords = settingsKeywordsFor("SERVERS")
        ),
        SearchableSettingsEntry(
            item = "ANTIGRAVITY",
            title = "Antigravity",
            subtitle = "Account, CLI, MCP servers, skills & plugins",
            keywords = settingsKeywordsFor("ANTIGRAVITY")
        ),
        SearchableSettingsEntry(
            item = "NETWORK_INTERCEPTOR",
            title = "Network Interceptor",
            subtitle = "Capture HTTPS traffic and mock responses",
            keywords = settingsKeywordsFor("NETWORK_INTERCEPTOR")
        ),
        SearchableSettingsEntry(
            item = "BACKUPS",
            title = "Backups & Restore",
            subtitle = "Back up the Linux environment",
            keywords = settingsKeywordsFor("BACKUPS")
        )
    )

    @Test
    fun blankQueryReturnsAllEntriesInOriginalOrder() {
        assertEquals(
            listOf("THEMES", "APPEARANCE", "SERVERS", "ANTIGRAVITY", "NETWORK_INTERCEPTOR", "BACKUPS"),
            filterSettingsEntries(sampleEntries, "")
        )
        assertEquals(
            listOf("THEMES", "APPEARANCE", "SERVERS", "ANTIGRAVITY", "NETWORK_INTERCEPTOR", "BACKUPS"),
            filterSettingsEntries(sampleEntries, "   \t  ")
        )
    }

    @Test
    fun matchesTitleAndSubtitleCaseInsensitively() {
        assertEquals(listOf("THEMES"), filterSettingsEntries(sampleEntries, "thEm"))
        assertEquals(listOf("THEMES"), filterSettingsEntries(sampleEntries, "GALLERY"))
        assertEquals(listOf("APPEARANCE"), filterSettingsEntries(sampleEntries, "text size"))
    }

    @Test
    fun matchesSupplementalKeywordsForNestedFeatures() {
        assertEquals(listOf("THEMES"), filterSettingsEntries(sampleEntries, "wallpaper"))
        assertTrue("NETWORK_INTERCEPTOR" in filterSettingsEntries(sampleEntries, "proxy"))
        assertTrue("SERVERS" in filterSettingsEntries(sampleEntries, "ssh"))
        assertTrue("ANTIGRAVITY" in filterSettingsEntries(sampleEntries, "oauth"))
    }

    @Test
    fun multiWordQueryRequiresEveryTokenAcrossFields() {
        assertEquals(
            listOf("NETWORK_INTERCEPTOR"),
            filterSettingsEntries(sampleEntries, "https mitm")
        )
        assertEquals(
            listOf("APPEARANCE"),
            filterSettingsEntries(sampleEntries, "font switcher")
        )
    }

    @Test
    fun respectsVisibleSubsetAndReturnsEmptyForUnknownQuery() {
        val withoutBackups = sampleEntries.filterNot { it.item == "BACKUPS" }
        assertTrue("BACKUPS" !in filterSettingsEntries(withoutBackups, "backup"))
        assertTrue(filterSettingsEntries(sampleEntries, "nonexistent_xyz_setting").isEmpty())
    }
}
