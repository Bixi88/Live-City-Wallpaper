package app.cityweather

import app.cityweather.effects.Astronomy
import app.cityweather.effects.SeasonalEvent
import app.cityweather.effects.SeasonalEvents
import app.cityweather.effects.WetRoadState
import app.cityweather.city.TokyoEvents
import app.cityweather.weather.Weather
import app.cityweather.weather.WeatherMapping
import app.cityweather.weather.WindState
import app.cityweather.weather.compassLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherAndEffectsTest {

    @Test
    fun fogCodesAreSeparateFromCloudy() {
        assertEquals(Weather.FOG, WeatherMapping.fromCode(45, 0.0, 90.0, 96.0).weather)
        assertEquals(Weather.FOG, WeatherMapping.fromCode(48, 0.0, 90.0, 96.0).weather)
        assertEquals(Weather.CLOUDY, WeatherMapping.fromCode(3, 0.0, 90.0).weather)
    }

    @Test
    fun drizzleThunderstormAndHailAreDistinct() {
        assertEquals(Weather.DRIZZLE, WeatherMapping.fromCode(53, 0.2, 80.0).weather)
        val storm = WeatherMapping.fromCode(95, 2.0, 95.0)
        assertEquals(Weather.THUNDERSTORM, storm.weather)
        assertTrue(storm.thunder)
        val hail = WeatherMapping.fromCode(99, 3.0, 95.0)
        assertEquals(Weather.HAIL, hail.weather)
        assertTrue(hail.thunder)
        assertTrue(hail.intensity > storm.intensity)
    }

    @Test
    fun windDirectionUsesMeteorologicalConvention() {
        // Da ovest: spinge verso destra. Da est: verso sinistra.
        assertTrue(WindState(30f, 270f).screenXKmh > 29f)
        assertTrue(WindState(30f, 90f).screenXKmh < -29f)
        assertEquals("NO", compassLabel(315f))
        assertEquals("O", compassLabel(270f))
    }

    @Test
    fun westWindStraightensRainEastWindSlantsIt() {
        val calm = WindState.CALM.precipTan(0.28f, 0.011f)
        val west = WindState(35f, 270f).precipTan(0.28f, 0.011f)
        val east = WindState(35f, 90f).precipTan(0.28f, 0.011f)
        assertTrue(west < calm)
        assertTrue(east > calm)
    }

    @Test
    fun moonPhaseAtKnownNewAndFullMoon() {
        val newMoon = 947_182_440_000L // 6 gennaio 2000, 18:14 UTC
        assertEquals(0f, Astronomy.moonPhase(newMoon), 0.01f)
        val halfCycleLater = newMoon + (Astronomy.SYNODIC_DAYS / 2 * 86_400_000).toLong()
        assertEquals(0.5f, Astronomy.moonPhase(halfCycleLater), 0.01f)
        assertEquals(1f, Astronomy.moonIllumination(0.5f), 0.01f)
        assertEquals(0f, Astronomy.moonIllumination(0f), 0.01f)
    }

    @Test
    fun seasonalEventsFireInTheirWindows() {
        assertEquals(
            SeasonalEvent.NEW_YEAR,
            SeasonalEvents.resolve(12, 31, 23.98f).event
        )
        assertEquals(
            SeasonalEvent.NEW_YEAR,
            SeasonalEvents.resolve(1, 1, 0.1f).event
        )
        assertEquals(SeasonalEvent.NONE, SeasonalEvents.resolve(1, 1, 12f).event)
        assertEquals(
            SeasonalEvent.CHRISTMAS,
            SeasonalEvents.resolve(12, 24, 20f).event
        )
        assertTrue(SeasonalEvents.resolve(8, 12, 23f).meteorMultiplier > 1f)
    }

    @Test
    fun tokyoSeasonalEventsFollowTheirCalendar() {
        // Sakura: fine marzo / inizio aprile.
        assertTrue(TokyoEvents.resolve(3, 25, 4, 12f).sakura)
        assertTrue(TokyoEvents.resolve(4, 10, 6, 12f).sakura)
        assertEquals(false, TokyoEvents.resolve(4, 11, 7, 12f).sakura)

        // Hanabi: solo sabato sera tra fine luglio e primo sabato di agosto.
        assertTrue(TokyoEvents.resolve(7, 25, 7, 20f).hanabi)
        assertTrue(TokyoEvents.resolve(8, 1, 7, 20f).hanabi)
        assertEquals(false, TokyoEvents.resolve(8, 1, 6, 20f).hanabi)
        assertEquals(false, TokyoEvents.resolve(8, 8, 7, 20f).hanabi)
        assertEquals(false, TokyoEvents.resolve(7, 25, 7, 18f).hanabi)

        // Hatsumode e illuminazioni invernali.
        assertTrue(TokyoEvents.resolve(12, 31, 5, 23f).hatsumode)
        assertTrue(TokyoEvents.resolve(1, 2, 7, 10f).hatsumode)
        assertTrue(TokyoEvents.resolve(11, 25, 4, 18f).illumination)
        assertTrue(TokyoEvents.resolve(12, 25, 6, 18f).illumination)
        assertEquals(false, TokyoEvents.resolve(12, 26, 7, 18f).illumination)

        // Foglie rosse in novembre.
        assertTrue(TokyoEvents.resolve(11, 15, 1, 12f).autumnLeaves)
    }


    @Test
    fun roadStaysWetAfterRainAndDriesGradually() {
        val road = WetRoadState()
        val calm = WindState.CALM
        // Primo frame già coerente con la pioggia.
        val duringRain = road.update(0f, Weather.RAIN, 0.8f, calm, daylight = 0f)
        assertTrue(duringRain > 0.8f)
        // Pioggia finita: dopo 30 secondi è ancora bagnata, non asciutta di colpo.
        val after30s = road.update(30f, Weather.CLEAR, 0f, calm, daylight = 0f)
        assertTrue(after30s > 0.65f)
        assertTrue(after30s < duringRain)
        // Dopo un'ora di sole e vento è asciutta.
        val afterHour = road.update(
            3600f, Weather.CLEAR, 0f, WindState(35f, 270f), daylight = 1f
        )
        assertEquals(0f, afterHour, 0.001f)
    }

    @Test
    fun drizzleWetsRoadSlowerThanThunderstorm() {
        val drizzleRoad = WetRoadState()
        drizzleRoad.update(0f, Weather.CLEAR, 0f, WindState.CALM, daylight = 0.5f)
        val drizzle = drizzleRoad.update(20f, Weather.DRIZZLE, 0.6f, WindState.CALM, 0.5f)

        val stormRoad = WetRoadState()
        stormRoad.update(0f, Weather.CLEAR, 0f, WindState.CALM, daylight = 0.5f)
        val storm = stormRoad.update(20f, Weather.THUNDERSTORM, 0.8f, WindState.CALM, 0.5f)

        assertTrue(storm > drizzle)
    }
}
