package com.example.vnwidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CoreLogicTest {

    @Test
    fun lunarToSolar_rejectsLeapInNonLeapYear() {
        assertNull(Lunar.lunarToSolar(1, 5, 2026, leap = true))
        assertNotNull(Lunar.lunarToSolar(1, 5, 2026, leap = false))
    }

    @Test
    fun lunarRoundTrip_sampleDates() {
        val samples = listOf(
            LocalDate.of(2025, 1, 29),
            LocalDate.of(2026, 2, 17),
            LocalDate.of(2033, 12, 22)
        )
        for (d in samples) {
            val l = Lunar.convert(d.dayOfMonth, d.monthValue, d.year)
            val back = Lunar.lunarToSolar(l.day, l.month, l.year, l.leap)
            assertNotNull("Round trip failed for $d", back)
            assertEquals(d.dayOfMonth, back!![0])
            assertEquals(d.monthValue, back[1])
            assertEquals(d.year, back[2])
        }
    }

    @Test
    fun eventsNext_handlesSolarFeb29() {
        val ev = Events.Ev(1L, "Leap Birthday", 29, 2, lunar = false)
        val next = Events.next(ev, LocalDate.of(2025, 3, 1))
        assertEquals(LocalDate.of(2028, 2, 29), next)
    }

    @Test
    fun weatherParseCoord_validatesRangeAndComma() {
        assertEquals(20.9630, Weather.parseCoord("20,9630", -90.0, 90.0)!!, 0.0001)
        assertEquals(-105.5, Weather.parseCoord(" -105.5 ", -180.0, 180.0)!!, 0.0001)
        assertNull(Weather.parseCoord("abc", -90.0, 90.0))
        assertNull(Weather.parseCoord("91.0", -90.0, 90.0))
        assertNull(Weather.parseCoord("20.9&foo=bar", -90.0, 90.0))
    }

    @Test
    fun appUpdater_comparesSemanticVersions() {
        assertTrue(AppUpdater.isNewerVersion("v1.2.2", "1.2.1"))
        assertTrue(AppUpdater.isNewerVersion("2.0", "1.9.9"))
        assertFalse(AppUpdater.isNewerVersion("1.2.1", "v1.2.1"))
        assertFalse(AppUpdater.isNewerVersion("1.2.0", "1.2.1"))
    }
}
