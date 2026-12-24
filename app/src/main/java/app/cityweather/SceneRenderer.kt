package app.cityweather

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import app.cityweather.Gfx.OPAQUE
import app.cityweather.Gfx.fmod
import app.cityweather.Gfx.gray
import app.cityweather.Gfx.lerpC
import app.cityweather.Gfx.op
import app.cityweather.Gfx.shade
import app.cityweather.Gfx.withA
import app.cityweather.city.CityTheme
import app.cityweather.city.DubaiTheme
import app.cityweather.city.SalernoNataleTheme
import app.cityweather.city.SalernoTheme
import app.cityweather.city.TokyoTheme
import app.cityweather.city.drawDubai
import app.cityweather.city.drawPaving
import app.cityweather.city.drawSalerno
import app.cityweather.city.drawSalernoNatale
import app.cityweather.city.TokyoEvents
import app.cityweather.city.drawTokyo
import app.cityweather.city.drawTokyoForeground
import app.cityweather.city.drawSeawall
import app.cityweather.city.luceGarland
import app.cityweather.city.luciA
import app.cityweather.city.salInCity
import app.cityweather.city.salInLuci
import app.cityweather.city.salLamp
import app.cityweather.effects.Astronomy
import app.cityweather.effects.MoonRenderer
import app.cityweather.effects.SeasonalEvent
import app.cityweather.effects.SeasonalEvents
import app.cityweather.effects.SeasonalState
import app.cityweather.effects.ShootingStars
import app.cityweather.effects.WetRoadState
import app.cityweather.effects.drawBursts
import app.cityweather.effects.drawFog
import app.cityweather.effects.drawPrecipitation
import app.cityweather.weather.Weather
import app.cityweather.weather.WeatherRepo
import app.cityweather.weather.WindState
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Renderer principale dello sfondo: tiene lo stato del frame e orchestra
 * cielo, strada, auto ed effetti. Il disegno specifico delle città vive in
 * `city/` (DubaiScene, SalernoScene), il meteo in `weather/` e gli effetti
 * (precipitazioni, nebbia, Luna, stelle cadenti, strada bagnata) in `effects/`.
 *
 * I membri `internal` sono lo stato condiviso con quelle funzioni di
 * estensione; non fanno parte di un'API pubblica.
 */
class SceneRenderer {

    companion object {
        val MOODS = arrayOf("Indaco Shuto", "Neo-teal", "Foschia Sakura", "Ambra dorata")
        private val SKY = arrayOf(
            intArrayOf(0x0B1030, 0x2A2150, 0x3B3A7A, 0xE8A0A0, 0x5F7FC8, 0xCFD8F0),
            intArrayOf(0x041C24, 0x0B4B55, 0x1F5F7A, 0xF2B880, 0x3B9EC4, 0xBFEBE6),
            intArrayOf(0x1D1030, 0x4A2A55, 0x7A4A8A, 0xFFB3C6, 0x8FA8E0, 0xFFDDE8),
            intArrayOf(0x15110F, 0x3A2A20, 0x6A3A3A, 0xFFB070, 0x4A90D0, 0xFFE9B0)
        )
        // Colori del cielo per ora (alba pesca/rosa, giorno azzurro, tramonto arancione, notte viola-nera) come nella reference.
        private val KH = floatArrayOf(0f, 3.25f, 5f, 5.75f, 6.75f, 7.25f, 8.5f, 10.5f, 12.75f, 15f, 16.25f, 17.25f, 18.5f, 19f, 20f, 20.75f, 22f, 24f)
        private val KT = intArrayOf(
            0x0A0B1E, 0x1F2040, 0x34305A, 0x3E3A66, 0x4A4678, 0x56568C, 0x6E80B8, 0x6FA0D8, 0x6EB0F0,
            0x6F9ADA, 0x7A78B8, 0x7C5E9E, 0x6A4A8E, 0x5A3E80, 0x2A2050, 0x181640, 0x12122E, 0x0A0B1E
        )
        private val KB = intArrayOf(
            0x151830, 0x4A3C5E, 0x9A6C88, 0xC47F8C, 0xE0A28E, 0xE6B1A0, 0xC8B8D0, 0xB4C8E8, 0xC0DDF8,
            0xB6C4E6, 0xE0A8B8, 0xF0A070, 0xF28A50, 0xE67A5A, 0xA04A78, 0x4A2E70, 0x2A2250, 0x151830
        )

        private fun skyAt(h: Float, arr: IntArray): Int {
            val hh = ((h % 24f) + 24f) % 24f
            var i = 0
            while (i < KH.size - 2 && hh >= KH[i + 1]) i++
            val t = ((hh - KH[i]) / (KH[i + 1] - KH[i])).coerceIn(0f, 1f)
            val sm = t * t * (3f - 2f * t)
            return lerpC(arr[i], arr[i + 1], sm)
        }

        internal val TINT = intArrayOf(0x6A5ACD, 0x2A7F8E, 0xB07A9A, 0x9A7A50)
        internal val WARM = intArrayOf(0xE8C890, 0x9FF0FF, 0xFFD0E0, 0xFFC870)
        internal val COOL = intArrayOf(0x7FB0D8, 0xE8C890, 0xA8B8F0, 0x9FD0F0)
        private val BOKEH = intArrayOf(0x3A8AA0, 0xB07A3A, 0x9A4A7A, 0xE0709A, 0x5CC8E0, 0xE8B050)
        internal const val PIF = 3.1415927f
        internal const val TILE = 1.4f
    }

    /** Stato risolto per il frame: ora solare, meteo, vento, Luna ed eventi. */
    private class Rs(
        val hour: Float,
        val weather: Int,
        val intensity: Float,
        val thunder: Boolean,
        val wind: WindState,
        val moonPhase: Float,
        val seasonal: SeasonalState,
        val month: Int,
        val day: Int,
        val dayOfWeek: Int,
        val hourOfDay: Float
    )

    internal class Bld(val x: Float, val w: Float, val h: Float, val tier: Int)
    internal class Burst(
        val x: Float, val y: Float, val t0: Float, val hue: Float,
        val scale: Float = 1f
    )

    internal val p = Paint(Paint.ANTI_ALIAS_FLAG)
    internal val path = Path()
    internal val rf = RectF()
    internal val far = ArrayList<Bld>()
    internal val mid = ArrayList<Bld>()
    internal val near = ArrayList<Bld>()
    internal val starX = FloatArray(140)
    internal val starY = FloatArray(140)
    internal val starS = FloatArray(140)
    internal val cloudX = FloatArray(8)
    internal val cloudY = FloatArray(8)
    internal val cloudS = FloatArray(8)
    internal val cloudV = FloatArray(8)
    internal val pxs = FloatArray(800)
    internal val pys = FloatArray(800)
    internal val prs = FloatArray(800)
    internal val bkX = FloatArray(18)
    internal val bkY = FloatArray(18)
    internal val bkS = FloatArray(18)
    internal val rainPts = FloatArray(800 * 4)
    internal val snowA = FloatArray(800 * 2)
    internal val snowB = FloatArray(800 * 2)
    internal val bursts = ArrayList<Burst>()
    internal val hsv = FloatArray(3)

    // movimento
    internal var lastT = 0f

    // Contatore FPS: frame realmente disegnati, misurati su finestre di 0,5 s.
    private var fpsWindowStart = 0f
    private var fpsFrames = 0
    private var fpsText = "-- FPS"
    private val fpsPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun drawFpsCounter(cv: Canvas, t: Float) {
        fpsFrames++
        val elapsed = t - fpsWindowStart
        if (elapsed < 0f || elapsed > 5f) {
            fpsWindowStart = t
            fpsFrames = 0
        } else if (elapsed >= 0.5f) {
            fpsText = "${Math.round(fpsFrames / elapsed)} FPS"
            fpsWindowStart = t
            fpsFrames = 0
        }
        val fp = fpsPaint
        fp.textSize = 34f * dens
        fp.typeface = android.graphics.Typeface.MONOSPACE
        fp.isFakeBoldText = true
        val tw = fp.measureText(fpsText)
        val padX = 16f * dens
        val padY = 9f * dens
        val right = W - 28f * dens
        val baseline = 128f * dens
        fp.style = Paint.Style.FILL
        fp.color = 0x99000000.toInt()
        cv.drawRoundRect(
            right - tw - padX, baseline - fp.textSize - padY + 4f * dens,
            right + padX, baseline + padY,
            12f * dens, 12f * dens, fp
        )
        fp.color = 0xFF7CFF6B.toInt()
        cv.drawText(fpsText, right - tw, baseline, fp)
    }
    internal var scroll = 0f
    internal var speedCur = 0f
    internal var windPos = 0f

    // stato del frame corrente
    internal var W = 1f
    internal var H = 1f
    internal var dens = 1f
    internal var roadY = 0f      // bordo alto della barriera
    internal var barH = 0f
    internal var asphY = 0f
    internal var rh = 0f         // altezza asfalto
    internal var edgeY = 0f
    internal var deckBot = 0f
    internal var baseY = 0f
    internal var night = 0f
    internal var tw1 = 0f
    internal var tw2 = 0f
    internal var light = 0f
    internal var cover = 0f
    internal var lightsOn = 0f
    internal var lampOn = 0f
    internal var q = 1f
    internal var mood = 0
    internal var top = 0
    // Cache per gli aloni morbidi di Tokyo: un solo gradiente unitario e un
    // filtro colore per tinta, così nel disegno non si alloca nulla.
    internal val glowShader = android.graphics.RadialGradient(
        0f, 0f, 1f,
        intArrayOf(0xFFFFFFFF.toInt(), 0x52FFFFFF, 0x00FFFFFF),
        floatArrayOf(0f, 0.38f, 1f),
        android.graphics.Shader.TileMode.CLAMP
    )
    internal val glowMatrix = android.graphics.Matrix()
    internal val glowFilters = HashMap<Int, android.graphics.LightingColorFilter>()
    internal var bot = 0
    internal var wx = 0
    internal var wi = 0f
    internal var theme: CityTheme = DubaiTheme
    internal var wind: WindState = WindState.CALM
    internal var moonPhase = 0.5f
    internal var seasonal: SeasonalState = SeasonalState()
    internal var calMonth = 1
    internal var calDay = 1
    internal var calDayOfWeek = 1
    internal var hourOfDay = 12f
    internal var wetness = 0f          // asfalto bagnato 0..1, con memoria
    internal var cloudPos = 0f         // deriva accumulata delle nuvole (vento)
    internal var fogPos = 0f           // deriva accumulata dei banchi di nebbia
    internal var seaPos = 0f           // deriva accumulata delle onde del mare

    private val wetRoad = WetRoadState()
    private val shootingStars = ShootingStars()
    private val burstRandom = java.util.Random(1234)
    private var seasonalFireworkTimer = 0f

    init {
        val rnd = java.util.Random(11)
        gen(far, rnd, 0.06f, 0.11f, 0.10f, 0.34f, 0.7f)
        gen(mid, rnd, 0.06f, 0.10f, 0.08f, 0.29f, 0.85f)
        gen(near, rnd, 0.05f, 0.09f, 0.05f, 0.23f, 1.0f)
        far.add(Bld(0.35f, 0.075f, 0.52f, 5))
        far.add(Bld(1.05f, 0.07f, 0.46f, 6))
        for (i in starX.indices) {
            starX[i] = rnd.nextFloat(); starY[i] = rnd.nextFloat(); starS[i] = rnd.nextFloat()
        }
        for (i in cloudX.indices) {
            cloudX[i] = rnd.nextFloat(); cloudY[i] = rnd.nextFloat()
            cloudS[i] = rnd.nextFloat(); cloudV[i] = 0.5f + rnd.nextFloat()
        }
        for (i in pxs.indices) {
            pxs[i] = rnd.nextFloat(); pys[i] = rnd.nextFloat(); prs[i] = rnd.nextFloat()
        }
        for (i in bkX.indices) {
            bkX[i] = rnd.nextFloat(); bkY[i] = rnd.nextFloat(); bkS[i] = rnd.nextFloat()
        }
    }

    private fun gen(list: ArrayList<Bld>, rnd: java.util.Random, minW: Float, maxW: Float,
                    minH: Float, maxH: Float, gap: Float) {
        var x = 0f
        while (x < TILE) {
            var w = minW + rnd.nextFloat() * (maxW - minW)
            if (x + w > TILE) w = TILE - x
            if (w < 0.02f) break
            list.add(Bld(x, w, minH + rnd.nextFloat() * (maxH - minH), rnd.nextInt(4)))
            x += w * gap
        }
    }

    fun burst(x: Float, y: Float) {
        bursts.add(Burst(x, y, lastT, (x * 7f + y * 3f + lastT * 40f) % 360f))
        if (bursts.size > 14) bursts.removeAt(0)
    }

    private fun seasonalBurst() {
        val hues = seasonal.fireworkHues
        val hue = if (hues.isEmpty()) burstRandom.nextFloat() * 360f
        else hues[burstRandom.nextInt(hues.size)] + burstRandom.nextFloat() * 24f - 12f
        bursts.add(
            Burst(
                x = W * (0.12f + burstRandom.nextFloat() * 0.76f),
                y = baseY * (0.16f + burstRandom.nextFloat() * 0.42f),
                t0 = lastT,
                hue = hue,
                scale = if (seasonal.event == SeasonalEvent.NEW_YEAR) 1.35f else 1.1f
            )
        )
        if (bursts.size > 14) bursts.removeAt(0)
    }

    private fun resolve(cfg: Config): Rs {
        val nowMs = System.currentTimeMillis()
        val phase = Astronomy.moonPhase(nowMs)
        if (cfg.live) {
            val d = WeatherRepo.data
            if (d != null) {
                // Ora locale del luogo scelto, non del telefono.
                val localMs = nowMs + d.utcOffsetSec * 1000L
                val hr = (localMs % 86400000L) / 3600000f
                val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
                cal.timeInMillis = localMs
                return Rs(
                    WeatherRepo.solarHour(hr, d.sunrise, d.sunset),
                    d.weather, d.intensity, d.thunder, d.wind, phase,
                    seasonalFor(cal, hr, manualHour = null),
                    cal.get(java.util.Calendar.MONTH) + 1,
                    cal.get(java.util.Calendar.DAY_OF_MONTH),
                    cal.get(java.util.Calendar.DAY_OF_WEEK),
                    hr
                )
            }
            val cal = java.util.Calendar.getInstance()
            val hr = cal.get(java.util.Calendar.HOUR_OF_DAY) +
                cal.get(java.util.Calendar.MINUTE) / 60f
            return Rs(hr, cfg.weather, cfg.intensity, false, cfg.manualWind, phase,
                seasonalFor(cal, hr, manualHour = null),
                cal.get(java.util.Calendar.MONTH) + 1,
                cal.get(java.util.Calendar.DAY_OF_MONTH),
                cal.get(java.util.Calendar.DAY_OF_WEEK), hr)
        }
        val cal = java.util.Calendar.getInstance()
        val realHour = cal.get(java.util.Calendar.HOUR_OF_DAY) +
            cal.get(java.util.Calendar.MINUTE) / 60f
        return Rs(cfg.hour, cfg.weather, cfg.intensity, false, cfg.manualWind, phase,
            seasonalFor(cal, realHour, manualHour = cfg.hour),
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH),
            cal.get(java.util.Calendar.DAY_OF_WEEK), cfg.hour)
    }

    /**
     * Evento stagionale per la data di [cal]. In modalità manuale l'evento è
     * attivo anche se l'ora impostata a mano cade nella finestra della
     * ricorrenza: così Capodanno si può provare in anteprima il 31 dicembre
     * senza aspettare mezzanotte.
     */
    private fun seasonalFor(
        cal: java.util.Calendar,
        realHour: Float,
        manualHour: Float?
    ): SeasonalState {
        val month = cal.get(java.util.Calendar.MONTH) + 1
        val day = cal.get(java.util.Calendar.DAY_OF_MONTH)
        val real = SeasonalEvents.resolve(month, day, realHour)
        if (real.event != SeasonalEvent.NONE || manualHour == null) return real
        val manual = SeasonalEvents.resolve(month, day, manualHour)
        return if (manual.event != SeasonalEvent.NONE) manual else real
    }

    fun draw(cv: Canvas, w: Int, h: Int, t: Float, cfg: Config) {
        val rawDt = t - lastT
        val dt = rawDt.coerceIn(0f, 0.1f)
        lastT = t
        W = w.toFloat(); H = h.toFloat(); dens = W / 1080f
        theme = cfg.theme
        p.reset()
        p.isAntiAlias = true
        val r = resolve(cfg)
        wx = r.weather; wi = r.intensity
        wind = r.wind
        moonPhase = r.moonPhase
        seasonal = r.seasonal
        calMonth = r.month
        calDay = r.day
        calDayOfWeek = r.dayOfWeek
        hourOfDay = r.hourOfDay
        mood = cfg.mood.coerceIn(0, 3)
        q = when (cfg.quality) { 0 -> 1f; 1 -> 0.7f; else -> 0.4f }

        // la velocità dell'auto comanda tutto lo sfondo
        val spdMul = when (cfg.driving) { 1 -> 0.55f; 2 -> 2.0f; else -> 1f }
        val target = W * 0.30f * spdMul
        speedCur += (target - speedCur) * min(1f, dt * 3f)
        scroll += speedCur * dt
        // Deriva delle precipitazioni: movimento dell'auto + vento reale.
        // Vento da ovest (screenX positiva) spinge neve e pioggia verso destra.
        windPos += (speedCur * 0.9f - wind.screenXKmh * W * 0.0045f) * dt
        cloudPos += (W * 0.008f + wind.screenXKmh * W * 0.00065f - speedCur * 0.01f) * dt
        fogPos += (wind.screenXKmh * W * 0.0016f - speedCur * 0.03f) * dt
        seaPos += (wind.screenXKmh * W * 0.0011f - speedCur * 0.03f) * dt

        val s = r.hour
        val e = sin((s - 6f) / 12f * PIF)
        tw1 = ((e + 0.15f) / 0.15f).coerceIn(0f, 1f)
        tw2 = (e / 0.4f).coerceIn(0f, 1f)
        night = 1f - ((e + 0.2f) / 0.4f).coerceIn(0f, 1f)
        light = ((e + 0.1f) / 0.5f).coerceIn(0f, 1f)
        cover = Weather.coverFor(wx, wi)
        lightsOn = max(max(night, min(1f, cover * 1.1f)), 0.12f)
        lampOn = max(night, min(1f, cover * 0.9f) * (night * 3f).coerceIn(0f, 1f))
        if (wx == Weather.FOG) {
            // Con la nebbia i lampioni si accendono e fanno alone anche di giorno.
            lightsOn = max(lightsOn, 0.35f + 0.45f * wi)
            lampOn = max(lampOn, (0.30f + 0.55f * wi) * (0.35f + 0.65f * night))
        }
        // Strada bagnata con memoria: usa il tempo reale trascorso, anche se
        // lo sfondo è rimasto nascosto a lungo.
        wetness = wetRoad.update(rawDt.coerceIn(0f, 6f * 3600f), wx, wi, wind, light)

        val sk = SKY[mood]
        val oldTop = lerpC(lerpC(sk[0], sk[2], tw1), sk[4], tw2)
        val oldBot = lerpC(lerpC(sk[1], sk[3], tw1), sk[5], tw2)
        val kfTop = skyAt(s, KT)
        val kfBot = skyAt(s, KB)
        // atmosfera "Indaco" = palette della reference; le altre la mescolano con il proprio carattere
        top = if (mood == 0) kfTop else lerpC(kfTop, oldTop, 0.5f)
        bot = if (mood == 0) kfBot else lerpC(kfBot, oldBot, 0.5f)
        val dk = cover * 0.65f
        top = lerpC(top, lerpC(gray(top), 0x000000, 0.15f), dk)
        bot = lerpC(bot, lerpC(gray(bot), 0x000000, 0.15f), dk)
        if (wx == Weather.FOG) {
            val fogSky = lerpC(0x6E7488, 0xC9CEDA, light)
            top = lerpC(top, fogSky, 0.38f + 0.30f * wi)
            bot = lerpC(bot, fogSky, 0.48f + 0.34f * wi)
        }

        // geometria del viadotto
        roadY = H * (0.665f - 0.14f * cfg.position)
        barH = H * 0.017f
        asphY = roadY + barH
        rh = H * 0.063f
        edgeY = asphY + rh
        deckBot = edgeY + H * 0.030f
        baseY = roadY

        drawSky(cv)
        drawSkyGlow(cv)
        drawStars(cv)
        shootingStars.draw(
            cv, p, W, baseY, lastT, night, cover, q,
            seasonal.meteorMultiplier, dens
        )
        drawBodies(cv, s)
        drawClouds(cv)
        drawPlane(cv)
        drawHeli(cv)
        when (theme) {
            SalernoTheme, SalernoNataleTheme -> drawSalerno(cv, cfg)
            TokyoTheme -> drawTokyo(cv, cfg)
            else -> drawDubai(cv, cfg)
        }
        drawFog(cv, foreground = false)
        drawRoad(cv)
        if (theme.hasSea) drawSeawall(cv)
        drawWetRoad(cv)
        if (theme == TokyoTheme) drawTokyoForeground(cv, cfg)
        drawRoadReflections(cv)
        drawLamps(cv)
        if (theme.isChristmas) drawSalernoNatale(cv)
        drawCar(cv, cfg)
        drawSeasonalOverlay(cv, dt)
        drawPrecipitation(cv, r.thunder)
        drawFog(cv, foreground = true)
        drawBursts(cv)
        if (cfg.showFps) drawFpsCounter(cv, t)
    }


    internal fun layerCol(day: Int, nightC: Int, haze: Float): Int {
        var c = lerpC(day, nightC, night)
        c = lerpC(c, bot, haze)
        c = lerpC(c, TINT[mood], 0.10f)
        return lerpC(c, gray(c), cover * 0.3f)
    }

    private fun drawSky(cv: Canvas) {
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = LinearGradient(0f, 0f, 0f, baseY, top, bot, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, W, H, p)
        // dissolvenza verso il nero in alto (di notte), come nella reference
        val fade = 0.78f * night * night * (1f - cover * 0.3f)
        if (fade > 0.01f) {
            p.shader = LinearGradient(
                0f, 0f, 0f, baseY * 0.62f,
                withA(0x000000, fade), withA(0x000000, 0f), Shader.TileMode.CLAMP
            )
            cv.drawRect(0f, 0f, W, baseY * 0.62f, p)
        }
        p.shader = null
    }

    private fun skyBlob(cv: Canvas, x: Float, y: Float, r: Float, sy: Float, c: Int, a: Float) {
        if (a <= 0.01f) return
        cv.save()
        cv.translate(x, y)
        cv.scale(1f, sy)
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = RadialGradient(0f, 0f, r, withA(c, a), withA(c, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, r, p)
        cv.restore()
        p.shader = null
    }

    /** Aloni nel cielo (come nella reference): azzurro dietro lo skyline a sinistra, viola a destra, foschia all'orizzonte. */
    private fun drawSkyGlow(cv: Canvas) {
        val k = (1f - cover * 0.6f)
        val blue = lerpC(0x2C4CB0, TINT[mood], 0.35f)
        val violet = lerpC(0x5A3FA0, TINT[mood], 0.35f)
        skyBlob(cv, W * 0.30f, baseY * 0.58f, W * 0.62f, 1.25f, blue, (0.08f + 0.20f * night) * k)
        skyBlob(cv, W * 0.88f, baseY * 0.66f, W * 0.55f, 1.15f, violet, (0.05f + 0.15f * night) * k)
        skyBlob(cv, W * 0.50f, baseY * 0.97f, W * 0.95f, 0.45f, violet, (0.06f + 0.16f * night) * k)
    }

    private fun drawStars(cv: Canvas) {
        val a = (1f - tw1) * (1f - cover * 1.2f)
        if (a <= 0.03f) return
        val n = (starX.size * (0.4f + 0.6f * q)).toInt()
        for (i in 0 until n) {
            val tw = 0.55f + 0.45f * sin(lastT * (0.8f + starS[i]) + i)
            p.color = withA(0xFFFFFF, a * tw)
            cv.drawCircle(starX[i] * W, starY[i] * baseY * 0.85f, (0.8f + starS[i] * 1.4f) * dens, p)
        }
    }

    private fun drawBodies(cv: Canvas, s: Float) {
        val pr = (s - 6f) / 12f
        if (pr > -0.04f && pr < 1.04f) {
            val x = W * (0.12f + 0.76f * pr)
            val y = baseY * 0.9f - sin(pr.coerceIn(0f, 1f) * PIF) * baseY * 0.66f
            val a = 1f - cover * 0.6f
            val col = lerpC(0xFFB070, 0xFFF4D0, tw2)
            p.color = OPAQUE
            p.shader = RadialGradient(x, y, W * 0.22f, withA(col, 0.5f * a), withA(col, 0f), Shader.TileMode.CLAMP)
            cv.drawCircle(x, y, W * 0.22f, p)
            p.shader = null
            p.color = withA(lerpC(col, 0xC9B8B0, cover), a)
            cv.drawCircle(x, y, W * 0.055f, p)
        }
        val mp = (fmod(s + 12f, 24f) - 6f) / 12f
        if (mp in 0f..1f) {
            val x = W * (0.12f + 0.76f * mp)
            val y = baseY * 0.9f - sin(mp * PIF) * baseY * 0.66f
            val edge = (min(mp, 1f - mp) * 8f).coerceIn(0f, 1f)
            val a = edge * (1f - cover * 0.55f)
            // Fase lunare reale del giorno; a Halloween la Luna si tinge d'arancio.
            MoonRenderer.draw(
                cv, p, path, rf, x, y, W * 0.045f, moonPhase, a,
                warmTint = seasonal.event == SeasonalEvent.HALLOWEEN
            )
        }
    }

    private fun drawClouds(cv: Canvas) {
        if (wx == Weather.FOG) return // la nebbia sostituisce le nuvole basse
        val nVis = (3 + cover * 5f + 0.5f).toInt().coerceAtMost(8)
        val a0 = 0.22f + 0.30f * cover
        var col = lerpC(lerpC(0x3A3C60, 0xE8E0F0, light), 0x5A6073, cover * 0.5f)
        col = lerpC(bot, col, 0.7f)
        val span = W * 1.5f
        for (i in 0 until nVis) {
            // Deriva accumulata: direzione e velocità seguono il vento reale.
            val x = fmod(cloudX[i] * span + cloudPos * cloudV[i], span) - W * 0.25f
            val y = baseY * (0.08f + cloudY[i] * 0.40f)
            val cw = W * (0.12f + cloudS[i] * 0.14f) * (1f + wind.strength * 0.35f)
            val ch = cw * 0.16f
            p.color = withA(col, a0)
            rf.set(x - cw * 0.5f, y - ch * 0.5f, x + cw * 0.5f, y + ch * 0.5f)
            cv.drawOval(rf, p)
            p.color = withA(col, a0 * 0.8f)
            rf.set(x - cw * 0.3f, y - ch * 1.0f, x + cw * 0.25f, y)
            cv.drawOval(rf, p)
            rf.set(x + cw * 0.05f, y - ch * 0.8f, x + cw * 0.45f, y + ch * 0.1f)
            cv.drawOval(rf, p)
            p.color = withA(col, a0 * 0.7f)
            cv.drawRect(x - cw * 0.55f, y + ch * 0.3f, x + cw * 0.35f, y + ch * 0.3f + 2f * dens, p)
            cv.drawRect(x - cw * 0.2f, y + ch * 0.6f, x + cw * 0.5f, y + ch * 0.6f + 2f * dens, p)
        }
    }

    private fun drawPlane(cv: Canvas) {
        val dur = 22f
        val ph = fmod(lastT + 20f, 70f)
        if (ph >= dur) return
        val s = W * 0.07f
        val x = W * 1.1f - (ph / dur) * (W * 1.3f)
        val y = baseY * 0.20f + sin(ph * 0.3f) * H * 0.003f
        val col = lerpC(0xE6E8F2, 0x30344D, night * 0.7f)
        p.color = OPAQUE
        p.shader = LinearGradient(x + s * 0.5f, y, x + s * 0.5f + W * 0.35f, y,
            withA(0xFFFFFF, 0.28f * (1f - night * 0.6f)), withA(0xFFFFFF, 0f), Shader.TileMode.CLAMP)
        cv.drawRect(x + s * 0.5f, y - 1.5f * dens, x + s * 0.5f + W * 0.35f, y + 1.5f * dens, p)
        p.shader = null
        p.color = op(col)
        rf.set(x - s * 0.5f, y - s * 0.05f, x + s * 0.5f, y + s * 0.05f)
        cv.drawOval(rf, p)
        path.reset()
        path.moveTo(x + s * 0.38f, y - s * 0.04f); path.lineTo(x + s * 0.52f, y - s * 0.17f)
        path.lineTo(x + s * 0.60f, y - s * 0.17f); path.lineTo(x + s * 0.52f, y - s * 0.03f); path.close()
        cv.drawPath(path, p)
        p.color = op(shade(col, 0.85f))
        path.reset()
        path.moveTo(x - s * 0.05f, y); path.lineTo(x + s * 0.12f, y)
        path.lineTo(x + s * 0.30f, y + s * 0.13f); path.lineTo(x + s * 0.18f, y + s * 0.13f); path.close()
        cv.drawPath(path, p)
        if (night > 0.1f) {
            val on = (lastT * 1.5f).toInt() % 2 == 0
            p.color = withA(if (on) 0xFF3B30 else 0xFFFFFF, night)
            cv.drawCircle(x, y + s * 0.06f, 2.5f * dens, p)
            p.xfermode = Gfx.ADD
            p.color = OPAQUE
            p.shader = RadialGradient(
                x, y + s * 0.06f, 16f * dens,
                withA(if (on) 0xFF5A4A else 0xFFFFFF, 0.55f * night), withA(0xFFFFFF, 0f), Shader.TileMode.CLAMP
            )
            cv.drawCircle(x, y + s * 0.06f, 16f * dens, p)
            p.shader = null
            p.xfermode = null
        }
    }

    private fun drawHeli(cv: Canvas) {
        val dur = 26f
        val ph = fmod(lastT + 45f, 90f)
        if (ph >= dur) return
        val s = W * 0.06f
        val x = -W * 0.15f + (ph / dur) * (W * 1.3f)
        val y = baseY * 0.40f + sin(lastT * 0.7f) * H * 0.004f
        val col = lerpC(0x3A3F55, 0x15172A, night)
        p.color = op(col)
        rf.set(x - s * 0.3f, y - s * 0.1f, x + s * 0.3f, y + s * 0.1f)
        cv.drawOval(rf, p)
        path.reset()
        path.moveTo(x - s * 0.25f, y - s * 0.04f); path.lineTo(x - s * 0.75f, y - s * 0.08f)
        path.lineTo(x - s * 0.75f, y - s * 0.03f); path.lineTo(x - s * 0.25f, y + s * 0.04f); path.close()
        cv.drawPath(path, p)
        cv.drawRect(x - s * 0.03f, y - s * 0.16f, x + s * 0.03f, y - s * 0.08f, p)
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = max(1.5f, 2f * dens)
        val blade = s * 0.85f * (0.35f + 0.65f * abs(sin(lastT * 25f)))
        cv.drawLine(x - blade, y - s * 0.16f, x + blade, y - s * 0.16f, p)
        cv.drawLine(x - s * 0.15f, y + s * 0.16f, x + s * 0.2f, y + s * 0.16f, p)
        cv.drawCircle(x - s * 0.75f, y - s * 0.05f, s * 0.07f, p)
        p.style = Paint.Style.FILL
        if (night > 0.1f) {
            val on = (lastT * 2f).toInt() % 2 == 0
            p.color = withA(0xFF3B30, if (on) night else night * 0.2f)
            cv.drawCircle(x - s * 0.75f, y - s * 0.06f, 2.5f * dens, p)
        }
        if (night > 0.3f) {
            p.xfermode = Gfx.ADD
            p.color = OPAQUE
            p.shader = LinearGradient(x + s * 0.2f, y + s * 0.1f, x + s * 0.5f, y + s * 1.8f,
                withA(0xFFF1C8, 0.22f * night), withA(0xFFF1C8, 0f), Shader.TileMode.CLAMP)
            path.reset()
            path.moveTo(x + s * 0.2f, y + s * 0.1f); path.lineTo(x + s * 0.10f, y + s * 1.8f)
            path.lineTo(x + s * 0.95f, y + s * 1.8f); path.close()
            cv.drawPath(path, p)
            p.shader = null
            p.xfermode = null
        }
    }

    internal fun hash(a: Int, b: Int, c: Int): Int {
        var h = a * 73856093 xor b * 19349663 xor c * 83492791
        h = h xor (h ushr 13)
        return h and 0x7fffffff
    }


    internal fun drawHaze(cv: Canvas) {
        val hz = lerpC(bot, 0x5A6AD8, night * 0.35f)
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = LinearGradient(
            0f, baseY - H * 0.28f, 0f, baseY,
            withA(hz, 0f), withA(hz, 0.32f + 0.3f * cover), Shader.TileMode.CLAMP
        )
        cv.drawRect(0f, baseY - H * 0.28f, W, baseY, p)
        p.shader = null
    }


    private fun drawRoad(cv: Canvas) {
        if (theme.usesPaving) {
            drawPaving(cv)
        } else {
            p.style = Paint.Style.FILL
            p.color = OPAQUE
            p.shader = LinearGradient(0f, deckBot, 0f, H,
                op(lerpC(0x3A3A48, 0x0E0E16, night)), op(lerpC(0x20202C, 0x07070C, night)), Shader.TileMode.CLAMP)
            cv.drawRect(0f, deckBot, W, H, p)
            p.shader = null
            // bolle di luce nel livello sotto il viadotto: disegnate PRIMA dei pilastri
            if (night > 0.3f || wetness > 0.18f || wx == Weather.SNOW) {
                cv.save()
                cv.clipRect(0f, deckBot, W, H)
                drawBokeh(cv)
                cv.restore()
            }
            val sp = W * 0.55f
            val x0 = fmod(-scroll + W * 0.1f, sp)
            p.color = op(lerpC(0x5C5C6C, 0x1E1E2A, night))
            var k = -1
            while (k * sp + x0 < W + sp) {
                val x = x0 + k * sp
                cv.drawRect(x, deckBot, x + W * 0.05f, H, p)
                k++
            }
        }
        p.color = op(lerpC(0x7A7585, 0x2A2A38, night))
        cv.drawRect(0f, edgeY, W, deckBot, p)
        p.color = withA(0x000000, 0.25f)
        cv.drawRect(0f, edgeY + H * 0.012f, W, deckBot, p)
        // L'asfalto bagnato è più scuro; resta così anche dopo la pioggia,
        // finché non si asciuga gradualmente.
        val asphalt = lerpC(lerpC(0x403F4A, 0x181920, night), 0x101018, wetness * 0.55f)
        p.color = op(asphalt)
        cv.drawRect(0f, asphY, W, edgeY, p)
        p.color = withA(0xC8C8D8, 0.32f - 0.12f * night)
        cv.drawRect(0f, asphY + rh * 0.06f, W, asphY + rh * 0.06f + H * 0.0025f, p)
        cv.drawRect(0f, edgeY - rh * 0.10f, W, edgeY - rh * 0.10f + H * 0.0025f, p)
        p.color = withA(0xFFFFFF, 0.80f - 0.15f * night)
        val dw = W * 0.072f
        val per = W * 0.174f
        var dx = fmod(-scroll, per) - per
        val dy = asphY + rh * 0.52f
        while (dx < W) {
            rf.set(dx, dy, dx + dw, dy + H * 0.0045f)
            cv.drawRoundRect(rf, H * 0.0022f, H * 0.0022f, p)
            dx += per
        }
        if (wetness > 0.02f) {
            p.color = withA(0xBFD0FF, 0.12f * wetness)
            cv.drawRect(0f, asphY, W, edgeY, p)
        }
        p.color = op(lerpC(0xB4A79F, 0x70655F, night))
        cv.drawRect(0f, roadY, W, asphY, p)
        p.color = withA(0x000000, 0.22f)
        val bs = W * 0.12f
        var bx = fmod(-scroll, bs) - bs
        while (bx < W) {
            cv.drawRect(bx, roadY, bx + 2f * dens, asphY, p)
            bx += bs
        }
        p.color = withA(0xFFFFFF, 0.28f + 0.2f * lightsOn)
        cv.drawRect(0f, roadY, W, roadY + H * 0.003f, p)
        p.color = withA(0x14141C, 0.65f)
        cv.drawRect(0f, asphY, W, asphY + H * 0.004f, p)
        if (wx == Weather.SNOW) {
            p.color = withA(0xFFFFFF, 0.8f * wi)
            cv.drawRect(0f, roadY - H * 0.002f, W, roadY + H * 0.004f, p)
        }
    }

    /** Riflessi dei lampioni sull'asfalto: striscia verticale calda nella corsia, più forte e con luccichio quando piove. */
    private fun drawRoadReflections(cv: Canvas) {
        if (lampOn <= 0.05f) return
        val wet = wetness
        val sp = W * 0.53f
        val x0 = fmod(-scroll + W * 0.04f, sp)
        val arm = W * theme.lampArmFactor
        val a = (0.16f + 0.30f * wet) * lampOn
        val cy = asphY + rh * 0.58f
        val ry = rh * 0.62f
        val rx = W * 0.035f
        cv.save()
        cv.clipRect(0f, asphY, W, edgeY)
        p.style = Paint.Style.FILL
        p.xfermode = Gfx.ADD
        var k = -1
        while (k * sp + x0 < W + sp) {
            val hx = x0 + k * sp + arm
            cv.save()
            cv.translate(hx, cy)
            cv.scale(rx / ry, 1f)
            p.color = OPAQUE
            p.shader = RadialGradient(0f, 0f, ry, withA(0xF5E6B8, a), withA(0xF5E6B8, 0f), Shader.TileMode.CLAMP)
            cv.drawCircle(0f, 0f, ry, p)
            cv.restore()
            if (wet > 0.05f) {
                p.shader = null
                for (j in 0 until 3) {
                    val ph = sin(lastT * 1.3f + j * 2.1f + k) * 0.5f + 0.5f
                    val w = rx * (0.35f + 0.5f * ph)
                    val yy = asphY + rh * (0.25f + 0.22f * j)
                    p.color = withA(0xFFF1D0, 0.35f * wet * lampOn * (0.4f + 0.6f * ph))
                    rf.set(hx - w, yy, hx + w, yy + H * 0.0012f)
                    cv.drawRect(rf, p)
                }
            }
            k++
        }
        p.shader = null
        p.xfermode = null
        cv.restore()
    }

    private fun drawLamps(cv: Canvas) {
        val sp = W * 0.53f
        val x0 = fmod(-scroll + W * 0.04f, sp)
        val ph = H * 0.12f
        val ty = roadY - ph
        val arm = W * theme.lampArmFactor
        var k = -1
        while (k * sp + x0 < W + sp) {
            val lx = x0 + k * sp
            val hx = lx + arm
            val hy = ty + 8f * dens
            if (theme.hasArtistLights && luciA() > 0.05f && salInCity(lx + scroll) && salInCity(lx + sp + scroll)) luceGarland(cv, hx, hy, sp, k, salInLuci(lx + scroll))
            if (lampOn > 0.05f) {
                p.xfermode = Gfx.ADD
                p.style = Paint.Style.FILL
                p.color = OPAQUE
                val haloR = W * if (wx == Weather.FOG) 0.17f else 0.11f
                val haloA = (if (wx == Weather.FOG) 0.62f else 0.45f) * lampOn
                p.shader = RadialGradient(hx, hy, haloR, withA(0xF5E6B8, haloA), withA(0xF5E6B8, 0f), Shader.TileMode.CLAMP)
                cv.drawCircle(hx, hy, haloR, p)
                // chiazza di luce dove il cono tocca il parapetto
                cv.save()
                cv.translate(hx, roadY)
                cv.scale(1f, 0.20f)
                p.color = OPAQUE
                p.shader = RadialGradient(0f, 0f, W * 0.09f, withA(0xF5E6B8, 0.30f * lampOn), withA(0xF5E6B8, 0f), Shader.TileMode.CLAMP)
                cv.drawCircle(0f, 0f, W * 0.09f, p)
                cv.restore()
                p.color = OPAQUE
                p.shader = LinearGradient(hx, hy, hx, roadY, withA(0xF5E6B8, 0.30f * lampOn), withA(0xF5E6B8, 0.05f * lampOn), Shader.TileMode.CLAMP)
                path.reset()
                path.moveTo(hx - 3f * dens, hy)
                path.lineTo(hx + 3f * dens, hy)
                path.lineTo(hx + W * 0.082f, roadY)
                path.lineTo(hx - W * 0.082f, roadY)
                path.close()
                cv.drawPath(path, p)
                p.shader = null
                p.xfermode = null
            }
            if (theme.hasArtistLights) {
                salLamp(cv, lx, ty, hy, salInCity(lx + scroll))
            } else {
                p.style = Paint.Style.FILL
                p.color = op(lerpC(0x9A9AA8, 0x4A4B56, night))
                cv.drawRect(lx - 3f * dens, ty + 6f * dens, lx + 3f * dens, roadY + barH * 0.3f, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 5f * dens
                p.strokeCap = Paint.Cap.ROUND
                path.reset()
                path.moveTo(lx, ty + 14f * dens)
                path.quadTo(lx, ty - 3f * dens, lx + arm * 0.55f, ty)
                path.quadTo(lx + arm * 0.85f, ty - 1f * dens, hx, hy - 4f * dens)
                cv.drawPath(path, p)
                p.style = Paint.Style.FILL
                p.color = if (lampOn > 0.05f) withA(0xFFF6D8, 0.6f + 0.4f * lampOn) else 0xFFC9CCDA.toInt()
                rf.set(hx - 11f * dens, hy - 4f * dens, hx + 11f * dens, hy + 4f * dens)
                cv.drawOval(rf, p)
            }
            k++
        }
    }

    internal val lampRelBuf = FloatArray(4)

    /** Posizione dei lampioni vicini all'auto, in unità u relative al centro dell'auto (per illuminarla quando ci passa sotto). */
    private fun nearLamps(cx: Float, u: Float): Int {
        val sp = W * 0.53f
        val x0 = fmod(-scroll + W * 0.04f, sp)
        val arm = W * theme.lampArmFactor
        var n = 0
        var k = -1
        while (k * sp + x0 < W + sp && n < lampRelBuf.size) {
            val hx = x0 + k * sp + arm
            val rel = (hx - cx) / u
            if (rel > -1.3f && rel < 1.3f) lampRelBuf[n++] = rel
            k++
        }
        return n
    }

    private fun drawCar(cv: Canvas, cfg: Config) {
        val spdFrac = (speedCur / (W * 0.30f)).coerceIn(0f, 1.6f)
        val u = W * 0.345f
        val gy = roadY + H * 0.064f
        val bob = sin(lastT * 11f) * u * 0.0016f * spdFrac
        val cx = W * 0.31f
        val colorRgb = Cars.COLORS[Cars.effectiveColor(cfg.car, cfg.carColor)]
        val nl = if (lampOn > 0.05f) nearLamps(cx, u) else 0
        cv.save()
        cv.translate(cx, gy + bob)
        Cars.draw(cv, p, path, cfg.car, u, op(colorRgb), night, lightsOn, lastT, scroll, lampRelBuf, nl, lampOn, cfg.headlight / 100f, wetness)
        cv.restore()
        p.style = Paint.Style.FILL
        p.shader = null
        p.xfermode = null
    }

    /**
     * Pozzanghere e velo d'acqua sull'asfalto. Compaiono con [wetness] e
     * svaniscono man mano che la strada si asciuga, anche a pioggia finita.
     */
    private fun drawWetRoad(cv: Canvas) {
        if (wetness <= 0.03f) return
        cv.save()
        cv.clipRect(0f, asphY, W, edgeY)
        p.style = Paint.Style.FILL
        // Velo riflettente del cielo sull'asfalto.
        p.color = OPAQUE
        p.shader = LinearGradient(
            0f, asphY, 0f, edgeY,
            withA(lerpC(bot, 0xBFD0FF, 0.35f), 0.20f * wetness),
            withA(0x0A0E1A, 0.10f * wetness),
            Shader.TileMode.CLAMP
        )
        cv.drawRect(0f, asphY, W, edgeY, p)
        p.shader = null
        // Pozzanghere allungate che scorrono con la strada.
        val n = (7 + 9 * wetness).toInt()
        for (i in 0 until n) {
            val h = hash(i, 71, 3)
            val fx = (h % 1000) / 1000f
            val fy = ((h shr 10) % 1000) / 1000f
            val span = W * 1.35f
            val x = fmod(fx * span - scroll, span) - W * 0.18f
            val y = asphY + rh * (0.16f + 0.76f * fy)
            val rx = W * (0.035f + 0.075f * ((h shr 5) % 10) / 10f) * (0.5f + wetness)
            val ry = rh * (0.05f + 0.07f * fy)
            val twinkle = 0.75f + 0.25f * sin(lastT * 1.7f + i * 2.3f)
            p.color = withA(
                lerpC(0x8FA8D8, 0xFFE2B0, lampOn * 0.65f),
                0.16f * wetness * twinkle
            )
            rf.set(x - rx, y - ry, x + rx, y + ry)
            cv.drawOval(rf, p)
            p.color = withA(0xFFFFFF, 0.10f * wetness * twinkle)
            rf.set(x - rx * 0.55f, y - ry * 0.45f, x + rx * 0.55f, y + ry * 0.2f)
            cv.drawOval(rf, p)
        }
        cv.restore()
    }

    /**
     * Ricorrenze automatiche: fuochi a Capodanno, Ferragosto, Natale,
     * Halloween e San Valentino; scintillii natalizi e pipistrelli a Halloween.
     */
    private fun drawSeasonalOverlay(cv: Canvas, dt: Float) {
        val state = seasonal
        // Hanabi estivi: solo Tokyo, riusano le esplosioni già esistenti.
        if (theme == TokyoTheme &&
            TokyoEvents.resolve(calMonth, calDay, calDayOfWeek, hourOfDay).hanabi &&
            night > 0.25f && cover < 0.92f
        ) {
            seasonalFireworkTimer -= dt
            if (seasonalFireworkTimer <= 0f) {
                seasonalBurst()
                seasonalFireworkTimer = 0.9f * (0.65f + burstRandom.nextFloat() * 0.7f)
            }
        }
        if (state.event == SeasonalEvent.NONE) return

        if (state.hasAutomaticFireworks && night > 0.25f && cover < 0.92f) {
            seasonalFireworkTimer -= dt
            if (seasonalFireworkTimer <= 0f) {
                seasonalBurst()
                seasonalFireworkTimer = state.fireworkIntervalSec *
                    (0.65f + burstRandom.nextFloat() * 0.7f)
            }
        }

        when (state.event) {
            SeasonalEvent.CHRISTMAS -> {
                // Scintillii dorati che scendono lentamente, come neve luminosa.
                if (night <= 0.15f) return
                p.style = Paint.Style.FILL
                for (i in 0 until 42) {
                    val fall = H * (0.018f + 0.030f * starS[i])
                    val y = fmod(starY[i] * H + lastT * fall, H)
                    val x = fmod(
                        starX[i] * W + sin(lastT * 0.8f + i) * W * 0.012f +
                            wind.screenXKmh * W * 0.0004f * lastT,
                        W
                    )
                    val tw = 0.45f + 0.55f * sin(lastT * 2.6f + i * 1.7f)
                    p.color = withA(
                        if (i % 4 == 0) 0xFFD9E8 else 0xFFE8B0,
                        night * tw * 0.75f * (1f - cover * 0.6f)
                    )
                    cv.drawCircle(x, y, (1.4f + starS[i] * 2.0f) * dens, p)
                }
            }
            SeasonalEvent.HALLOWEEN -> {
                if (night <= 0.25f) return
                // Pipistrelli stilizzati che attraversano il cielo.
                p.style = Paint.Style.STROKE
                p.strokeCap = Paint.Cap.ROUND
                p.strokeWidth = max(1.6f, 2.6f * dens)
                p.color = withA(0x0B0B16, 0.85f * night)
                for (i in 0 until 5) {
                    val speed = W * (0.045f + 0.012f * i)
                    val x = fmod(lastT * speed + i * W * 0.37f, W * 1.3f) - W * 0.15f
                    val y = baseY * (0.16f + 0.07f * i) + sin(lastT * 1.4f + i * 2.1f) * H * 0.012f
                    val flap = sin(lastT * 11f + i * 1.9f) * H * 0.008f
                    val wing = W * 0.020f
                    path.reset()
                    path.moveTo(x - wing, y - flap)
                    path.quadTo(x - wing * 0.45f, y + H * 0.006f, x, y)
                    path.quadTo(x + wing * 0.45f, y + H * 0.006f, x + wing, y - flap)
                    cv.drawPath(path, p)
                }
                p.style = Paint.Style.FILL
            }
            else -> Unit
        }
    }

    internal fun drawBokeh(cv: Canvas) {
        val a = 0.07f + 0.10f * max(night, lampOn)
        p.style = Paint.Style.FILL
        val n = minOf(bkX.size, 9)
        for (i in 0 until n) {
            val x = fmod(bkX[i] * W - scroll * 0.3f * (0.5f + bkS[i]), W)
            val y = deckBot + (H - deckBot) * (0.10f + 0.86f * bkY[i])
            val r = W * (0.012f + 0.022f * bkS[i])
            val c = BOKEH[i % BOKEH.size]
            p.color = OPAQUE
            p.shader = RadialGradient(
                x, y, r,
                intArrayOf(withA(c, a * 0.50f), withA(c, a * 0.80f), withA(c, 0f)),
                floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP
            )
            cv.drawCircle(x, y, r, p)
        }
        p.shader = null
    }
}
