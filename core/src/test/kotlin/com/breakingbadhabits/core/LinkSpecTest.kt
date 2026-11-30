package com.breakingbadhabits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class LinkSpecTest {
    @Test fun `links written by earlier versions decode as before`() {
        assertEquals(LinkSpec.Web("https://darebee.com"), LinkSpec.decode("https://darebee.com"))
        assertEquals(LinkSpec.App("com.duolingo"), LinkSpec.decode("app:com.duolingo"))
        assertEquals(
            LinkSpec.App("com.cronometer.android.gold", "https://cronometer.com"),
            LinkSpec.decode("app:com.cronometer.android.gold|https://cronometer.com"),
        )
        // A bare site with no scheme was always passed through untouched.
        assertEquals(LinkSpec.Web("darebee.com"), LinkSpec.decode("  darebee.com "))
    }

    @Test fun `old links encode back to exactly what was stored`() {
        listOf(
            "https://darebee.com",
            "app:com.duolingo",
            "app:com.duolingo|https://www.duolingo.com/learn",
            "app:com.youneedabudget.evergreen.app|https://app.ynab.com",
        ).forEach { assertEquals(it, LinkSpec.decode(it).encode()) }
    }

    @Test fun `nothing decodes to none and encodes to null`() {
        assertEquals(LinkSpec.None, LinkSpec.decode(null))
        assertEquals(LinkSpec.None, LinkSpec.decode("   "))
        assertEquals(LinkSpec.None, LinkSpec.decode("app:"))
        assertEquals(LinkSpec.None, LinkSpec.decode("yt:"))
        assertNull(LinkSpec.None.encode())
        assertNull(LinkSpec.Web(" ").encode())
    }

    @Test fun `video pickers round trip with and without a length`() {
        listOf(
            LinkSpec.VideoPicker("@yogawithadriene"),
            LinkSpec.VideoPicker("@yogawithadriene", VideoLength.TWENTY),
            LinkSpec.VideoPicker("@someone", VideoLength.SIXTY_PLUS),
            LinkSpec.VideoPicker("@someone", VideoLength.ANY),
            LinkSpec.VideoPicker("UCabcdefghijklmnopqrstuv", VideoLength.TEN),
        ).forEach { assertEquals(it, LinkSpec.decode(it.encode())) }
        assertEquals("yt:@yogawithadriene|20", LinkSpec.VideoPicker("@yogawithadriene", VideoLength.TWENTY).encode())
        assertEquals("yt:@yogawithadriene", LinkSpec.VideoPicker("yogawithadriene").encode())
    }

    @Test fun `an unknown length is dropped, not the picker`() {
        assertEquals(LinkSpec.VideoPicker("@yogawithadriene", null), LinkSpec.decode("yt:@yogawithadriene|17"))
    }

    @Test fun `channels are read from handles, names, ids and addresses`() {
        assertEquals("@yogawithadriene", YouTubeChannel.normalize("@yogawithadriene"))
        assertEquals("@yogawithadriene", YouTubeChannel.normalize("yogawithadriene"))
        assertEquals("@yogawithadriene", YouTubeChannel.normalize("https://www.youtube.com/@yogawithadriene/videos"))
        assertEquals("@yogawithadriene", YouTubeChannel.normalize("m.youtube.com/@yogawithadriene?si=x"))
        assertEquals("@yogawithadriene", YouTubeChannel.normalize("https://youtube.com/user/yogawithadriene"))
        val id = "UCabcdefghijklmnopqrstuv"
        assertEquals(id, YouTubeChannel.normalize("https://www.youtube.com/channel/$id"))
        assertEquals(id, YouTubeChannel.normalize(id))
        assertNull(YouTubeChannel.normalize(""))
        assertNull(YouTubeChannel.normalize("not a channel!"))
    }

    @Test fun `channel lookups try the handle first, then the old username`() {
        assertEquals(
            listOf("forHandle" to "@yogawithadriene", "forUsername" to "yogawithadriene"),
            YouTubeChannel.lookups("@yogawithadriene"),
        )
        assertEquals(listOf("id" to "UCabcdefghijklmnopqrstuv"), YouTubeChannel.lookups("UCabcdefghijklmnopqrstuv"))
        assertEquals("https://www.youtube.com/@yogawithadriene", YouTubeChannel.url("@yogawithadriene"))
        assertEquals("https://www.youtube.com/channel/UCabcdefghijklmnopqrstuv", YouTubeChannel.url("UCabcdefghijklmnopqrstuv"))
    }

    @Test fun `piano and yoga quests with no link get a suggestion`() {
        assertEquals(KnownLinks.PIANOTE, KnownLinks.suggestion("Piano practice", null)?.link)
        assertEquals(KnownLinks.PIANOTE, KnownLinks.suggestion("PIANO", "")?.link)
        assertEquals(KnownLinks.YOGA_WITH_ADRIENE, KnownLinks.suggestion("Yoga", null)?.link)
        assertNull(KnownLinks.suggestion("Piano practice", "https://example.com"))
        assertNull(KnownLinks.suggestion("Brush teeth", null))
        assertEquals(LinkSpec.App("com.drumeo", "https://www.pianote.com"), LinkSpec.decode(KnownLinks.PIANOTE))
        assertEquals(listOf("com.pianote2"), KnownLinks.alsoTry("com.drumeo"))
    }

    @Test fun `the starter piano and yoga quests carry their links`() {
        val starters = StarterHabits.list(LocalDate.of(2026, 1, 5))
        assertEquals(KnownLinks.PIANOTE, starters.first { it.name == "Piano practice" }.link)
        val yoga = LinkSpec.decode(starters.first { it.name == "Yoga" }.link)
        assertEquals(LinkSpec.VideoPicker("@yogawithadriene"), yoga)
    }

    @Test fun `every known app decodes to an app or site`() {
        KnownLinks.apps.forEach {
            val spec = LinkSpec.decode(it.link)
            assertTrue(it.name, spec is LinkSpec.App || spec is LinkSpec.Web)
            assertEquals(it.link, spec.encode())
        }
    }
}

class VideoPickTest {
    private fun v(id: String, minutes: Int) = Video(id, "Video $id", minutes * 60)

    @Test fun `iso durations parse`() {
        assertEquals(24 * 60 + 10, IsoDuration.seconds("PT24M10S"))
        assertEquals(3723, IsoDuration.seconds("PT1H2M3S"))
        assertEquals(45 * 60, IsoDuration.seconds("PT45M"))
        assertEquals(7, IsoDuration.seconds("PT7S"))
        assertEquals(3600, IsoDuration.seconds("PT1H"))
        assertEquals(0, IsoDuration.seconds("P0D"))
        assertEquals(86_400 + 2 * 3600, IsoDuration.seconds("P1DT2H"))
        assertEquals(7 * 86_400, IsoDuration.seconds("P1W"))
        assertEquals(12, IsoDuration.seconds("PT12.5S"))
    }

    @Test fun `garbage durations are null`() {
        listOf("", "P", "PT", "24:10", "PT-5M", "1H", "PTXM").forEach { assertNull(it, IsoDuration.seconds(it)) }
    }

    @Test fun `length bands`() {
        assertTrue(VideoLength.TWENTY.fits(15 * 60))
        assertTrue(VideoLength.TWENTY.fits(25 * 60))
        assertFalse(VideoLength.TWENTY.fits(26 * 60))
        assertTrue(VideoLength.SIXTY_PLUS.fits(3 * 3600))
        assertFalse(VideoLength.ANY.fits(30))
        assertFalse(VideoLength.ANY.fits(0))
        assertEquals("15–25 min", VideoLength.TWENTY.band)
        assertEquals(VideoLength.SIXTY_PLUS, VideoLength.fromKey("60+"))
        assertNull(VideoLength.fromKey("17"))
    }

    @Test fun `a pick fits the band and is the same for the same seed`() {
        val videos = (1..40).map { v("v$it", it * 2) }
        val a = VideoPick.pick(videos, VideoLength.TWENTY, emptyList(), Random(7))!!
        val b = VideoPick.pick(videos, VideoLength.TWENTY, emptyList(), Random(7))!!
        assertEquals(a, b)
        assertTrue(VideoLength.TWENTY.fits(a.seconds))
    }

    @Test fun `recent picks are avoided while there are others`() {
        val videos = (1..12).map { v("v$it", 20) }
        val recent = (1..10).map { "v$it" }
        repeat(50) { seed ->
            val pick = VideoPick.pick(videos, VideoLength.TWENTY, recent, Random(seed))!!
            assertTrue(pick.id == "v11" || pick.id == "v12")
        }
    }

    @Test fun `when every fit is recent, anything but the last pick`() {
        val videos = listOf(v("a", 20), v("b", 20))
        repeat(20) { seed ->
            assertEquals("b", VideoPick.pick(videos, VideoLength.TWENTY, listOf("a", "b"), Random(seed))!!.id)
        }
        // Only one video fits: it comes back rather than nothing.
        assertEquals("a", VideoPick.pick(listOf(v("a", 20)), VideoLength.TWENTY, listOf("a"), Random(1))!!.id)
    }

    @Test fun `nothing fits gives null`() {
        assertNull(VideoPick.pick(listOf(v("a", 5)), VideoLength.SIXTY_PLUS, emptyList(), Random(1)))
        assertNull(VideoPick.pick(emptyList(), VideoLength.ANY, emptyList(), Random(1)))
    }

    @Test fun `remember keeps the newest ten without repeats`() {
        var recent = emptyList<String>()
        (1..15).forEach { recent = VideoPick.remember(recent, "v$it") }
        assertEquals(10, recent.size)
        assertEquals("v15", recent.first())
        recent = VideoPick.remember(recent, "v10")
        assertEquals("v10", recent.first())
        assertEquals(10, recent.size)
        assertEquals(1, recent.count { it == "v10" })
    }

    @Test fun `a list is refreshed weekly`() {
        val day = 24L * 60 * 60 * 1000
        assertFalse(VideoPick.stale(0, 6 * day))
        assertTrue(VideoPick.stale(0, 7 * day))
        assertTrue(VideoPick.stale(10 * day, 9 * day))
    }

    @Test fun `clock labels`() {
        assertEquals("8:05", VideoPick.clock(485))
        assertEquals("24:10", VideoPick.clock(1450))
        assertEquals("1:02:03", VideoPick.clock(3723))
        assertNotEquals("", VideoPick.clock(0))
    }
}
