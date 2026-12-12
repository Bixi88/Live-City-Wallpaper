package app.cityweather.effects

import app.cityweather.weather.Weather
import app.cityweather.weather.WindState
import kotlin.math.abs
import kotlin.math.min

/**
 * Memoria dell'asfalto bagnato.
 *
 * La strada non diventa bagnata o asciutta all'istante quando cambia il meteo:
 * si bagna durante pioggia, pioviggine, temporale e grandine, poi si asciuga
 * gradualmente. Sole e vento accelerano l'asciugatura; notte e nebbia la
 * rallentano. Il valore [wetness] (0 = asciutto, 1 = fradicio) alimenta
 * riflessi, pozzanghere e lucentezza dell'auto.
 */
class WetRoadState {

    var wetness: Float = 0f
        private set

    private var initialized = false

    /**
     * Avanza lo stato di [elapsedSec] secondi reali. L'intervallo non è
     * limitato al singolo frame: se lo sfondo è rimasto nascosto per un'ora,
     * al ritorno la strada risulta asciutta come deve.
     */
    fun update(
        elapsedSec: Float,
        weather: Int,
        intensity: Float,
        wind: WindState,
        daylight: Float
    ): Float {
        val target = targetFor(weather, intensity)
        if (!initialized) {
            // Primo frame: parti già coerente con il meteo, senza transizione.
            wetness = target
            initialized = true
            return wetness
        }
        val dt = elapsedSec.coerceIn(0f, 6f * 3600f)
        if (dt <= 0f) return wetness

        val rate = if (target > wetness) {
            wettingRate(weather, intensity)
        } else {
            dryingRate(weather, wind, daylight)
        }
        val step = rate * dt
        wetness = if (abs(target - wetness) <= step) target
        else wetness + if (target > wetness) step else -step
        wetness = wetness.coerceIn(0f, 1f)
        return wetness
    }

    private fun targetFor(weather: Int, intensity: Float): Float {
        val i = intensity.coerceIn(0f, 1f)
        return when (weather) {
            Weather.DRIZZLE -> 0.35f + 0.30f * i
            Weather.RAIN -> 0.62f + 0.38f * i
            Weather.THUNDERSTORM -> 0.78f + 0.22f * i
            Weather.HAIL -> 0.55f + 0.35f * i
            Weather.SNOW -> 0.12f + 0.18f * i // neve e fanghiglia bagnano poco
            Weather.FOG -> 0.22f + 0.25f * i  // condensa sull'asfalto
            else -> 0f
        }.coerceIn(0f, 1f)
    }

    /** Velocità con cui la strada si bagna, in frazione al secondo. */
    private fun wettingRate(weather: Int, intensity: Float): Float {
        val i = intensity.coerceIn(0f, 1f)
        return when (weather) {
            Weather.DRIZZLE -> 0.010f + 0.018f * i   // circa un minuto
            Weather.RAIN -> 0.030f + 0.055f * i      // 15-30 secondi
            Weather.THUNDERSTORM -> 0.060f + 0.060f * i
            Weather.HAIL -> 0.040f + 0.040f * i
            Weather.FOG -> 0.004f + 0.006f * i
            Weather.SNOW -> 0.006f + 0.010f * i
            else -> 0.02f
        }
    }

    /** Velocità di asciugatura: da circa 2 minuti (sole e vento) a 8 (notte umida). */
    private fun dryingRate(weather: Int, wind: WindState, daylight: Float): Float {
        if (weather == Weather.FOG) return 0.0012f
        val sun = daylight.coerceIn(0f, 1f)
        return min(
            0.0022f + 0.0038f * sun + 0.0045f * wind.strength,
            0.0105f
        )
    }
}
