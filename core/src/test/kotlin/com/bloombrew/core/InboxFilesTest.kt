package com.bloombrew.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Checks every coffee in the repo's inbox: it parses, its id matches its file name, and every
 * profile Claude wrote is already inside Fellow's limits. Claude runs this before committing.
 */
class InboxFilesTest {
    private val dir = listOf(File("../inbox/coffees"), File("inbox/coffees")).firstOrNull { it.isDirectory }

    @Test fun everyInboxFileIsValid() {
        val files = dir?.listFiles { f -> f.name.endsWith(".json") }.orEmpty()
        for (f in files) {
            val e = runCatching { CoffeeEntry.parse(f.readText()) }.getOrElse { throw AssertionError("${f.name}: not valid JSON for a coffee: ${it.message}") }
            assertEquals("${f.name}: id must match the file name", f.name.removeSuffix(".json"), e.id)
            e.aiden?.let { assertEquals("${f.name}: Aiden profile is outside Fellow's limits", it.profile.sanitized(), it.profile) }
            e.espresso?.let { assertEquals("${f.name}: Series 1 profile is outside Fellow's limits", it.profile.sanitized(), it.profile) }
            e.aiden?.let { assertTrue("${f.name}: Aiden needs a reason", it.why.isNotBlank()) }
            e.espresso?.let { assertTrue("${f.name}: Series 1 needs a reason", it.why.isNotBlank()) }
        }
    }
}
