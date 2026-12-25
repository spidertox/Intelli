package ai.intelli.data.remote

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class IntelliGuideTest {
    private val docs = linkedMapOf(
        "references/app.md" to "## Chat\nChoose a model in the composer.",
        "references/settings.md" to """
            ## Settings → Agents → Claude Code → Permission rules
            - Allowed commands
            ## Settings → Agents → Codex → Permissions
            - Permission mode (search terms: sandbox ask auto)
        """.trimIndent(),
        "SKILL.md" to "# Intelli"
    )

    @Test fun onlyALeadingCommandLoadsTheGuideAndPreservesTheDraft() {
        val typed = "  /Intelli How do I use /compact?\nKeep \"this\" & <that>."
        assertEquals("How do I use /compact?\nKeep \"this\" & <that>.", IntelliGuide.question(typed))
        val outgoing = PromptExpansion.withGuide(typed, "Read ~/guide/SKILL.md")
        assertTrue(outgoing.contains("Read ~/guide/SKILL.md"))
        assertTrue(outgoing.contains("How do I use /compact?"))
        assertEquals(typed, PromptExpansion.collapse(outgoing))
        assertEquals(listOf(2..9), PromptExpansion.commandRanges(typed))
        assertEquals("", IntelliGuide.question("/intelli"))
        for (other in listOf("What is /intelli", "/intelli-test", "/intelli/project", "x/intelli", "/intelli:other")) {
            assertNull(IntelliGuide.question(other))
        }
    }

    @Test fun aPreexistingCustomCommandStillWins() {
        val old = CustomSlashCommand("intelli", expansion = "old command")
        CustomSlashCommands.commands.add(old)
        try {
            assertNull(IntelliGuide.question("/intelli hello"))
            assertTrue(PromptExpansion.expand("/intelli hello").contains(old.expansion))
        } finally {
            CustomSlashCommands.commands.remove(old)
        }
    }

    @Test fun offlineAnswerIncludesTheCorrectAgentPathWithinBudget() {
        val excerpt = IntelliGuide.excerpts(docs, "Where is the Codex sandbox?", 275)
        assertTrue(excerpt.contains("Settings → Agents → Codex → Permissions"))
        assertTrue(excerpt.contains("Permission mode"))
        assertFalse(excerpt.contains("Claude Code"))
        assertTrue(excerpt.length <= 275)
    }

    @Test fun documentsAndVerifiedPathsLastOnlyForThisProcessAndHost() = runBlocking {
        val cache = IntelliGuide.ProcessCache()
        assertSame(docs, cache.files { docs })
        assertSame(docs, cache.files { error("assets already loaded") })
        assertEquals("phone", cache.path("phone") { "phone" })
        assertEquals("pc", cache.path("pc") { "pc" })
        assertEquals("phone", cache.path("phone") { error("already published") })
        val restarted = IntelliGuide.ProcessCache()
        assertEquals("updated", restarted.path("phone") { "updated" })
    }

    @Test fun overlappingRequestsShareTheFirstSuccessfulSync() = runBlocking {
        val cache = IntelliGuide.ProcessCache()
        val ready = CompletableDeferred<String>()
        val first = async(start = CoroutineStart.UNDISPATCHED) { cache.path("pc") { ready.await() } }
        val second = async(start = CoroutineStart.UNDISPATCHED) { cache.path("pc") { error("duplicate sync") } }
        ready.complete("verified")
        assertEquals("verified", first.await())
        assertEquals("verified", second.await())
    }

    @Test fun failedAndCancelledSyncsCanBeRetried() = runBlocking {
        val cache = IntelliGuide.ProcessCache()
        assertNull(cache.path("pc") { null })
        val pending = async(start = CoroutineStart.UNDISPATCHED) {
            cache.path("pc") { kotlinx.coroutines.awaitCancellation() }
        }
        pending.cancelAndJoin()
        assertEquals("ready", cache.path("pc") { "ready" })
    }

    @Test fun publishReusesFilesRepairsMissingReferencesAndIsolatesVersions() = runBlocking {
        val disk = mutableMapOf<String, String>()
        var writes = 0
        suspend fun sync() = IntelliGuide.publish(docs, { path, _ -> disk[path] }) { path, text ->
            writes++
            disk[path] = text
            true
        }
        val skill = requireNotNull(sync())
        assertTrue(skill.startsWith("~/.intelli/guides/") && skill.endsWith("/intelli/SKILL.md"))
        assertEquals(skill, sync())
        assertEquals(3, writes)
        disk.remove(skill.substringBeforeLast('/') + "/references/app.md")
        assertEquals(skill, sync())
        assertEquals(4, writes)
        docs["references/settings.md"] = "A new setting"
        assertNotEquals(skill, requireNotNull(sync()))
        assertEquals(6, disk.size)
    }

    @Test fun neverAdvertiseAnUnreadableOrConflictingPath() = runBlocking {
        assertNull(IntelliGuide.publish(docs, { _, _ -> null }) { _, _ -> true })
        assertNull(IntelliGuide.publish(docs, { _, _ -> null }) { _, _ -> false })
        assertNull(IntelliGuide.publish(docs, { _, _ -> "other data" }) { _, _ -> error("must not overwrite") })
    }
}
