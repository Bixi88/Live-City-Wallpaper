package app.cityweather

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class Live(
    val weather: Int,
    val intensity: Float,
    val thunder: Boolean,
    val sunrise: Float,
    val sunset: Float,
    val utcOffsetSec: Int,
    val fetchedAt: Long,
    val key: String
)

object WeatherRepo {
    @Volatile var data: Live? = null
    @Volatile private var fetching = false
    @Volatile private var lastTry = 0L

    fun refreshIfNeeded(ctx: Context, cfg: Config) {
        if (fetching) return
        if (!cfg.hasLoc && cfg.locMode != 0) return
        val d = data
        val now = System.currentTimeMillis()
        // in modalità GPS la posizione la aggiorna il telefono; in manuale confronto il luogo scelto
        val sameLoc = d != null && (cfg.locMode == 0 || d.key == cfg.locKey)
        if (d != null && sameLoc && now - d.fetchedAt < 30 * 60 * 1000L) return
        if (now - lastTry < 15_000L) return // evita richieste a raffica se manca la posizione o la rete
        lastTry = now
        fetching = true
        val app = ctx.applicationContext
        Thread {
            try {
                var lat = cfg.lat
                var lon = cfg.lon
                var ok = cfg.hasLoc
                if (cfg.locMode == 0) {
                    val f = Places.fromGps(app)
                    if (f != null) {
                        Places.save(app, f)
                        lat = f.lat
                        lon = f.lon
                        ok = true
                    }
                }
                if (ok) data = fetch(lat, lon)
            } catch (_: Exception) {
                // offline: il renderer usa i valori manuali
            } finally {
                fetching = false
            }
        }.start()
    }

    private fun fetch(lat: Double, lon: Double): Live {
        val url = URL(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=weather_code,precipitation,cloud_cover&daily=sunrise,sunset" +
                "&timezone=auto&forecast_days=1"
        )
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        val text = try {
            conn.inputStream.bufferedReader().readText()
        } finally {
            conn.disconnect()
        }
        val j = JSONObject(text)
        val cur = j.getJSONObject("current")
        val code = cur.getInt("weather_code")
        val precip = cur.optDouble("precipitation", 0.0)
        val cloud = cur.optDouble("cloud_cover", 0.0)
        val off = j.getInt("utc_offset_seconds")
        val daily = j.getJSONObject("daily")
        val sr = parseHour(daily.getJSONArray("sunrise").getString(0))
        val ss = parseHour(daily.getJSONArray("sunset").getString(0))

        var w = when (code) {
            0, 1 -> Weather.CLEAR
            2, 3, 45, 48 -> Weather.CLOUDY
            in 51..67, in 80..82, in 95..99 -> Weather.RAIN
            in 71..77, 85, 86 -> Weather.SNOW
            else -> Weather.CLOUDY
        }
        if (w == Weather.CLEAR && cloud > 60.0) w = Weather.CLOUDY
        val intensity = when (w) {
            Weather.RAIN, Weather.SNOW -> when {
                precip < 0.3 -> 0.3f
                precip < 1.5 -> 0.55f
                precip < 4.0 -> 0.75f
                else -> 0.95f
            }
            Weather.CLOUDY -> (cloud / 100.0).toFloat().coerceIn(0.2f, 1f)
            else -> 0.3f
        }
        return Live(w, intensity, code in 95..99, sr, ss, off, System.currentTimeMillis(),
            String.format(java.util.Locale.US, "%.2f,%.2f", lat, lon))
    }

    private fun parseHour(s: String): Float {
        val t = s.substringAfter('T')
        val p = t.split(":")
        return p[0].toInt() + p[1].toInt() / 60f
    }

    /** Mappa l'ora locale reale su un'ora "solare" dove alba = 6 e tramonto = 18. */
    fun solarHour(h: Float, sr: Float, ss: Float): Float {
        if (ss <= sr) return h
        val night = (24f - ss) + sr
        val v = when {
            h in sr..ss -> 6f + (h - sr) / (ss - sr) * 12f
            h > ss -> 18f + (h - ss) / night * 12f
            else -> 18f + ((24f - ss) + h) / night * 12f
        }
        return if (v >= 24f) v - 24f else v
    }
}
