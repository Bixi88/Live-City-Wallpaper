package app.cityweather

import android.content.Context
import android.content.SharedPreferences
import app.cityweather.city.CityTheme
import app.cityweather.city.CityThemes
import app.cityweather.weather.Weather
import app.cityweather.weather.WindState

data class Config(
    val live: Boolean,
    val locMode: Int,          // 0 = posizione (GPS), 1 = luogo scritto a mano
    val hasLoc: Boolean,
    val lat: Double,
    val lon: Double,
    val locName: String,
    val hour: Float,
    val weather: Int,
    val intensity: Float,
    val mood: Int,
    val car: Int,
    val carColor: Int,
    val headlight: Int,        // 0..100: luminosità dei fari di notte (50 = standard)
    val driving: Int,
    val position: Float,
    val fps: Int,
    val quality: Int,
    val touch: Boolean,
    val showFps: Boolean,      // contatore fps in alto a destra
    val scene: Int,
    val ferris: Boolean,
    val city: Int,
    val windSpeedKmh: Float,   // vento manuale (in live arriva da Open-Meteo)
    val windDirectionDeg: Float // direzione di provenienza: 0=N, 90=E, 180=S, 270=O
) {
    val locKey: String get() = String.format(java.util.Locale.US, "%.2f,%.2f", lat, lon)

    /** Città scelta, già risolta nel suo tema. */
    val theme: CityTheme get() = CityThemes.byId(city)

    /** Vento impostato a mano, usato quando il meteo live è spento. */
    val manualWind: WindState get() = WindState.manual(windSpeedKmh, windDirectionDeg)
}

object Prefs {
    fun sp(c: Context): SharedPreferences =
        c.getSharedPreferences("cw_prefs", Context.MODE_PRIVATE)

    /** Auto: indici nuovi 0 = SUV, 1 = Supercar, 2 = Utilitaria. Migra il vecchio valore ("car") se serve. */
    private fun carId(p: SharedPreferences): Int {
        if (p.contains("carId")) return p.getInt("carId", 0).coerceIn(0, Cars.NAMES.size - 1)
        return when (p.getInt("car", 0)) {
            0 -> 0 // SUV
            2 -> 1 // Supercar
            4 -> 2 // Utilitaria
            else -> 1 // coupé / superbike rimosse -> Supercar
        }
    }

    /** Colore: indice 0..8 nei colori fissi. Il vecchio "Auto" (rotella) diventa Viola. */
    private fun carColorIdx(p: SharedPreferences): Int {
        val last = Cars.COLORS.size - 1
        if (p.contains("carColorIdx")) return p.getInt("carColorIdx", last).coerceIn(0, last)
        val old = p.getInt("carColor", 0)
        return if (old in 1..Cars.COLORS.size) old - 1 else last
    }

    fun load(c: Context): Config {
        val p = sp(c)
        return Config(
            live = p.getBoolean("live", false),
            locMode = p.getInt("locMode", 0).coerceIn(0, 1),
            hasLoc = p.getString("lat", null)?.toDoubleOrNull() != null && p.getString("lon", null)?.toDoubleOrNull() != null,
            lat = p.getString("lat", null)?.toDoubleOrNull() ?: 0.0,
            lon = p.getString("lon", null)?.toDoubleOrNull() ?: 0.0,
            locName = p.getString("locName", "") ?: "",
            hour = p.getFloat("hour", 15.25f).coerceIn(0f, 23.99f),
            weather = p.getInt("weather", Weather.CLEAR).coerceIn(0, Weather.NAMES.size - 1),
            intensity = p.getFloat("intensity", 0.6f).coerceIn(0f, 1f),
            mood = p.getInt("mood", 0).coerceIn(0, 3),
            car = carId(p),
            carColor = carColorIdx(p),
            headlight = p.getInt("headlight", 50).coerceIn(0, 100),
            driving = p.getInt("driving", 0).coerceIn(0, 2),
            position = p.getFloat("position", 0.05f).coerceIn(0f, 1f),
            fps = if (p.getInt("fps", 30) >= 45) 60 else 30,
            quality = p.getInt("quality", 1).coerceIn(0, 2),
            touch = p.getBoolean("touch", true),
            showFps = p.getBoolean("showFps", false),
            scene = p.getInt("scene", -1).coerceIn(-1, Scenes.NAMES.size - 1),
            ferris = p.getBoolean("ferris", true),
            city = CityThemes.byId(p.getInt("cityId", 0)).id,
            windSpeedKmh = p.getFloat("windSpeedKmh", 12f).coerceIn(0f, 100f),
            windDirectionDeg = p.getFloat("windDirectionDeg", 270f).coerceIn(0f, 359f)
        )
    }
}

object Scenes {
    val NAMES = arrayOf(
        "Alba Sakura", "Notte di pioggia", "Crepuscolo innevato",
        "Mezzogiorno dorato", "Pioggia al neon"
    )
    private val HOUR = floatArrayOf(6.3f, 21f, 17.6f, 12.5f, 22f)
    private val WX = intArrayOf(Weather.CLEAR, Weather.RAIN, Weather.SNOW, Weather.CLEAR, Weather.RAIN)
    private val INTENSITY = floatArrayOf(0.5f, 0.7f, 0.6f, 0.5f, 0.8f)
    private val MOOD = intArrayOf(2, 0, 0, 3, 1)

    fun apply(c: Context, i: Int) {
        if (i !in NAMES.indices) return
        Prefs.sp(c).edit()
            .putBoolean("live", false)
            .putFloat("hour", HOUR[i])
            .putInt("weather", WX[i])
            .putFloat("intensity", INTENSITY[i])
            .putInt("mood", MOOD[i])
            .putInt("scene", i)
            .apply()
    }
}

