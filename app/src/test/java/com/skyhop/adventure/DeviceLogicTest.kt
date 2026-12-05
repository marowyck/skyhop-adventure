package com.skyhop.adventure

import com.skyhop.adventure.device.ShoutDetector
import com.skyhop.adventure.game.Atmosphere
import com.skyhop.adventure.game.Sky
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceLogicTest {

    @Test
    fun weatherCodesBecomeSkies() {
        assertEquals(Sky.CLEAR, Atmosphere.fromWeatherCode(0, true, 20f, 0f).sky)
        assertEquals(Sky.FOG, Atmosphere.fromWeatherCode(45, true, 20f, 0f).sky)
        assertEquals(Sky.RAIN, Atmosphere.fromWeatherCode(81, true, 20f, 0f).sky)
        assertEquals(Sky.SNOW, Atmosphere.fromWeatherCode(73, true, -1f, 0f).sky)
        assertEquals(Sky.STORM, Atmosphere.fromWeatherCode(95, false, 20f, 0f).sky)
        assertTrue(Atmosphere.fromWeatherCode(0, false, 20f, 0f).night)
    }

    @Test
    fun weatherChangesPhysics() {
        val storm = Atmosphere(Sky.STORM, windKmh = 80f).modifiers()
        assertTrue(storm.slippery)
        assertEquals(Atmosphere.MAX_WIND, storm.wind, 0.001f)
        val calm = Atmosphere(Sky.CLEAR, windKmh = 8f).modifiers()
        assertFalse(calm.slippery)
        assertEquals(0f, calm.wind, 0.001f)
    }

    @Test
    fun volumeIsNormalized() {
        assertEquals(0f, ShoutDetector.level(ShortArray(100), 100), 0.001f)
        assertEquals(1f, ShoutDetector.level(ShortArray(100) { Short.MAX_VALUE }, 100), 0.001f)
    }

    @Test
    fun shoutFiresOnceUntilItGetsQuiet() {
        val detector = ShoutDetector(sensitivity = 50)
        val loud = detector.threshold + 0.05f
        assertFalse("um pico isolado não conta", detector.process(loud))
        assertTrue(detector.process(loud))
        assertFalse(detector.process(loud))
        assertFalse(detector.process(0.1f))
        assertFalse(detector.process(loud))
        assertTrue(detector.process(loud))
    }

    @Test
    fun higherSensitivityNeedsLessVolume() {
        assertTrue(ShoutDetector(90).threshold < ShoutDetector(10).threshold)
    }
}
