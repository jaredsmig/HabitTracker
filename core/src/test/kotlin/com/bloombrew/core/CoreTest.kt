package com.bloombrew.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfilesTest {
    @Test fun aidenSanitizeSnapsEverythingIntoFellowRanges() {
        val p = AidenProfile(
            title = "Café Ñandú — Señor’s \"Best\" Gesha Lot #7 with an absurdly long name attached",
            ratio = 21.3, bloomRatio = 0.4, bloomDuration = 300, bloomTemperature = 101.2,
            ssPulsesNumber = 12, ssPulsesInterval = 2, ssPulseTemperatures = listOf(93.26),
            batchPulsesNumber = 0, batchPulsesInterval = 99, batchPulseTemperatures = emptyList(),
        ).sanitized()
        assertEquals(20.0, p.ratio, 0.0)
        assertEquals(1.0, p.bloomRatio, 0.0)
        assertEquals(120, p.bloomDuration)
        assertEquals(99.0, p.bloomTemperature, 0.0)
        assertEquals(10, p.ssPulsesNumber)
        assertEquals(5, p.ssPulsesInterval)
        assertEquals(10, p.ssPulseTemperatures.size)
        assertEquals(93.5, p.ssPulseTemperatures.first(), 0.0)
        assertEquals(1, p.batchPulsesNumber)
        assertEquals(1, p.batchPulseTemperatures.size)
        assertTrue(p.title.length <= 50)
        assertTrue(p.title, p.title.matches(Regex("""[A-Za-z0-9 !@#$%&*\-+?/.,:)(]+""")))
        assertTrue(p.title.startsWith("Cafe Nandu - Senor-s Best Gesha"))
    }

    @Test fun espressoSanitizeRespectsMachineLimitsAndNullsPreInfusionWhenOff() {
        val p = EspressoProfile(
            title = "x", temperature = 96.0, dose = 40.0, ratio = 7.0, grindSize = 12.0,
            preInfusionEnabled = false,
            infusion = List(12) { InfusionStage(200.0, 11.0) },
            decliningTemp = "maybe",
        ).sanitized()
        assertEquals(94.0, p.temperature, 0.0)
        assertEquals(30.0, p.dose, 0.0)
        assertEquals(5.0, p.ratio, 0.0)
        assertEquals(10.0, p.grindSize, 0.0)
        assertNull(p.preInfusionHoldPressure)
        assertNull(p.preInfusionDuration)
        assertEquals(10, p.infusion.size)
        assertEquals(120.0, p.infusion.first().duration, 0.0)
        assertEquals(9.0, p.infusion.first().pressure, 0.0)
        assertEquals("off", p.decliningTemp)
        assertEquals("custom", p.folder)
    }
}

class DesignerTest {
    private fun facts(roast: String, process: String = "washed", alt: Int? = 1800, decaf: Boolean = false) =
        CoffeeFacts(Roast.parse(roast), Process.parse(process), alt, decaf)

    @Test fun lighterRoastsBrewHotterAndLonger() {
        val light = Designer.aiden("a", facts("light")).profile
        val dark = Designer.aiden("a", facts("dark")).profile
        assertTrue(light.ssPulseTemperatures.first() > dark.ssPulseTemperatures.first() + 5)
        assertTrue(light.ratio > dark.ratio)
        assertTrue(light.ssPulsesNumber > dark.ssPulsesNumber)
        // Rising temperatures for light, falling for dark.
        assertTrue(light.ssPulseTemperatures.last() >= light.ssPulseTemperatures.first())
        assertTrue(dark.ssPulseTemperatures.last() < dark.ssPulseTemperatures.first())
    }

    @Test fun naturalsAndDecafsRunCooler() {
        val washed = Designer.aiden("a", facts("light", "washed")).profile.bloomTemperature
        val natural = Designer.aiden("a", facts("light", "natural")).profile.bloomTemperature
        val decaf = Designer.aiden("a", facts("light", "washed", decaf = true)).profile.bloomTemperature
        assertTrue(natural < washed)
        assertTrue(decaf < natural)
    }

    @Test fun everyDesignIsAlreadyValidForFellow() {
        for (roast in Roast.entries) for (process in Process.entries) for (alt in listOf(null, 900, 2300)) {
            val f = CoffeeFacts(roast, process, alt)
            val a = Designer.aiden("t", f).profile
            assertEquals(a, a.sanitized())
            val e = Designer.espresso("t", "r", f).profile
            assertEquals(e, e.sanitized())
            assertTrue(e.temperature <= 94.0)
        }
    }

    @Test fun espressoLightGetsLongerSoakAndRatioThanDark() {
        val light = Designer.espresso("t", null, facts("light")).profile
        val dark = Designer.espresso("t", null, facts("dark")).profile
        assertTrue((light.preInfusionDuration ?: 0.0) > (dark.preInfusionDuration ?: 0.0))
        assertTrue(light.ratio > dark.ratio)
        assertEquals("on", dark.decliningTemp)
    }

    @Test fun roastAndProcessParsing() {
        assertEquals(Roast.MEDIUM_LIGHT, Roast.parse("Medium-Light"))
        assertEquals(Roast.MEDIUM_DARK, Roast.parse("medium dark"))
        assertEquals(Roast.LIGHT, Roast.parse("Light"))
        assertEquals(Roast.DARK, Roast.parse("French roast"))
        assertEquals(Process.ANAEROBIC, Process.parse("Anaerobic Natural"))
        assertEquals(Process.HONEY, Process.parse("Red Honey"))
        assertEquals(Process.WASHED, Process.parse("Fully Washed"))
    }
}

class CoffeeEntryTest {
    @Test fun roundTripsAndTracksWhatIsNeeded() {
        val e = CoffeeEntry(id = CoffeeEntry.idFor("Onyx Coffee Lab", "Ethiopia Guji Hambela"), roaster = "Onyx Coffee Lab", name = "Ethiopia Guji Hambela")
        assertEquals("onyx-coffee-lab-ethiopia-guji-hambela", e.id)
        assertTrue(e.needsDesign)
        val back = CoffeeEntry.parse(e.encode())
        assertEquals(e, back)
        val designed = e.copy(
            aiden = AidenResult(ProfileSource.CLAUDE, Designer.aiden("t", e.toFacts()).profile),
            espresso = EspressoResult(ProfileSource.FELLOW, Designer.espresso("t", null, e.toFacts()).profile, link = "https://brew.link/p/abc/espresso"),
        )
        assertFalse(designed.needsDesign)
        assertTrue(designed.needsSaving) // the Aiden one has no link yet
        assertTrue(designed.copy(redo = true).needsDesign)
    }

    @Test fun mergeKeepsClaudesDesignAndThePhonesLinks() {
        val facts = CoffeeFacts()
        val starter = AidenResult(ProfileSource.STARTER, Designer.aiden("t", facts).profile, "s", designedAt = "2026-01-01T00:00:00Z")
        val claude = AidenResult(ProfileSource.CLAUDE, Designer.aiden("t", facts).profile.copy(ratio = 17.0), "c", designedAt = "2026-01-02T00:00:00Z")
        val esp = EspressoResult(ProfileSource.FELLOW, Designer.espresso("t", null, facts).profile, "f", link = "https://brew.link/p/x/espresso", designedAt = "2026-01-01T00:00:00Z")
        val phone = CoffeeEntry(id = "a", aiden = starter, espresso = esp, feedback = "sour", updatedAt = "2026-01-01T00:00:00Z")
        val repo = CoffeeEntry(id = "a", aiden = claude, espresso = esp.copy(link = null), research = "found it", updatedAt = "2026-01-02T00:00:00Z")
        val m = phone.mergedWith(repo)
        assertEquals(ProfileSource.CLAUDE, m.aiden?.source)
        assertEquals("https://brew.link/p/x/espresso", m.espresso?.link)
        assertEquals("found it", m.research)
        assertEquals("sour", m.feedback)
        // A redo the phone asked for after Claude's last run survives.
        val asked = phone.copy(redo = true, updatedAt = "2026-01-03T00:00:00Z")
        assertTrue(asked.mergedWith(repo).redo)
    }

    @Test fun toleratesUnknownFieldsFromNewerVersions() {
        val e = CoffeeEntry.parse("""{"id":"x","name":"Y","somethingNew":42,"aiden":null}""")
        assertEquals("Y", e.name)
    }
}

class SourcesTest {
    @Test fun bottomlessOrdersParseFromTheAppShape() {
        val json = """
            {"data":[
              {"_id":"o1","date_initiated":"2026-11-20T10:00:00Z","grind":{"_id":"g","name":"Whole Bean"},
               "subproduct_id":{"product":{"_id":"p1","name":"Kenya Kiambu AA","vendor_name":"Example Roasters","small_image_src":"https://img/x.png"},"variant":"v"},
               "product_id":{"product":"p0","variant":"v"}},
              {"_id":"o2","date_initiated":"2026-11-27T10:00:00Z",
               "subproduct_id":{"product":{"_id":"p2","name":"Colombia Decaf","vendor_name":"Another Roaster"}}},
              {"_id":"o3","subproduct_id":null}
            ]}
        """.trimIndent()
        val orders = BottomlessOrders.parse(json)
        assertEquals(2, orders.size)
        assertEquals("o2", orders.first().orderId) // newest first
        assertEquals("Example Roasters", orders[1].roaster)
        assertEquals("https://img/x.png", orders[1].imageUrl)
        assertTrue(BottomlessOrders.parse("not json").isEmpty())
    }

    @Test fun brewLinksAreSortedByMachine() {
        val links = BrewLink.find("""Aiden: <a href="https://brew.link/p/ws98">x</a> Shot: https://brew.link/p/EE8UvVgZLk/espresso again https://brew.link/p/ws98""")
        assertEquals(2, links.size)
        assertEquals(Machine.AIDEN, links[0].machine)
        assertEquals("ws98", links[0].code)
        assertEquals(Machine.ESPRESSO, links[1].machine)
        assertEquals("https://brew.link/p/EE8UvVgZLk/espresso", links[1].url)
    }

    @Test fun fellowBlogFeedFindsRecipePostsAndMatchesCoffees() {
        val atom = """
            <feed><entry><title>Fellow&#39;s Take on Hambela EA Decaf by Broadsheet | Brew Recipe</title>
            <link rel="alternate" href="https://fellowproducts.com/blogs/brew-talks/fellows-take-on-hambela-ea-decaf-by-broadsheet-brew-recipe"/>
            <content type="html">&lt;p&gt;Profile Link: &lt;a href="https://brew.link/p/abc12"&gt;Aiden&lt;/a&gt; &lt;a href="https://brew.link/p/xyz99/espresso"&gt;Shot&lt;/a&gt;&lt;/p&gt;</content></entry>
            <entry><title>How to descale your kettle</title><link href="https://x"/><content>no</content></entry></feed>
        """.trimIndent()
        val posts = FellowBlog.parseAtom(atom)
        assertEquals(1, posts.size)
        val p = posts.single()
        assertEquals("Hambela EA Decaf", p.coffee)
        assertEquals("Broadsheet", p.roaster)
        assertEquals("abc12", p.aidenLink?.code)
        assertEquals("xyz99", p.espressoLink?.code)
        assertNotNull(FellowBlog.match(posts, "Broadsheet Coffee Roasters", "Ethiopia Hambela EA Decaf"))
        assertNull(FellowBlog.match(posts, "Broadsheet", "Kenya Gichathaini"))
    }
}
