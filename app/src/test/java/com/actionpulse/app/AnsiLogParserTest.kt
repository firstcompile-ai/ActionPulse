package com.actionpulse.app

import com.actionpulse.app.core.util.AnsiLogParser
import com.actionpulse.app.core.util.LogLineKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnsiLogParserTest {

    @Test
    fun stripsAnsiCodesAndParsesGroupsAndErrors() {
        val raw = """
            2026-12-27T10:00:01.123456Z ##[group]Build Android App
            2026-12-27T10:00:02.000000Z ##[command]/usr/bin/gradle assembleDebug
            2026-12-27T10:00:03.000000Z ${"\u001B"}[31m##[error]Compilation failed${"\u001B"}[0m
            2026-12-27T10:00:04.000000Z ##[warning]Deprecated API used
            2026-12-27T10:00:05.000000Z ##[endgroup]
            2026-12-27T10:00:06.000000Z BUILD SUCCESSFUL in 5s
        """.trimIndent()

        val parsed = AnsiLogParser.parse(raw)
        assertEquals(6, parsed.size)

        assertEquals(LogLineKind.GROUP_START, parsed[0].kind)
        assertEquals("Build Android App", parsed[0].text)
        assertEquals("10:00:01", parsed[0].timestamp)

        assertEquals(LogLineKind.COMMAND, parsed[1].kind)
        assertEquals("/usr/bin/gradle assembleDebug", parsed[1].text)
        assertEquals(parsed[0].groupId, parsed[1].groupId)

        assertEquals(LogLineKind.ERROR, parsed[2].kind)
        assertEquals("Compilation failed", parsed[2].text)

        assertEquals(LogLineKind.WARNING, parsed[3].kind)
        assertEquals(LogLineKind.GROUP_END, parsed[4].kind)
        assertEquals(LogLineKind.SUCCESS, parsed[5].kind)
    }

    @Test
    fun blankLogReturnsEmptyList() {
        assertTrue(AnsiLogParser.parse("   \n  ").isEmpty())
    }
}
