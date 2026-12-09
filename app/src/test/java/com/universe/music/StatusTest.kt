package com.universe.music

import com.universe.music.data.Badges
import com.universe.music.data.Fraktur
import com.universe.music.data.Listen
import com.universe.music.data.MonthTier
import com.universe.music.data.Names
import com.universe.music.data.Role
import com.universe.music.data.Standing
import com.universe.music.data.Tiers
import com.universe.music.data.YearTier
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusTest {
    private val hour = 3_600_000L
    private val utc = ZoneId.of("UTC")

    @Test
    fun monthTiersFollowTheAgreedHourRanges() {
        assertEquals(MonthTier.Bronze, Tiers.month(0))
        assertEquals(MonthTier.Bronze, Tiers.month(26 * hour - 1))
        assertEquals(MonthTier.Silver, Tiers.month(26 * hour))
        assertEquals(MonthTier.Silver, Tiers.month(51 * hour - 1))
        assertEquals(MonthTier.Diamond, Tiers.month(51 * hour))
        assertEquals(MonthTier.Diamond, Tiers.month(76 * hour - 1))
        assertEquals(MonthTier.Legends, Tiers.month(76 * hour))
        assertEquals(MonthTier.Legends, Tiers.month(500 * hour))
    }

    @Test
    fun yearTiersAreMinimums() {
        assertNull(Tiers.year(101 * hour - 1))
        assertEquals(YearTier.EclipseVanguard, Tiers.year(101 * hour))
        assertEquals(YearTier.NebulaSovereign, Tiers.year(300 * hour))
        assertEquals(YearTier.VoidFrequency, Tiers.year(900 * hour))
    }

    @Test
    fun nextTierShowsRemainingTime() {
        val (tier, left) = Tiers.nextMonth(40 * hour)!!
        assertEquals(MonthTier.Diamond, tier)
        assertEquals(11 * hour, left)
        assertNull(Tiers.nextMonth(80 * hour))
    }

    @Test
    fun rolesPickTheHighestAndDefaultToUser() {
        assertEquals(Role.Owner, Role.parse("Owner"))
        assertEquals(Role.Developer, Role.parse("tester, developer"))
        assertEquals(Role.UiDesigner, Role.parse("ui_designer"))
        assertNull(Role.parse("user"))
        assertNull(Role.parse(null))
    }

    @Test
    fun namesCannotImitateTheRoleSuffix() {
        assertTrue(Names.isAllowed("Dominic"))
        assertFalse(Names.isAllowed("dominic ~ as owner"))
        assertFalse(Names.isAllowed("dominic~as owner"))
        assertFalse(Names.isAllowed(Fraktur.convert("dominic") + " ~ " + Fraktur.convert("as") + " owner"))
        assertFalse(Names.isAllowed("dominic ∼ a​s owner"))
        assertFalse(Names.isAllowed("   "))
    }

    @Test
    fun frakturKeepsOtherCharactersAndHandlesReservedLetters() {
        assertEquals("\uD835\uDD07\uD835\uDD2C99", Fraktur.convert("Do99"))
        assertEquals("ℌ", Fraktur.convert("H"))
        assertEquals("1 ~ !", Fraktur.convert("1 ~ !"))
    }

    @Test
    fun badgesFromListeningAndCollection() {
        val days = (0 until 7).map { LocalDate.of(2026, 3, 1 + it) }
        val listens = days.mapIndexed { i, d ->
            val at = d.atTime(1, 0).atZone(utc).toInstant().toEpochMilli()
            Listen(at, if (i == 0) 6 * hour else 10 * 60_000L, at, "id$i", "t", "artis $i", null)
        }
        val earned = Badges.evaluate(listens, utc, likedCount = 100, playlistSizes = List(5) { 10 }, publicCount = 1)
        assertTrue(earned.containsAll(listOf("first_orbit", "marathon", "streak_7", "heartbeat", "curator", "public_voice")))
        assertFalse("streak_30" in earned)
        assertEquals(7, Badges.longestStreak(days.toSet()))
    }

    @Test
    fun adminOffsetsAddAndNeverGoBelowZero() {
        assertEquals(5 * hour, Standing.applyOffset(2 * hour, 3 * hour))
        assertEquals(0L, Standing.applyOffset(hour, -5 * hour))
        assertEquals(hour, Standing.applyOffset(hour, null))
    }
}
