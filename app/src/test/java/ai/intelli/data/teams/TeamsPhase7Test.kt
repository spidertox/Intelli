package ai.intelli.data.teams

import ai.intelli.data.teams.share.PlanMember
import ai.intelli.data.teams.share.PlanRoutine
import ai.intelli.data.teams.share.PlanTeam
import ai.intelli.data.teams.share.TeamPlan
import ai.intelli.data.teams.share.TeamShare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TeamsPhase7Test {
    private val plan = TeamPlan(
        teams = listOf(PlanTeam("Dev squad", "Builds features", "Maya", listOf("Maya", "Theo"), notes = "- Every API change gets a review")),
        members = listOf(
            PlanMember("Maya", role = "Lead", soul = "You lead.\nShort updates.", agent = "CLAUDE", model = "haiku", look = MemberLook(pet = "GEMMY", colorSet = 2)),
            PlanMember("Theo", role = "Developer", soul = "You write code.", agent = "CODEX", self = "- I test first")
        ),
        routines = listOf(PlanRoutine("Maya", "Morning summary", "weekdays 09:00", "Summarise yesterday's work."))
    )

    @Test fun exportReadsBackTheSame() {
        val md = TeamShare.toMarkdown("Dev squad", plan)
        assertTrue(md.startsWith("---\nintelli-team: 1\nname: Dev squad\n"))
        assertTrue(md.contains("### Maya · Lead"))
        assertTrue(md.contains("```json intelli-team"))
        assertEquals(plan, TeamShare.parse(md).getOrThrow())
        // Windows line ends and a bare JSON file read too
        assertEquals(plan, TeamShare.parse(md.replace("\n", "\r\n")).getOrThrow())
        assertEquals(plan, TeamShare.parse(TeamJson.encodeToString(TeamPlan.serializer(), plan)).getOrThrow())
    }

    @Test fun badFilesAreRefused() {
        assertTrue(TeamShare.parse("# just a note").isFailure)
        assertTrue(TeamShare.parse("---\nintelli-team: 2\n---\n```json intelli-team\n{\"version\":2,\"members\":[{\"name\":\"A\"}]}\n```").isFailure)
        assertTrue(TeamShare.parse("```json intelli-team\n{\"members\":[]}\n```").isFailure)
    }
}
