package app.cityweather.weather

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Condizioni meteo mostrate dallo sfondo.
 *
 * Gli indici 0..3 sono quelli storici salvati nelle preferenze e nelle scene
 * preimpostate: non vanno riordinati. Le nuove condizioni sono aggiunte in coda.
 */
object Weather {
    const val CLEAR = 0
    const val CLOUDY = 1
    const val RAIN = 2
    const val SNOW = 3
    const val FOG = 4
    const val DRIZZLE = 5
    const val THUNDERSTORM = 6
    const val HAIL = 7

    val NAMES = arrayOf(
        "Sereno", "Nuvoloso", "Pioggia", "Neve",
        "Nebbia", "Pioviggine", "Temporale", "Grandine"
    )

    fun isPrecipitation(weather: Int): Boolean =
        weather == RAIN || weather == SNOW || weather == DRIZZLE ||
            weather == THUNDERSTORM || weather == HAIL

    /** Precipitazioni che bagnano davvero l'asfalto (la neve lo fa molto meno). */
    fun isWetPrecipitation(weather: Int): Boolean =
        weather == RAIN || weather == DRIZZLE || weather == THUNDERSTORM || weather == HAIL

    fun isThundery(weather: Int): Boolean = weather == THUNDERSTORM || weather == HAIL

    /** Copertura del cielo 0..1 usata per scurire la scena e accendere le luci. */
    fun coverFor(weather: Int, intensity: Float): Float {
        val i = intensity.coerceIn(0f, 1f)
        return when (weather) {
            CLOUDY -> 0.30f + 0.40f * i
            DRIZZLE -> 0.48f + 0.30f * i
            RAIN -> 0.45f + 0.35f * i
            SNOW -> 0.35f + 0.30f * i
            FOG -> 0.58f + 0.38f * i
            THUNDERSTORM -> 0.72f + 0.26f * i
            HAIL -> 0.68f + 0.27f * i
            else -> 0f
        }.coerceIn(0f, 1f)
    }
}

/**
 * Vento reale (o impostato a mano).
 *
 * [directionDeg] segue la convenzione meteorologica: è la direzione **da cui**
 * proviene il vento, in gradi (0 = da nord, 90 = da est, 180 = da sud,
 * 270 = da ovest). [screenXKmh] è la componente orizzontale sullo schermo:
 * positiva se il vento spinge verso destra, negativa se spinge verso sinistra.
 */
data class WindState(
    val speedKmh: Float = 0f,
    val directionDeg: Float = 270f,
    val gustKmh: Float = speedKmh
) {
    /** Velocità rappresentativa: le raffiche contano, ma non dominano la scena. */
    val effectiveKmh: Float
        get() = max(speedKmh, gustKmh * 0.78f).coerceIn(0f, 140f)

    private val fromRad: Double
        get() = Math.toRadians(((directionDeg % 360f) + 360f) % 360f.toDouble())

    /** Componente verso destra (+) o sinistra (-), in km/h. */
    val screenXKmh: Float
        get() = (-effectiveKmh * sin(fromRad)).toFloat()

    /** Componente verso il basso (+) o l'alto (-), in km/h. */
    val screenYKmh: Float
        get() = (effectiveKmh * cos(fromRad)).toFloat()

    /** Intensità normalizzata 0..1 per gli effetti visivi. */
    val strength: Float
        get() = (effectiveKmh / 55f).coerceIn(0f, 1f)

    /** Componente orizzontale normalizzata -1..1. */
    val screenXNorm: Float
        get() = (screenXKmh / 45f).coerceIn(-1f, 1f)

    /**
     * Inclinazione di una precipitazione: tan(angolo dalla verticale).
     * Positiva = le gocce cadono spostandosi verso sinistra (traccia inclinata
     * in alto a destra), come nella scena originale. Un vento da ovest
     * (screenX positiva) raddrizza e poi ribalta l'inclinazione; un vento da
     * est la accentua. [windFactor] è più piccolo per grandine e pioggia forte,
     * che sono meno deviati dal vento.
     */
    fun precipTan(baseTan: Float, windFactor: Float): Float =
        (baseTan - screenXKmh * windFactor).coerceIn(-0.90f, 0.95f)

    companion object {
        val CALM = WindState(0f, 270f, 0f)

        /** Vento di ripiego per la modalità manuale se non è mai stato impostato. */
        fun manual(speedKmh: Float, directionDeg: Float): WindState =
            WindState(speedKmh.coerceIn(0f, 100f), directionDeg, speedKmh * 1.25f)
    }
}

/** Etichetta italiana della direzione di provenienza del vento. */
fun compassLabel(directionDeg: Float): String {
    val names = arrayOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")
    val normalized = ((directionDeg % 360f) + 360f) % 360f
    val index = ((normalized + 22.5f) / 45f).toInt() % 8
    return names[index]
}

/** Traduzione dei codici WMO di Open-Meteo nelle condizioni dello sfondo. */
object WeatherMapping {

    data class Result(
        val weather: Int,
        val intensity: Float,
        val thunder: Boolean
    )

    fun fromCode(
        code: Int,
        precipitationMm: Double,
        cloudCoverPercent: Double,
        humidityPercent: Double = -1.0
    ): Result {
        var weather = when (code) {
            0, 1 -> Weather.CLEAR
            2, 3 -> Weather.CLOUDY
            45, 48 -> Weather.FOG
            51, 53, 55, 56, 57 -> Weather.DRIZZLE
            61, 63, 65, 66, 67, 80, 81, 82 -> Weather.RAIN
            71, 73, 75, 77, 85, 86 -> Weather.SNOW
            95 -> Weather.THUNDERSTORM
            96, 99 -> Weather.HAIL
            else -> Weather.CLOUDY
        }
        if (weather == Weather.CLEAR && cloudCoverPercent > 60.0) weather = Weather.CLOUDY

        val intensity = when (weather) {
            Weather.FOG -> {
                // 48 = nebbia con brina, di solito più fitta della 45.
                var v = if (code == 48) 0.82f else 0.62f
                if (humidityPercent >= 95.0) v += 0.12f
                else if (humidityPercent in 0.0..80.0) v -= 0.10f
                v.coerceIn(0.35f, 1f)
            }
            Weather.DRIZZLE -> when (code) {
                51 -> 0.32f
                53 -> 0.55f
                55 -> 0.80f
                else -> 0.62f // pioviggine gelata
            }
            Weather.THUNDERSTORM -> when {
                precipitationMm >= 4.0 -> 0.95f
                precipitationMm >= 1.5 -> 0.82f
                else -> 0.68f
            }
            Weather.HAIL -> if (code == 99) 0.95f else 0.78f
            Weather.RAIN, Weather.SNOW -> {
                val byAmount = when {
                    precipitationMm < 0.3 -> 0.30f
                    precipitationMm < 1.5 -> 0.55f
                    precipitationMm < 4.0 -> 0.75f
                    else -> 0.95f
                }
                // Il codice WMO distingue già debole/moderata/forte: usalo come pavimento.
                val byCode = when (code) {
                    61, 71, 80, 85 -> 0.38f
                    63, 73, 81 -> 0.62f
                    65, 75, 82, 86 -> 0.88f
                    66, 67 -> 0.70f
                    77 -> 0.45f
                    else -> 0f
                }
                max(byAmount, byCode)
            }
            Weather.CLOUDY -> (cloudCoverPercent / 100.0).toFloat().coerceIn(0.2f, 1f)
            else -> 0.3f
        }

        return Result(
            weather = weather,
            intensity = intensity.coerceIn(0f, 1f),
            thunder = Weather.isThundery(weather) || code in 95..99
        )
    }
}
