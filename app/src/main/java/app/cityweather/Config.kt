package app.cityweather

import android.content.Context
import android.content.SharedPreferences

object Weather {
    const val CLEAR = 0
    const val CLOUDY = 1
    const val RAIN = 2
    const val SNOW = 3
    val NAMES = arrayOf("Sereno", "Nuvoloso", "Pioggia", "Neve")
}

data class Config(
    val live: Boolean,
    val cityIndex: Int,
    val hour: Float,
    val weather: Int,
    val intensity: Float,
    val mood: Int,
    val car: Int,
    val carColor: Int,
    val driving: Int,
    val position: Float,
    val fps: Int,
    val quality: Int,
    val touch: Boolean,
    val tilt: Boolean,
    val scene: Int
)

object Prefs {
    fun sp(c: Context): SharedPreferences =
        c.getSharedPreferences("cw_prefs", Context.MODE_PRIVATE)

    fun load(c: Context): Config {
        val p = sp(c)
        return Config(
            live = p.getBoolean("live", false),
            cityIndex = p.getInt("city", 0).coerceIn(0, Cities.ALL.size - 1),
            hour = p.getFloat("hour", 15.25f),
            weather = p.getInt("weather", Weather.CLEAR),
            intensity = p.getFloat("intensity", 0.6f),
            mood = p.getInt("mood", 0).coerceIn(0, 3),
            car = p.getInt("car", 0).coerceIn(0, 5),
            carColor = p.getInt("carColor", 0).coerceIn(0, 9),
            driving = p.getInt("driving", 0).coerceIn(0, 2),
            position = p.getFloat("position", 0.05f),
            fps = p.getInt("fps", 30),
            quality = p.getInt("quality", 1).coerceIn(0, 2),
            touch = p.getBoolean("touch", true),
            tilt = p.getBoolean("tilt", true),
            scene = p.getInt("scene", -1)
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
