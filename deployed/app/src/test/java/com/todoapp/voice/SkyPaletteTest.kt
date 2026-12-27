package com.todoapp.voice

import com.todoapp.voice.ui.SkyPaletteEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyPaletteTest {
    @Test
    fun starField_isDeterministicWith48LowHorizonStars() {
        assertEquals(48, SkyPaletteEngine.STAR_FIELD.size)
        assertTrue(SkyPaletteEngine.STAR_FIELD.all { it.y in 430f..705f })
        assertTrue(SkyPaletteEngine.STAR_FIELD.all { it.alpha in 0f..1f })
    }

    @Test
    fun sunMoonFlip_happensCleanlyAt0600And1900() {
        assertFalse(SkyPaletteEngine.samplePaletteAtHour(5.99f).isSun)
        assertTrue(SkyPaletteEngine.samplePaletteAtHour(6.00f).isSun)
        assertTrue(SkyPaletteEngine.samplePaletteAtHour(18.99f).isSun)
        assertFalse(SkyPaletteEngine.samplePaletteAtHour(19.00f).isSun)
    }

    @Test
    fun dayAndNight_switchDynamicContrastTone() {
        val noon = SkyPaletteEngine.samplePaletteAtHour(12.5f)
        val midnight = SkyPaletteEngine.samplePaletteAtHour(0.0f)
        assertTrue(noon.isLight)
        assertEquals(0f, noon.starsAlpha, 0.001f)
        assertFalse(midnight.isLight)
        assertEquals(1f, midnight.starsAlpha, 0.001f)
        assertNotEquals(noon.textPrimary, midnight.textPrimary)
    }

    @Test
    fun wrapAround_normalizesNegativeAndOver24Hours() {
        val a = SkyPaletteEngine.samplePaletteAtHour(2.0f)
        val b = SkyPaletteEngine.samplePaletteAtHour(26.0f)
        val c = SkyPaletteEngine.samplePaletteAtHour(-22.0f)
        assertEquals(a.skyMid, b.skyMid)
        assertEquals(a.skyMid, c.skyMid)
    }
}
