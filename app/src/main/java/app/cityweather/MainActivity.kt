package app.cityweather

import android.app.Activity
import android.app.AlertDialog
import android.Manifest
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import app.cityweather.city.CityThemes
import app.cityweather.weather.Weather
import app.cityweather.weather.WeatherRepo
import app.cityweather.weather.compassLabel

class MainActivity : Activity() {

    private val BG = 0xFF121218.toInt()
    private val CARD = 0xFF1C1C26.toInt()
    private val CHIP = 0xFF2A2A38.toInt()
    private val ACC = 0xFF7C6FF0.toInt()
    private val TXT = 0xFFE8E8F0.toInt()
    private val SUB = 0xFF9A9AB0.toInt()
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private lateinit var preview: PreviewView
    private lateinit var container: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var info: TextView
    private lateinit var cfg: Config

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        cfg = Prefs.load(this)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(BG)
        root.fitsSystemWindows = true

        val dm = resources.displayMetrics
        val ph = (dm.heightPixels * 0.34f).toInt()
        val pw = (ph.toFloat() * dm.widthPixels / dm.heightPixels).toInt()
        preview = PreviewView(this)
        preview.cfg = cfg
        val pl = LinearLayout.LayoutParams(pw, ph)
        pl.gravity = Gravity.CENTER_HORIZONTAL
        pl.topMargin = dp(8)
        root.addView(preview, pl)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(16), dp(6), dp(16), dp(6))
        info = TextView(this)
        info.setTextColor(TXT)
        info.textSize = 13f
        row.addView(info, LinearLayout.LayoutParams(0, WRAP, 1f))
        val shuffle = TextView(this)
        shuffle.text = "🔀 Casuale"
        shuffle.setTextColor(TXT)
        shuffle.textSize = 13f
        shuffle.background = round(CHIP, 20)
        shuffle.setPadding(dp(14), dp(8), dp(14), dp(8))
        shuffle.setOnClickListener { shuffleAll() }
        row.addView(shuffle)
        root.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))

        scroll = ScrollView(this)
        container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        container.setPadding(dp(16), dp(4), dp(16), dp(8))
        scroll.addView(container, ViewGroup.LayoutParams(MATCH, WRAP))
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val btn = TextView(this)
        btn.text = "✓  Imposta come sfondo"
        btn.setTextColor(Color.WHITE)
        btn.textSize = 16f
        btn.gravity = Gravity.CENTER
        btn.background = round(ACC, 26)
        btn.setPadding(dp(16), dp(14), dp(16), dp(14))
        btn.setOnClickListener { setWallpaper() }
        val bl = LinearLayout.LayoutParams(MATCH, WRAP)
        bl.setMargins(dp(16), dp(8), dp(16), dp(12))
        root.addView(btn, bl)

        setContentView(root)
        render()
        refreshInfo()
        if (savedInstanceState == null) autoCheckUpdate()
    }

    // ---------- aggiornamenti ----------

    /** All'apertura: se c'è una versione più nuova apre il popup, altrimenti non succede nulla. */
    private fun autoCheckUpdate() {
        Thread {
            val info = try { Updater.fetchLatest() } catch (_: Exception) { null }
            if (info != null && info.code > Updater.installedCode(this)) {
                runOnUiThread { if (!isFinishing && !isDestroyed) showUpdateDialog(info) }
            }
        }.start()
    }

    /** Dal pulsante nelle impostazioni: risponde sempre (aggiornamento trovato, già aggiornato, errore). */
    private fun checkUpdateManual() {
        toast("Cerco aggiornamenti…")
        Thread {
            var info: Updater.Info? = null
            var err = false
            try { info = Updater.fetchLatest() } catch (_: Exception) { err = true }
            val cur = Updater.installedCode(this)
            val found = info
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                when {
                    err -> toast("Impossibile controllare: verifica la connessione")
                    found == null -> toast("Nessuna versione trovata su GitHub")
                    found.code > cur -> showUpdateDialog(found)
                    else -> toast("Sei già alla versione più recente (v$cur)")
                }
            }
        }.start()
    }

    private fun showUpdateDialog(info: Updater.Info) {
        AlertDialog.Builder(this)
            .setTitle("Aggiornamento disponibile")
            .setMessage("Nuova versione v${info.code} (installata: v${Updater.installedCode(this)}).\nVuoi aggiornare ora?")
            .setPositiveButton("Aggiorna") { _, _ -> startUpdate(info) }
            .setNegativeButton("Più tardi", null)
            .show()
    }

    private fun startUpdate(info: Updater.Info) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(24), dp(16), dp(24), dp(8))
        val tv = TextView(this)
        tv.text = "Scarico l'aggiornamento… 0%"
        box.addView(tv)
        val pb = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        pb.max = 100
        box.addView(pb, LinearLayout.LayoutParams(MATCH, WRAP))
        val dlg = AlertDialog.Builder(this).setTitle("Aggiornamento").setView(box).setCancelable(false).create()
        dlg.show()
        Thread {
            try {
                Updater.downloadAndInstall(this, info) { pct ->
                    runOnUiThread {
                        pb.progress = pct
                        tv.text = "Scarico l'aggiornamento… $pct%"
                    }
                }
                runOnUiThread {
                    dlg.dismiss()
                    toast("Conferma l'installazione per completare")
                }
            } catch (e: Exception) {
                runOnUiThread {
                    dlg.dismiss()
                    toast("Aggiornamento non riuscito: ${e.message ?: "errore di rete"}")
                }
            }
        }.start()
    }

    // ---------- azioni ----------

    private fun setWallpaper() {
        val i = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        i.putExtra(
            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
            ComponentName(this, CityWallpaperService::class.java)
        )
        try {
            startActivity(i)
        } catch (e: Exception) {
            try {
                startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
            } catch (e2: Exception) {
                toast("Apri le impostazioni sfondo e scegli City Weather")
            }
        }
    }

    private fun shuffleAll() {
        val r = java.util.Random()
        Scenes.apply(this, r.nextInt(Scenes.NAMES.size))
        put {
            putInt("carId", r.nextInt(Cars.NAMES.size))
            putInt("carColorIdx", r.nextInt(Cars.COLORS.size))
        }
        render()
    }

    private fun put(block: SharedPreferences.Editor.() -> Unit) {
        val ed = Prefs.sp(this).edit()
        ed.block()
        ed.apply()
        cfg = Prefs.load(this)
        preview.cfg = cfg
        refreshInfo()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun actionButton(parent: LinearLayout, text: String, onClick: () -> Unit) {
        val b = TextView(this)
        b.text = text
        b.setTextColor(TXT)
        b.textSize = 14f
        b.gravity = Gravity.CENTER
        b.background = round(CHIP, 14)
        b.setPadding(dp(14), dp(12), dp(14), dp(12))
        b.setOnClickListener { onClick() }
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.topMargin = dp(10)
        parent.addView(b, lp)
    }

    /** Cerca un luogo per nome e lo salva come posizione. */
    private fun searchPlace(q: String) {
        toast("Cerco…")
        Thread {
            try {
                val f = Places.search(q)
                runOnUiThread {
                    if (f == null) toast("Luogo non trovato") else {
                        Places.save(this, f)
                        toast("Impostato: ${f.name}")
                        render()
                    }
                }
            } catch (_: Exception) {
                runOnUiThread { toast("Errore di rete, riprova") }
            }
        }.start()
    }

    private fun requestGps() {
        if (!Places.hasPermission(this)) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 7)
        } else {
            updateGps()
        }
    }

    private fun updateGps() {
        Thread {
            val f = Places.fromGps(this)
            runOnUiThread {
                if (f == null) toast("Posizione non disponibile: attiva il GPS e riprova") else {
                    Places.save(this, f)
                    toast("Posizione: ${f.name}")
                    render()
                }
            }
        }.start()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 7) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) updateGps()
            else toast("Permesso posizione negato: puoi scrivere il luogo a mano")
        }
    }

    private fun fmtHour(h: Float): String {
        val m = (h * 60f).toInt().coerceIn(0, 1439)
        return "%02d:%02d".format(m / 60, m % 60)
    }

    private fun refreshInfo() {
        val c = cfg
        info.text = if (c.live) {
            var s = "Live · ${if (c.hasLoc) c.locName else "nessuna posizione"}"
            val liveData = WeatherRepo.data
            if (liveData != null) {
                s += " · ${Weather.NAMES[liveData.weather]}"
                s += " · vento ${liveData.wind.speedKmh.toInt()} km/h da ${compassLabel(liveData.wind.directionDeg)}"
            }
            s
        } else {
            var s = "Manuale · ${fmtHour(c.hour)} · ${Weather.NAMES[c.weather]}"
            if (Weather.isPrecipitation(c.weather) || c.weather == Weather.FOG) {
                s += " ${(c.intensity * 100).toInt()}%"
            }
            s += " · vento ${c.windSpeedKmh.toInt()} km/h da ${compassLabel(c.windDirectionDeg)}"
            s
        }
    }

    // ---------- UI helpers ----------

    private fun round(color: Int, r: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(r).toFloat()
        return g
    }

    private fun card(title: String): LinearLayout {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        l.background = round(CARD, 18)
        l.setPadding(dp(16), dp(14), dp(16), dp(16))
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.topMargin = dp(10)
        container.addView(l, lp)
        val t = TextView(this)
        t.text = title
        t.setTextColor(ACC)
        t.textSize = 14f
        t.setTypeface(t.typeface, android.graphics.Typeface.BOLD)
        l.addView(t)
        return l
    }

    private fun label(parent: LinearLayout, text: String): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextColor(SUB)
        t.textSize = 12.5f
        val lp = LinearLayout.LayoutParams(WRAP, WRAP)
        lp.topMargin = dp(12)
        parent.addView(t, lp)
        return t
    }

    // posizione orizzontale delle file di chip: render() ricostruisce tutta la schermata, quindi la salviamo e la ripristiniamo
    private val hsViews = LinkedHashMap<String, HorizontalScrollView>()
    private val hsX = HashMap<String, Int>()

    private fun keepHScroll(key: String, hs: HorizontalScrollView) {
        hsViews[key] = hs
        val x = hsX[key] ?: 0
        if (x > 0) {
            // si ripristina appena la fila è stata misurata (post() sarebbe troppo presto: la larghezza sarebbe ancora 0)
            hs.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
                override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or2: Int, ob: Int) {
                    val child = hs.getChildAt(0) ?: return
                    if (child.width <= 0) return
                    hs.removeOnLayoutChangeListener(this)
                    hs.scrollTo(x, 0)
                }
            })
        }
    }

    private fun chips(parent: LinearLayout, labels: List<String>, sel: Int, onPick: (Int) -> Unit) {
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        keepHScroll(labels.joinToString("|"), hs)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        for (i in labels.indices) {
            val tv = TextView(this)
            tv.text = labels[i]
            tv.textSize = 13.5f
            tv.setTextColor(if (i == sel) Color.WHITE else TXT)
            tv.background = round(if (i == sel) ACC else CHIP, 20)
            tv.setPadding(dp(14), dp(9), dp(14), dp(9))
            tv.setOnClickListener { onPick(i) }
            val lp = LinearLayout.LayoutParams(WRAP, WRAP)
            lp.marginEnd = dp(8)
            row.addView(tv, lp)
        }
        hs.addView(row)
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.topMargin = dp(8)
        parent.addView(hs, lp)
    }

    private fun slider(parent: LinearLayout, max: Int, value: Int, enabled: Boolean, onChange: (Int) -> Unit) {
        val sb = SeekBar(this)
        sb.max = max
        sb.progress = value
        sb.isEnabled = enabled
        sb.progressTintList = ColorStateList.valueOf(ACC)
        sb.thumbTintList = ColorStateList.valueOf(ACC)
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) onChange(p)
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.topMargin = dp(4)
        parent.addView(sb, lp)
    }

    private fun toggle(parent: LinearLayout, text: String, on: Boolean, onChange: (Boolean) -> Unit) {
        val sw = Switch(this)
        sw.text = text
        sw.setTextColor(TXT)
        sw.textSize = 14f
        sw.isChecked = on
        sw.setOnCheckedChangeListener { _, v -> onChange(v) }
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.topMargin = dp(10)
        parent.addView(sw, lp)
    }

    private fun colorDots(parent: LinearLayout, sel: Int, allowed: IntArray? = null, palette: IntArray = Cars.COLORS, onPick: (Int) -> Unit) {
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        keepHScroll("colori", hs)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        val shown = allowed?.toList() ?: Cars.COLORS.indices.toList()
        for (i in shown) {
            val v = View(this)
            val g = GradientDrawable()
            g.shape = GradientDrawable.OVAL
            g.setColor(palette[i] or 0xFF000000.toInt())
            g.setStroke(dp(3), if (i == sel) Color.WHITE else 0xFF3A3A4A.toInt())
            v.background = g
            v.setOnClickListener { onPick(i) }
            val lp = LinearLayout.LayoutParams(dp(34), dp(34))
            lp.marginEnd = dp(10)
            row.addView(v, lp)
        }
        hs.addView(row)
        val lp = LinearLayout.LayoutParams(MATCH, WRAP)
        lp.topMargin = dp(10)
        parent.addView(hs, lp)
    }

    // ---------- schermata ----------

    private fun render() {
        val y = scroll.scrollY
        for ((k, v) in hsViews) hsX[k] = v.scrollX
        hsViews.clear()
        cfg = Prefs.load(this)
        preview.cfg = cfg
        container.removeAllViews()
        val c = cfg
        val live = c.live

        val a = card("Meteo live e posizione")
        toggle(a, "Segui giorno, notte e meteo reali", live) { v ->
            put { putBoolean("live", v) }
            render()
        }
        label(a, "Alba, tramonto, meteo e vento reale arrivano da Open-Meteo per la tua posizione.")
        chips(a, listOf("Posizione (GPS)", "Scrivi il luogo"), c.locMode) { i ->
            put { putInt("locMode", i) }
            if (i == 0) requestGps()
            render()
        }
        if (c.locMode == 0) {
            actionButton(a, "Aggiorna dalla posizione del telefono") { requestGps() }
        } else {
            val input = EditText(this)
            input.hint = "Es. Roma, Napoli, Tokyo…"
            input.setHintTextColor(SUB)
            input.setTextColor(TXT)
            input.textSize = 14f
            input.isSingleLine = true
            input.background = round(CHIP, 14)
            input.setPadding(dp(14), dp(12), dp(14), dp(12))
            val ilp = LinearLayout.LayoutParams(MATCH, WRAP)
            ilp.topMargin = dp(10)
            a.addView(input, ilp)
            actionButton(a, "Cerca e usa questo luogo") {
                val q = input.text.toString().trim()
                if (q.isEmpty()) toast("Scrivi un luogo") else searchPlace(q)
            }
        }
        label(a, if (c.hasLoc) "Posizione: ${c.locName}" else "Nessuna posizione impostata: uso l'ora del telefono.")

        val s = card("Cielo")
        if (live) label(s, "Disattiva il meteo live per regolare ora, meteo e vento a mano.")
        val timeLbl = label(s, "Ora del giorno: ${fmtHour(c.hour)}")
        slider(s, 1439, (c.hour * 60f).toInt(), !live) { v ->
            timeLbl.text = "Ora del giorno: ${fmtHour(v / 60f)}"
            put { putFloat("hour", v / 60f); putInt("scene", -1) }
        }
        chips(s, Weather.NAMES.toList(), c.weather) { i ->
            if (live) toast("Disattiva il meteo live per regolare a mano") else {
                put { putInt("weather", i); putInt("scene", -1) }
                render()
            }
        }
        val intLbl = label(s, "Intensità: ${(c.intensity * 100).toInt()}%")
        slider(s, 100, (c.intensity * 100).toInt(), !live) { v ->
            intLbl.text = "Intensità: $v%"
            put { putFloat("intensity", v / 100f); putInt("scene", -1) }
        }
        val windLbl = label(
            s,
            "Vento: ${c.windSpeedKmh.toInt()} km/h da ${compassLabel(c.windDirectionDeg)}"
        )
        slider(s, 80, c.windSpeedKmh.toInt(), !live) { v ->
            windLbl.text = "Vento: $v km/h da ${compassLabel(cfg.windDirectionDeg)}"
            if (live) toast("Disattiva il meteo live per regolare a mano")
            else put { putFloat("windSpeedKmh", v.toFloat()) }
        }
        val windDirLbl = label(s, "Direzione vento: da ${compassLabel(c.windDirectionDeg)} (${c.windDirectionDeg.toInt()}°)")
        slider(s, 359, c.windDirectionDeg.toInt(), !live) { v ->
            windDirLbl.text = "Direzione vento: da ${compassLabel(v.toFloat())} ($v°)"
            windLbl.text = "Vento: ${cfg.windSpeedKmh.toInt()} km/h da ${compassLabel(v.toFloat())}"
            if (live) toast("Disattiva il meteo live per regolare a mano")
            else put { putFloat("windDirectionDeg", v.toFloat()) }
        }

        val cityCard = card("Città")
        val cityIndex = CityThemes.all.indexOfFirst { it.id == c.theme.id }.coerceAtLeast(0)
        chips(cityCard, CityThemes.NAMES.toList(), cityIndex) { i ->
            put { putInt("cityId", CityThemes.all[i].id) }
            render()
        }
        label(cityCard, c.theme.description)

        val sc = card("Scena")
        chips(sc, listOf("Personalizzata") + Scenes.NAMES.toList(), c.scene + 1) { i ->
            if (i == 0) put { putInt("scene", -1) } else Scenes.apply(this, i - 1)
            render()
        }
        label(sc, "Atmosfera")
        chips(sc, SceneRenderer.MOODS.toList(), c.mood) { i ->
            put { putInt("mood", i); putInt("scene", -1) }
            render()
        }

        if (c.theme != app.cityweather.city.TokyoTheme) {
            toggle(sc, "Ruota panoramica", c.ferris) { v ->
                put { putBoolean("ferris", v) }
            }
        }

        val car = card("Auto")
        chips(car, Cars.NAMES.toList(), c.car) { i ->
            put { putInt("carId", i) }
            render()
        }
        val fixedLbl = Cars.fixedColorLabel(c.car)
        if (fixedLbl != null) {
            label(car, fixedLbl)
        } else {
            label(car, "Colore")
            colorDots(car, Cars.effectiveColor(c.car, c.carColor), Cars.allowedColors(c.car), Cars.paletteFor(c.car)) { i ->
                put { putInt("carColorIdx", i) }
                render()
            }
        }
        val hlLbl = label(car, "Luminosità fari (notte): ${c.headlight}%")
        slider(car, 100, c.headlight, true) { v ->
            hlLbl.text = "Luminosità fari (notte): $v%"
            put { putInt("headlight", v) }
        }
        label(car, "Guida")
        chips(car, listOf("Normale", "Calma", "Veloce"), c.driving) { i ->
            put { putInt("driving", i) }
            render()
        }
        val posLbl = label(car, "Posizione scena: su ${(c.position * 100).toInt()}%")
        slider(car, 100, (c.position * 100).toInt(), true) { v ->
            posLbl.text = "Posizione scena: su $v%"
            put { putFloat("position", v / 100f) }
        }

        val ex = card("Esperienza")
        label(ex, "Frame rate")
        chips(ex, listOf("30 fps", "60 fps"), if (c.fps == 60) 1 else 0) { i ->
            put { putInt("fps", if (i == 1) 60 else 30) }
            render()
        }
        label(ex, "Qualità")
        chips(ex, listOf("Alta", "Bilanciata", "Risparmio"), c.quality) { i ->
            put { putInt("quality", i) }
            render()
        }
        toggle(ex, "Tocco interattivo (fuochi d'artificio)", c.touch) { v ->
            put { putBoolean("touch", v) }
        }
        toggle(ex, "Mostra contatore FPS", c.showFps) { v ->
            put { putBoolean("showFps", v) }
            render()
        }
        label(ex, "Il frame rate scende da solo con 'Risparmio' e il disegno si ferma quando lo sfondo non è visibile.")

        val up = card("Aggiornamenti")
        label(up, "Versione installata: v${Updater.installedCode(this)}")
        actionButton(up, "Cerca aggiornamenti") { checkUpdateManual() }

        scroll.post { scroll.scrollTo(0, y) }
    }
}