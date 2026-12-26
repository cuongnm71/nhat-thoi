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

    @Test
    fun fengCungPhi_matchesStandardTableAcrossCenturies() {
        assertEquals(1, Feng.cungPhi(1990, male = true))   // Kham
        assertEquals(8, Feng.cungPhi(1990, male = false))  // Can
        assertEquals(8, Feng.cungPhi(1992, male = true))   // Can
        assertEquals(7, Feng.cungPhi(1992, male = false))  // Doai
        assertEquals(2, Feng.cungPhi(1995, male = true))   // Khon
        assertEquals(1, Feng.cungPhi(1995, male = false))  // Kham
        assertEquals(4, Feng.cungPhi(1996, male = true))   // Ton
        assertEquals(2, Feng.cungPhi(1996, male = false))  // Khon
        assertEquals(2, Feng.cungPhi(1989, male = true))   // Khon
        assertEquals(4, Feng.cungPhi(1989, male = false))  // Ton
        assertEquals(9, Feng.cungPhi(2000, male = true))   // Ly
        assertEquals(6, Feng.cungPhi(2000, male = false))  // Can
        assertEquals(9, Feng.cungPhi(2009, male = true))   // Ly
        assertEquals(6, Feng.cungPhi(2009, male = false))  // Can
        assertEquals(1, Feng.cungPhi(2026, male = true))   // Kham
        assertEquals(8, Feng.cungPhi(2026, male = false))  // Can
        assertEquals(8, Feng.cungPhi(2100, male = true))   // Can
        assertEquals(7, Feng.cungPhi(2100, male = false))  // Doai
    }

    @Test
    fun fengHoangOc_matchesTraditionalCycle() {
        assertTrue(Feng.hoangOc(10).second)
        assertFalse(Feng.hoangOc(18).second)
        assertTrue(Feng.hoangOc(20).second)
        assertFalse(Feng.hoangOc(27).second)
        assertFalse(Feng.hoangOc(30).second)
        assertTrue(Feng.hoangOc(31).second)
        assertFalse(Feng.hoangOc(32).second)
        assertTrue(Feng.hoangOc(32).first.contains("Ng\u0169 Th\u1ECD T\u1EED"))
        assertTrue(Feng.hoangOc(35).second)
        assertTrue(Feng.hoangOc(35).first.contains("Nh\u00EC Nghi"))
        assertFalse(Feng.hoangOc(60).second)
        assertTrue(Feng.hoangOc(70).second)
    }

    @Test
    fun fengKimLauAndTamTai_expectedCases() {
        assertNotNull(Feng.kimLau(28)) // 28 % 9 == 1 (Than)
        assertNull(Feng.kimLau(27))
        assertEquals(1, Feng.tamTai(1996, 2022)) // Ty -> Dan
        assertEquals(2, Feng.tamTai(1996, 2023)) // Ty -> Mao
        assertEquals(3, Feng.tamTai(1996, 2024)) // Ty -> Thin
        assertEquals(0, Feng.tamTai(1996, 2025))
    }

    @Test
    fun lunarSexagenaryAndSolarTerms_consistentAndOrdered() {
        val start = LocalDate.of(2026, 1, 1)
        val seenNapAm = HashSet<String>()
        for (i in 0 until 60) {
            val d = start.plusDays(i.toLong())
            val info = Lunar.analyze(d.dayOfMonth, d.monthValue, d.year)
            seenNapAm.add(info.napAm)
            val j = Lunar.jd(d.dayOfMonth, d.monthValue, d.year)
            val canD = (j + 9) % 10
            val chiD = (j + 1) % 12
            val closed = ((6 * canD - 5 * chiD) % 60 + 60) % 60
            var brute = 0
            for (k in 0 until 60) {
                if (k % 10 == canD && k % 12 == chiD) {
                    brute = k
                    break
                }
            }
            assertEquals(brute, closed)
        }
        assertEquals(30, seenNapAm.size)

        val terms = Lunar.solarTerms(2026)
        assertEquals(24, terms.size)
        for (i in 1 until terms.size) {
            val prev = LocalDate.of(terms[i - 1][3], terms[i - 1][2], terms[i - 1][1])
            val cur = LocalDate.of(terms[i][3], terms[i][2], terms[i][1])
            assertTrue(cur.isAfter(prev))
        }
    }

    @Test
    fun lunarCache_matchesRepeatedRoundTrips() {
        var d = LocalDate.of(2025, 1, 1)
        val end = LocalDate.of(2026, 12, 31)
        while (!d.isAfter(end)) {
            val l1 = Lunar.convert(d.dayOfMonth, d.monthValue, d.year)
            val l2 = Lunar.convert(d.dayOfMonth, d.monthValue, d.year)
            assertEquals(l1, l2)
            val back = Lunar.lunarToSolar(l1.day, l1.month, l1.year, l1.leap)
            assertNotNull(back)
            assertEquals(d.dayOfMonth, back!![0])
            assertEquals(d.monthValue, back[1])
            assertEquals(d.year, back[2])
            d = d.plusDays(1)
        }
    }

    @Test
    fun fxKindForCode_mapsWeatherGroups() {
        assertEquals("none", Fx.kindForCode(0))
        assertEquals("cloud", Fx.kindForCode(3))
        assertEquals("fog", Fx.kindForCode(45))
        assertEquals("rain1", Fx.kindForCode(61))
        assertEquals("rain2", Fx.kindForCode(63))
        assertEquals("rain3", Fx.kindForCode(95))
        assertEquals("snow", Fx.kindForCode(73))
    }
}
