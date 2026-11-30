package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY

class CodecAndReleasesTest {
    @Test fun `the old meal-count rule decodes as the food diary`() {
        assertEquals(AutoRule.FoodDiaryComplete, HabitCodec.decodeAutoRule("meals"))
    }

    @Test fun `schedules round trip`() {
        listOf(Schedule.Daily, Schedule.UntilDone, Schedule.Weekly(setOf(THURSDAY, SUNDAY))).forEach {
            assertEquals(it, HabitCodec.decodeSchedule(HabitCodec.encode(it)))
        }
        assertEquals("weekly:THU,SUN", HabitCodec.encode(Schedule.Weekly(setOf(SUNDAY, THURSDAY))))
    }

    @Test fun `auto rules round trip`() {
        listOf(
            AutoRule.None, AutoRule.WeightLogged, AutoRule.FoodDiaryComplete, AutoRule.Steps(8000),
            AutoRule.CaloriesAtMost(2100), AutoRule.Exercise(setOf(ExerciseKind.YOGA, ExerciseKind.PILATES)),
        ).forEach { assertEquals(it, HabitCodec.decodeAutoRule(HabitCodec.encode(it))) }
    }

    @Test fun `garbage decodes to safe defaults`() {
        assertEquals(Schedule.Daily, HabitCodec.decodeSchedule("weekly:"))
        assertEquals(Schedule.Daily, HabitCodec.decodeSchedule("whenever"))
        assertEquals(AutoRule.None, HabitCodec.decodeAutoRule("steps:lots"))
        assertEquals(AutoRule.None, HabitCodec.decodeAutoRule("exercise:JUGGLING"))
        assertEquals(Stat.DISCIPLINE, HabitCodec.decodeStat("CHARISMA"))
    }

    @Test fun `schedule descriptions match finch`() {
        assertEquals("daily", HabitCodec.describe(Schedule.Daily))
        assertEquals("weekly on Thu, Sun", HabitCodec.describe(Schedule.Weekly(setOf(SUNDAY, THURSDAY))))
        assertEquals("weekly on Mon", HabitCodec.describe(Schedule.Weekly(setOf(MONDAY))))
    }

    @Test fun `update check`() {
        assertEquals(UpdateAvailability.UP_TO_DATE, UpdateCheck.evaluate(10, null))
        assertEquals(UpdateAvailability.UP_TO_DATE, UpdateCheck.evaluate(10, 10))
        assertEquals(UpdateAvailability.AVAILABLE, UpdateCheck.evaluate(10, 11))
        assertEquals(UpdateAvailability.DISMISSED, UpdateCheck.evaluate(10, 11, 11))
        assertEquals(UpdateAvailability.AVAILABLE, UpdateCheck.evaluate(10, 12, 11))
    }

    @Test fun `apk asset choice`() {
        assertEquals("a.apk", ReleaseAssets.pickApkName(listOf("a.apk", "latest.json"), "a.apk"))
        assertEquals("a.apk", ReleaseAssets.pickApkName(listOf("a.apk", "latest.json"), "gone.apk"))
        assertNull(ReleaseAssets.pickApkName(listOf("a.apk", "b.apk")))
    }

    private val parse: (String) -> PreviewBuilds.Meta? = { json ->
        // A tiny stand-in for the app's JSON decoder: enough to read builtAt and title.
        fun field(name: String) = Regex("\"$name\":\"([^\"]*)\"").find(json)?.groupValues?.get(1).orEmpty()
        if (!json.trim().startsWith("{") || !json.trim().endsWith("}")) null
        else PreviewBuilds.Meta(title = field("title"), builtAt = field("builtAt"), branch = field("branch"))
    }

    private fun release(pr: Int, builtAt: String, title: String = "Feature $pr", apk: Boolean = true) =
        PreviewBuilds.ReleaseSummary(
            tag = "preview-pr-$pr",
            body = "notes\n<!-- preview-meta {\"title\":\"$title\",\"builtAt\":\"$builtAt\"} -->",
            webUrl = "https://example/$pr",
            assets = if (apk) listOf(PreviewBuilds.Asset("BBH-lab-pr$pr.apk", "https://api/$pr")) else emptyList(),
        )

    @Test fun `preview list keeps installable previews, newest first`() {
        val builds = PreviewBuilds.from(
            listOf(
                release(3, "2026-11-29T10:00:00Z"),
                release(5, "2026-11-29T12:00:00Z"),
                release(6, "2026-11-29T13:00:00Z", apk = false),
                PreviewBuilds.ReleaseSummary("v1.0.40", assets = listOf(PreviewBuilds.Asset("x.apk", "u"))),
            ),
            parse, currentPr = 3,
        )
        assertEquals(listOf(5, 3), builds.map { it.pr })
        assertTrue(builds.last().isCurrent)
        assertEquals("Feature 5", builds.first().label)
    }

    @Test fun `missing or broken metadata still yields a row`() {
        val r = PreviewBuilds.ReleaseSummary("preview-pr-9", "<!-- preview-meta {oops -->",
            assets = listOf(PreviewBuilds.Asset("a.apk", "u")))
        assertEquals("PR #9", PreviewBuilds.from(listOf(r), parse).single().label)
    }

    @Test fun `tags must be preview-pr digits`() {
        assertEquals(42, PreviewBuilds.prNumberOf("preview-pr-42"))
        assertNull(PreviewBuilds.prNumberOf("preview-pr-old"))
        assertNull(PreviewBuilds.prNumberOf("v1.0.3"))
    }

    @Test fun `unseen builds are those built after the last look`() {
        val builds = PreviewBuilds.from(
            listOf(release(3, "2026-11-29T10:00:00Z"), release(5, "2026-11-29T12:00:00Z")), parse)
        assertEquals(listOf(5), PreviewBuilds.unseen(builds, "2026-11-29T11:00:00Z").map { it.pr })
        assertEquals(2, PreviewBuilds.unseen(builds, "").size)
    }

    @Test fun `lab version names carry the pr`() {
        assertEquals(12, PreviewBuilds.prInVersionName("1.0.41-pr12-fast"))
        assertEquals(12, PreviewBuilds.prInVersionName("1.0.41-pr12"))
        assertNull(PreviewBuilds.prInVersionName("1.0.41"))
        assertNull(PreviewBuilds.prInVersionName(null))
    }
}
