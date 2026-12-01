package app.cityweather

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Aggiornamento dell'app direttamente dalle Release di GitHub: legge l'ultima release (tag "vN", N = numero build),
 * scarica l'APK e lo installa con il PackageInstaller di Android (l'utente conferma una volta).
 * Il numero N è anche il versionCode dell'app installata (lo imposta il workflow di build).
 */
object Updater {
    const val OWNER = "Bixi88"
    const val REPO = "Live-City-Wallpaper"
    const val ACTION = "app.cityweather.UPDATE_RESULT"

    class Info(val code: Int, val url: String, val size: Long)

    fun installedCode(ctx: Context): Int {
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
    }

    private fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "CityWeather-Updater")
        c.setRequestProperty("Accept", "application/vnd.github+json")
        return c
    }

    /** Ultima release con un APK allegato; null se non ce n'è nessuna. Lancia eccezione se manca la rete. */
    fun fetchLatest(): Info? {
        val c = open("https://api.github.com/repos/$OWNER/$REPO/releases/latest")
        try {
            if (c.responseCode == 404) return null
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val code = j.optString("tag_name").filter { it.isDigit() }.toIntOrNull() ?: return null
            val assets = j.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk", true)) {
                    return Info(code, a.getString("browser_download_url"), a.optLong("size", -1L))
                }
            }
            return null
        } finally {
            c.disconnect()
        }
    }

    /** Scarica l'APK dentro una sessione di installazione e la conferma. Bloccante: da chiamare su un thread. */
    fun downloadAndInstall(ctx: Context, info: Info, onProgress: (Int) -> Unit) {
        val app = ctx.applicationContext
        val installer = app.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(app.packageName)
        if (info.size > 0) params.setSize(info.size)
        val id = installer.createSession(params)
        val session = installer.openSession(id)
        try {
            val c = open(info.url)
            c.setRequestProperty("Accept", "application/octet-stream")
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            val total = if (info.size > 0) info.size else c.contentLengthLong
            c.inputStream.use { ins ->
                session.openWrite("update.apk", 0, if (total > 0) total else -1L).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var last = -1
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val pct = (done * 100 / total).toInt().coerceIn(0, 100)
                            if (pct != last) {
                                last = pct
                                onProgress(pct)
                            }
                        }
                    }
                    session.fsync(out)
                }
            }
            c.disconnect()
            val i = Intent(app, UpdateReceiver::class.java).setAction(ACTION)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            session.commit(PendingIntent.getBroadcast(app, id, i, flags).intentSender)
        } catch (e: Exception) {
            session.abandon()
            throw e
        } finally {
            session.close()
        }
    }
}

/** Riceve l'esito dell'installazione: se serve la conferma dell'utente apre la schermata di sistema. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm: Intent? = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        ctx.startActivity(confirm)
                    } catch (_: Exception) {
                        Toast.makeText(ctx, "Impossibile aprire l'installazione", Toast.LENGTH_LONG).show()
                    }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> { /* l'app viene sostituita e riavviata dal sistema */ }
            PackageInstaller.STATUS_FAILURE_ABORTED -> { /* annullato dall'utente */ }
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "errore sconosciuto"
                Toast.makeText(ctx, "Aggiornamento non riuscito: $msg", Toast.LENGTH_LONG).show()
            }
        }
    }
}
