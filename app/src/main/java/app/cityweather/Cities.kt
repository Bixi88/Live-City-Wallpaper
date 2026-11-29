package app.cityweather

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Posizione: dal GPS del telefono oppure cercando un luogo per nome (nessun elenco di città). */
object Places {
    class Found(val name: String, val lat: Double, val lon: Double)

    fun hasPermission(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Cerca un luogo per nome con il geocoding di Open-Meteo. Da chiamare fuori dal thread UI. */
    fun search(query: String): Found? {
        val q = query.trim()
        if (q.isEmpty()) return null
        val url = URL(
            "https://geocoding-api.open-meteo.com/v1/search?name=" +
                URLEncoder.encode(q, "UTF-8") + "&count=1&language=it&format=json"
        )
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        val text = try {
            conn.inputStream.bufferedReader().readText()
        } finally {
            conn.disconnect()
        }
        val arr = JSONObject(text).optJSONArray("results") ?: return null
        if (arr.length() == 0) return null
        val r = arr.getJSONObject(0)
        val name = r.optString("name", q)
        val country = r.optString("country", "")
        return Found(if (country.isNotEmpty()) "$name, $country" else name, r.getDouble("latitude"), r.getDouble("longitude"))
    }

    /** Ultima posizione nota del telefono (serve il permesso). Da chiamare fuori dal thread UI. */
    @Suppress("DEPRECATION")
    fun fromGps(ctx: Context): Found? {
        if (!hasPermission(ctx)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        for (prov in lm.getProviders(true)) {
            val l: Location? = try {
                lm.getLastKnownLocation(prov)
            } catch (_: SecurityException) {
                null
            }
            if (l == null) continue
            val b = best
            if (b == null || l.time > b.time) best = l
        }
        val loc = best ?: return null
        var name = ""
        try {
            val list = Geocoder(ctx, Locale.getDefault()).getFromLocation(loc.latitude, loc.longitude, 1)
            if (!list.isNullOrEmpty()) {
                val a = list[0]
                name = a.locality ?: a.subAdminArea ?: a.adminArea ?: ""
            }
        } catch (_: Exception) {
        }
        if (name.isEmpty()) name = String.format(Locale.US, "%.2f, %.2f", loc.latitude, loc.longitude)
        return Found(name, loc.latitude, loc.longitude)
    }

    fun save(ctx: Context, f: Found) {
        Prefs.sp(ctx).edit()
            .putString("lat", f.lat.toString())
            .putString("lon", f.lon.toString())
            .putString("locName", f.name)
            .apply()
    }
}
