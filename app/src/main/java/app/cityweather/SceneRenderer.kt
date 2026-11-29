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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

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

        private val TINT = intArrayOf(0x6A5ACD, 0x2A7F8E, 0xB07A9A, 0x9A7A50)
        private val WARM = intArrayOf(0xE8C890, 0x9FF0FF, 0xFFD0E0, 0xFFC870)
        private val COOL = intArrayOf(0x7FB0D8, 0xE8C890, 0xA8B8F0, 0x9FD0F0)
        private val BOKEH = intArrayOf(0x3A8AA0, 0xB07A3A, 0x9A4A7A, 0xE0709A, 0x5CC8E0, 0xE8B050)
        private const val PIF = 3.1415927f
        private const val TILE = 1.4f
    }

    private class Rs(val hour: Float, val weather: Int, val intensity: Float, val thunder: Boolean)
    private class Bld(val x: Float, val w: Float, val h: Float, val tier: Int)
    private class Burst(val x: Float, val y: Float, val t0: Float, val hue: Float)

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rf = RectF()
    private val far = ArrayList<Bld>()
    private val mid = ArrayList<Bld>()
    private val near = ArrayList<Bld>()
    private val starX = FloatArray(140)
    private val starY = FloatArray(140)
    private val starS = FloatArray(140)
    private val cloudX = FloatArray(8)
    private val cloudY = FloatArray(8)
    private val cloudS = FloatArray(8)
    private val cloudV = FloatArray(8)
    private val pxs = FloatArray(800)
    private val pys = FloatArray(800)
    private val prs = FloatArray(800)
    private val bkX = FloatArray(18)
    private val bkY = FloatArray(18)
    private val bkS = FloatArray(18)
    private val rainPts = FloatArray(800 * 4)
    private val snowA = FloatArray(800 * 2)
    private val snowB = FloatArray(800 * 2)
    private val bursts = ArrayList<Burst>()
    private val hsv = FloatArray(3)

    // movimento
    private var lastT = 0f
    private var scroll = 0f
    private var speedCur = 0f
    private var windPos = 0f

    // stato del frame corrente
    private var W = 1f
    private var H = 1f
    private var dens = 1f
    private var roadY = 0f      // bordo alto della barriera
    private var barH = 0f
    private var asphY = 0f
    private var rh = 0f         // altezza asfalto
    private var edgeY = 0f
    private var deckBot = 0f
    private var baseY = 0f
    private var night = 0f
    private var tw1 = 0f
    private var tw2 = 0f
    private var light = 0f
    private var cover = 0f
    private var lightsOn = 0f
    private var lampOn = 0f
    private var q = 1f
    private var mood = 0
    private var top = 0
    private var bot = 0
    private var wx = 0
    private var wi = 0f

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
        if (bursts.size > 8) bursts.removeAt(0)
    }

    private fun resolve(cfg: Config): Rs {
        if (cfg.live) {
            val d = WeatherRepo.data
            if (d != null) {
                val nowMs = System.currentTimeMillis() + d.utcOffsetSec * 1000L
                val hr = (nowMs % 86400000L) / 3600000f
                return Rs(WeatherRepo.solarHour(hr, d.sunrise, d.sunset), d.weather, d.intensity, d.thunder)
            }
            val cal = java.util.Calendar.getInstance()
            val hr = cal.get(java.util.Calendar.HOUR_OF_DAY) + cal.get(java.util.Calendar.MINUTE) / 60f
            return Rs(hr, cfg.weather, cfg.intensity, false)
        }
        return Rs(cfg.hour, cfg.weather, cfg.intensity, false)
    }

    fun draw(cv: Canvas, w: Int, h: Int, t: Float, cfg: Config) {
        val dt = (t - lastT).coerceIn(0f, 0.1f)
        lastT = t
        W = w.toFloat(); H = h.toFloat(); dens = W / 1080f
        p.reset()
        p.isAntiAlias = true
        val r = resolve(cfg)
        wx = r.weather; wi = r.intensity
        mood = cfg.mood.coerceIn(0, 3)
        q = when (cfg.quality) { 0 -> 1f; 1 -> 0.7f; else -> 0.4f }

        // la velocità dell'auto comanda tutto lo sfondo
        val spdMul = when (cfg.driving) { 1 -> 0.55f; 2 -> 2.0f; else -> 1f }
        val target = W * 0.30f * spdMul
        speedCur += (target - speedCur) * min(1f, dt * 3f)
        scroll += speedCur * dt
        windPos += speedCur * 0.9f * dt

        val s = r.hour
        val e = sin((s - 6f) / 12f * PIF)
        tw1 = ((e + 0.15f) / 0.15f).coerceIn(0f, 1f)
        tw2 = (e / 0.4f).coerceIn(0f, 1f)
        night = 1f - ((e + 0.2f) / 0.4f).coerceIn(0f, 1f)
        light = ((e + 0.1f) / 0.5f).coerceIn(0f, 1f)
        cover = when (wx) {
            Weather.CLOUDY -> 0.3f + 0.4f * wi
            Weather.RAIN -> 0.45f + 0.35f * wi
            Weather.SNOW -> 0.35f + 0.3f * wi
            else -> 0f
        }
        lightsOn = max(max(night, min(1f, cover * 1.1f)), 0.12f)
        lampOn = max(night, min(1f, cover * 0.9f))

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
        drawBodies(cv, s)
        drawClouds(cv)
        drawPlane(cv)
        drawHeli(cv)
        drawLayer(cv, far, scroll * 0.03f, layerCol(0xA7A9C6, 0x24244A, 0.45f), 0, false, 0)
        drawHaze(cv)
        if (cfg.ferris) drawFerris(cv)
        drawLayer(cv, mid, scroll * 0.09f, layerCol(0x7F82A3, 0x1B1B38, 0.28f), if (cfg.quality == 0) 1 else 0, true, 100)
        drawLayer(cv, near, scroll * 0.20f, layerCol(0x585B7C, 0x14142A, 0.12f), if (cfg.quality < 2) 2 else 0, true, 200)
        drawRail(cv)
        drawTrain(cv)
        drawRoad(cv)
        drawRoadReflections(cv)
        drawLamps(cv)
        drawCar(cv, cfg)
        if (wx == Weather.RAIN) drawRain(cv)
        if (wx == Weather.SNOW) drawSnow(cv)
        if (r.thunder || (wx == Weather.RAIN && wi > 0.85f)) drawLightning(cv)
        drawBursts(cv)
    }

    /** Ruota panoramica dietro ai palazzi: chiara di giorno, al neon (ciano/viola) di notte, ruota lentamente. */
    private fun drawFerris(cv: Canvas) {
        val R = W * 0.26f
        // spessori con un minimo in pixel: nella mini anteprima (schermo piccolo) le linee sottili sparivano
        fun sw(v: Float, minPx: Float): Float = max(v * dens, minPx)
        p.shader = null
        p.xfermode = null
        val cx = fmod(W * 1.22f - scroll * 0.04f, W * 2.4f) - W * 0.6f
        if (cx < -R * 1.3f || cx > W + R * 1.3f) return
        val cy = baseY - W * 0.40f
        val ng = night.coerceIn(0f, 1f)
        val grey = cover * 0.3f
        fun mix(day: Int, neon: Int): Int {
            val c = lerpC(lerpC(day, bot, 0.18f * (1f - ng)), neon, ng)
            return lerpC(c, gray(c), grey)
        }
        val ringC = mix(0xEEF1F7, 0x59D4FF)
        val spokeC = mix(0xE2E6F0, 0xC08CFF)
        val legC = mix(0xB4BCCC, 0x3F5CB8)
        val cyan = 0x59D4FF
        val pink = 0xFF7AD0
        val rot = lastT * 0.035f
        val baseLine = baseY + H * 0.01f
        val aD = 0.78f - 0.1f * cover

        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        // bagliore morbido dietro la ruota (notte)
        if (ng > 0.05f) {
            p.style = Paint.Style.FILL
            p.xfermode = Gfx.ADD
            p.color = OPAQUE
            p.shader = RadialGradient(cx, cy, R * 1.15f, withA(cyan, 0.10f * ng), withA(cyan, 0f), Shader.TileMode.CLAMP)
            cv.drawCircle(cx, cy, R * 1.15f, p)
            p.shader = null
            p.xfermode = null
            p.style = Paint.Style.STROKE
        }
        // struttura a "A" con traversa
        p.color = withA(legC, aD)
        p.strokeWidth = sw(3.2f, 1.8f)
        cv.drawLine(cx, cy, cx - R * 0.55f, baseLine, p)
        cv.drawLine(cx, cy, cx + R * 0.55f, baseLine, p)
        p.strokeWidth = sw(1.6f, 1.1f)
        cv.drawLine(cx - R * 0.37f, cy + (baseLine - cy) * 0.67f, cx + R * 0.37f, cy + (baseLine - cy) * 0.67f, p)
        // razze
        val n = 32
        p.strokeWidth = sw(1.1f, 0.9f)
        p.color = withA(spokeC, (0.50f + 0.25f * ng) * aD / 0.78f)
        for (i in 0 until n) {
            val a = rot + i * 2f * PIF / n
            cv.drawLine(cx, cy, cx + cos(a) * R * 0.93f, cy + sin(a) * R * 0.93f, p)
        }
        // reticolo a spirale (si vede di notte)
        if (ng > 0.15f) {
            p.strokeWidth = sw(0.9f, 0.8f)
            p.color = withA(spokeC, 0.45f * ng)
            for (i in 0 until n) {
                val a = rot + i * 2f * PIF / n
                val b = a + 0.42f
                cv.drawLine(cx + cos(a) * R * 0.45f, cy + sin(a) * R * 0.45f, cx + cos(b) * R * 0.93f, cy + sin(b) * R * 0.93f, p)
            }
        }
        // cerchio esterno ed interno
        p.color = withA(ringC, aD)
        p.strokeWidth = sw(2.4f, 1.7f)
        cv.drawCircle(cx, cy, R, p)
        p.strokeWidth = sw(1.3f, 1.1f)
        p.color = withA(ringC, aD * 0.65f)
        cv.drawCircle(cx, cy, R * 0.93f, p)
        // alone neon sul bordo
        if (ng > 0.05f) {
            p.xfermode = Gfx.ADD
            p.strokeWidth = sw(7f, 3.5f)
            p.color = withA(cyan, 0.16f * ng)
            cv.drawCircle(cx, cy, R, p)
            p.xfermode = null
        }
        // cabine (restano verticali)
        p.style = Paint.Style.FILL
        val gn = 24
        for (i in 0 until gn) {
            val a = rot + i * 2f * PIF / gn
            val gx = cx + cos(a) * R
            val gy = cy + sin(a) * R
            val neon = if (i % 2 == 0) cyan else pink
            val c = lerpC(0xF4F6FA, neon, ng)
            p.color = withA(lerpC(c, gray(c), grey), (0.9f - 0.1f * cover))
            val gw = max(R * 0.045f, 2.2f)
            rf.set(gx - gw, gy, gx + gw, gy + gw * 1.7f)
            cv.drawRoundRect(rf, gw * 0.5f, gw * 0.5f, p)
            if (ng > 0.15f) {
                p.xfermode = Gfx.ADD
                p.color = withA(neon, 0.28f * ng)
                cv.drawCircle(gx, gy + gw * 0.8f, gw * 2.2f, p)
                p.xfermode = null
            }
        }
        // mozzo
        p.color = withA(mix(0xAEB6C6, 0x59D4FF), 0.95f)
        cv.drawCircle(cx, cy, R * 0.07f, p)
        p.color = withA(lerpC(0x5A6478, 0x0B1030, ng), 0.95f)
        cv.drawCircle(cx, cy, R * 0.03f, p)
        p.style = Paint.Style.FILL
    }

    private fun layerCol(day: Int, nightC: Int, haze: Float): Int {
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
            val a = edge * (1f - cover * 0.5f)
            p.color = OPAQUE
            p.shader = RadialGradient(x, y, W * 0.16f, withA(0xBFD0FF, 0.22f * a), withA(0xBFD0FF, 0f), Shader.TileMode.CLAMP)
            cv.drawCircle(x, y, W * 0.16f, p)
            p.shader = null
            p.color = withA(0x9A9CB0, a)
            cv.drawCircle(x, y, W * 0.045f, p)
            p.color = withA(0x7C7E94, 0.35f * a)
            cv.drawCircle(x - W * 0.012f, y - W * 0.008f, W * 0.008f, p)
            cv.drawCircle(x + W * 0.01f, y + W * 0.01f, W * 0.006f, p)
        }
    }

    private fun drawClouds(cv: Canvas) {
        val nVis = (3 + cover * 5f + 0.5f).toInt().coerceAtMost(8)
        val a0 = 0.22f + 0.30f * cover
        var col = lerpC(lerpC(0x3A3C60, 0xE8E0F0, light), 0x5A6073, cover * 0.5f)
        col = lerpC(bot, col, 0.7f)
        val span = W * 1.5f
        for (i in 0 until nVis) {
            val x = fmod(cloudX[i] * span + lastT * cloudV[i] * W * 0.012f - scroll * 0.01f, span) - W * 0.25f
            val y = baseY * (0.08f + cloudY[i] * 0.40f)
            val cw = W * (0.12f + cloudS[i] * 0.14f)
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

    private fun hash(a: Int, b: Int, c: Int): Int {
        var h = a * 73856093 xor b * 19349663 xor c * 83492791
        h = h xor (h ushr 13)
        return h and 0x7fffffff
    }

    private fun drawLayer(cv: Canvas, list: ArrayList<Bld>, off: Float, col: Int, winMode: Int,
                          deco: Boolean, idBase: Int) {
        val tile = W * TILE
        val c2 = shade(col, 0.86f)
        val ch = H * (if (winMode == 2) 0.0105f else 0.0125f)
        val bottom = baseY + H * 0.02f
        val winA = (0.04f + 0.90f * night + 0.20f * cover).coerceAtMost(1f)
        // di giorno le finestre restano visibili come vetri scuri (svaniscono quando si accendono le luci)
        val dayA = (1f - night * 1.6f).coerceIn(0f, 1f) * (if (winMode == 2) 0.55f else 0.40f)
        val dayCol = shade(col, 0.60f)
        val decoA = 0.30f + 0.65f * night
        val tt = (lastT * 0.2f).toInt()
        p.style = Paint.Style.FILL
        for (i in 0 until list.size) {
            val b = list[i]
            val bw = b.w * W
            val px = fmod(b.x * W - off, tile) - W * 0.15f
            if (px > W || px + bw < 0f) continue
            val bh = b.h * H
            val y0 = baseY - bh
            if (b.tier >= 5) {
                tower(cv, px + bw * 0.5f, bw, bh, shade(col, 0.92f))
                continue
            }
            // faro di ricerca che oscilla sul tetto di alcuni palazzi (come nella reference)
            if (deco && idBase == 100 && night > 0.3f && b.tier != 3 && hash(idBase + i, 1, 1) % 7 == 0) {
                val ang = -1.10f + 0.22f * sin(lastT * 0.4f + i)
                val len = H * 0.36f
                val sx = px + bw * 0.5f
                val sy = y0 - H * 0.012f
                val ex = sx + cos(ang) * len
                val ey = sy + sin(ang) * len
                val nx = -sin(ang)
                val ny = cos(ang)
                val hw = len * 0.10f
                p.xfermode = Gfx.ADD
                p.color = OPAQUE
                p.shader = LinearGradient(sx, sy, ex, ey, withA(0xE8E0FF, 0.16f * night), withA(0xE8E0FF, 0f), Shader.TileMode.CLAMP)
                path.reset()
                path.moveTo(sx - nx * 1.5f * dens, sy - ny * 1.5f * dens)
                path.lineTo(sx + nx * 1.5f * dens, sy + ny * 1.5f * dens)
                path.lineTo(ex + nx * hw, ey + ny * hw)
                path.lineTo(ex - nx * hw, ey - ny * hw)
                path.close()
                cv.drawPath(path, p)
                p.shader = null
                p.xfermode = null
            }
            p.color = col
            val crown = b.tier == 0 && hash(idBase + i, 3, 5) % 5 == 0
            if (b.tier == 3) {
                path.reset()
                path.moveTo(px, bottom); path.lineTo(px, y0)
                path.lineTo(px + bw, y0 - H * 0.04f); path.lineTo(px + bw, bottom); path.close()
                cv.drawPath(path, p)
            } else {
                cv.drawRect(px, y0, px + bw, bottom, p)
                if (b.tier == 1) cv.drawRect(px + bw * 0.15f, y0 - H * 0.01f, px + bw * 0.85f, y0, p)
                else if (b.tier == 2) cv.drawRect(px + bw * 0.48f, y0 - H * 0.025f, px + bw * 0.52f, y0, p)
                else if (crown) {
                    // corona a gradoni con antenna
                    cv.drawRect(px + bw * 0.12f, y0 - H * 0.008f, px + bw * 0.88f, y0, p)
                    cv.drawRect(px + bw * 0.28f, y0 - H * 0.016f, px + bw * 0.72f, y0 - H * 0.008f, p)
                    cv.drawRect(px + bw * 0.49f, y0 - H * 0.040f, px + bw * 0.51f, y0 - H * 0.016f, p)
                }
            }
            p.color = c2
            cv.drawRect(px + bw * 0.74f, y0, px + bw, bottom, p)
            if (b.tier != 3) {
                // bordo alto chiaro sulla faccia illuminata
                p.color = withA(0xDCD6FF, 0.06f + 0.06f * night)
                cv.drawRect(px, y0, px + bw * 0.74f, y0 + 1.5f * dens, p)
            }
            if (crown && night > 0.2f) {
                val on = ((lastT * 1.2f).toInt() + i) % 2 == 0
                p.color = withA(0xFF3B30, if (on) night else night * 0.25f)
                cv.drawCircle(px + bw * 0.5f, y0 - H * 0.040f, 2f * dens, p)
            }
            if (deco) {
                val dd = hash(idBase + i, 7, 9) % 6
                val gl = decoA * 0.25f
                p.xfermode = Gfx.ADD
                if (dd == 0) {
                    p.color = withA(0x5CB0E0, gl)
                    cv.drawRect(px + bw * 0.12f - 3f * dens, y0, px + bw * 0.12f + 6f * dens, y0 + bh * 0.55f, p)
                    p.color = withA(0x5CB0E0, decoA)
                    cv.drawRect(px + bw * 0.12f, y0, px + bw * 0.12f + 2.5f * dens, y0 + bh * 0.55f, p)
                } else if (dd == 1) {
                    p.color = withA(0xD070B0, gl)
                    cv.drawRect(px + bw * 0.15f, y0 + bh * 0.08f - 3f * dens, px + bw * 0.70f, y0 + bh * 0.08f + 5.5f * dens, p)
                    p.color = withA(0xD070B0, decoA)
                    cv.drawRect(px + bw * 0.15f, y0 + bh * 0.08f, px + bw * 0.70f, y0 + bh * 0.08f + 2.5f * dens, p)
                } else if (dd == 2) {
                    p.color = withA(0x5CB0E0, gl)
                    cv.drawRect(px + bw * 0.55f, y0 + bh * 0.20f - 3f * dens, px + bw * 0.95f, y0 + bh * 0.20f + 5.5f * dens, p)
                    p.color = withA(0x5CB0E0, decoA)
                    cv.drawRect(px + bw * 0.55f, y0 + bh * 0.20f, px + bw * 0.95f, y0 + bh * 0.20f + 2.5f * dens, p)
                } else if (dd == 3) {
                    // doppia linea verticale ciano lungo il palazzo
                    p.color = withA(0x5CB0E0, decoA * 0.9f)
                    cv.drawRect(px + bw * 0.62f, y0 + bh * 0.05f, px + bw * 0.62f + 2f * dens, y0 + bh * 0.80f, p)
                    cv.drawRect(px + bw * 0.80f, y0 + bh * 0.05f, px + bw * 0.80f + 2f * dens, y0 + bh * 0.80f, p)
                } else if (dd == 4) {
                    // due barre rosa orizzontali
                    p.color = withA(0xE070B8, decoA)
                    cv.drawRect(px + bw * 0.10f, y0 + bh * 0.30f, px + bw * 0.55f, y0 + bh * 0.30f + 2.5f * dens, p)
                    cv.drawRect(px + bw * 0.10f, y0 + bh * 0.62f, px + bw * 0.40f, y0 + bh * 0.62f + 2.5f * dens, p)
                }
                p.xfermode = null
            }
            if (winMode > 0) {
                val cols = max(2, (bw / (W * (if (winMode == 2) 0.019f else 0.026f))).toInt())
                val rows = (bh / ch).toInt() - 1
                val cw = bw / cols
                val a = winA * (if (winMode == 2) 0.95f else 0.60f)
                for (rv in 1..rows) {
                    for (cc in 0 until cols) {
                        val hh = hash(idBase + i, rv, cc)
                        if (dayA > 0.02f && hh % 100 < 58) {
                            p.color = withA(dayCol, dayA)
                            val dx0 = px + cc * cw + cw * 0.34f
                            val dy0 = y0 + rv * ch + ch * 0.30f
                            cv.drawRect(dx0, dy0, dx0 + cw * 0.32f, dy0 + ch * 0.26f, p)
                        }
                        if (hh % 100 < 26) {
                            // qualche finestra si accende/spegne lentamente
                            if ((hh shr 12) % 13 == 0 && ((tt + (hh shr 4)) % 6) < 2) continue
                            val kc = (hh shr 8) % 6
                            val wc = when (kc) {
                                0, 1 -> COOL[mood]
                                2 -> 0xF29CC4
                                else -> WARM[mood]
                            }
                            p.color = withA(wc, a)
                            val wx0 = px + cc * cw + cw * 0.34f
                            val wy0 = y0 + rv * ch + ch * 0.30f
                            cv.drawRect(wx0, wy0, wx0 + cw * 0.32f, wy0 + ch * 0.26f, p)
                        }
                    }
                }
            }
        }
    }

    /** Grattacielo a guglia (come quello della reference): sagoma chiara, lato in ombra, finestre in colonna e faro a stella. */
    private fun tower(cv: Canvas, cx: Float, tw: Float, th: Float, col: Int) {
        val by = baseY + H * 0.02f
        p.style = Paint.Style.FILL
        p.color = lerpC(col, 0xB8B0E0, 0.16f)
        path.reset()
        path.moveTo(cx - tw * 0.5f, by)
        path.lineTo(cx - tw * 0.42f, by - th * 0.22f)
        path.lineTo(cx - tw * 0.30f, by - th * 0.22f)
        path.lineTo(cx - tw * 0.27f, by - th * 0.45f)
        path.lineTo(cx - tw * 0.17f, by - th * 0.45f)
        path.lineTo(cx - tw * 0.14f, by - th * 0.72f)
        path.lineTo(cx - tw * 0.07f, by - th * 0.72f)
        path.lineTo(cx - tw * 0.03f, by - th * 0.90f)
        path.lineTo(cx - tw * 0.008f, by - th)
        path.lineTo(cx + tw * 0.008f, by - th)
        path.lineTo(cx + tw * 0.03f, by - th * 0.90f)
        path.lineTo(cx + tw * 0.07f, by - th * 0.72f)
        path.lineTo(cx + tw * 0.14f, by - th * 0.72f)
        path.lineTo(cx + tw * 0.17f, by - th * 0.45f)
        path.lineTo(cx + tw * 0.27f, by - th * 0.45f)
        path.lineTo(cx + tw * 0.30f, by - th * 0.22f)
        path.lineTo(cx + tw * 0.42f, by - th * 0.22f)
        path.lineTo(cx + tw * 0.5f, by)
        path.close()
        cv.drawPath(path, p)
        // metà destra in ombra
        cv.save()
        cv.clipRect(cx, by - th - 10f * dens, cx + tw, by)
        p.color = withA(0x000000, 0.22f)
        cv.drawPath(path, p)
        cv.restore()
        if (night > 0.2f) {
            // finestre in colonna lungo la guglia
            for (j in 0..13) {
                val fr = 0.05f + 0.062f * j
                val yy = by - th * fr
                p.color = withA(WARM[mood], 0.65f * night)
                cv.drawRect(cx - 1f * dens, yy, cx + 1f * dens, yy + 2f * dens, p)
                if (fr < 0.45f) {
                    cv.drawRect(cx - tw * 0.10f, yy, cx - tw * 0.10f + 2f * dens, yy + 2f * dens, p)
                    cv.drawRect(cx + tw * 0.10f, yy, cx + tw * 0.10f + 2f * dens, yy + 2f * dens, p)
                }
            }
            // faro rosso lampeggiante a metà altezza
            p.color = withA(0xFF3B30, night * (0.5f + 0.5f * sin(lastT * 3f)))
            cv.drawCircle(cx, by - th * 0.72f, 2.5f * dens, p)
            // faro in cima: alone azzurro e riflesso a stella
            val pulse = 0.7f + 0.3f * sin(lastT * 2.2f)
            val bx = cx
            val bY = by - th
            p.xfermode = Gfx.ADD
            p.color = OPAQUE
            p.shader = RadialGradient(bx, bY, W * 0.035f, withA(0xCFE4FF, 0.55f * night * pulse), withA(0xCFE4FF, 0f), Shader.TileMode.CLAMP)
            cv.drawCircle(bx, bY, W * 0.035f, p)
            p.shader = null
            p.color = withA(0xFFFFFF, 0.85f * night * pulse)
            cv.drawCircle(bx, bY, 2f * dens, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1f * dens
            p.strokeCap = Paint.Cap.ROUND
            p.color = withA(0xDDEBFF, 0.45f * night * pulse)
            cv.drawLine(bx - W * 0.02f, bY, bx + W * 0.02f, bY, p)
            cv.drawLine(bx, bY - W * 0.02f, bx, bY + W * 0.02f, p)
            p.style = Paint.Style.FILL
            p.xfermode = null
        }
    }

    private fun drawHaze(cv: Canvas) {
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

    private fun drawRail(cv: Canvas) {
        val railTop = roadY - H * 0.0205f
        val beamH = H * 0.0065f
        p.style = Paint.Style.FILL
        val sp = W * 0.39f
        val x0 = fmod(-scroll * 0.35f + W * 0.2f, sp)
        p.color = op(lerpC(0x55546A, 0x1C1C2C, night))
        var k = -1
        while (k * sp + x0 < W + sp) {
            val x = x0 + k * sp
            cv.drawRect(x - W * 0.022f, railTop + beamH, x + W * 0.022f, railTop + beamH + H * 0.004f, p)
            cv.drawRect(x - W * 0.009f, railTop + beamH, x + W * 0.009f, roadY, p)
            k++
        }
        p.color = op(lerpC(0x8F8CA0, 0x3E3E52, night))
        cv.drawRect(0f, railTop, W, railTop + beamH, p)
        p.color = withA(0x000000, 0.25f)
        cv.drawRect(0f, railTop + beamH, W, railTop + beamH + H * 0.003f, p)
        p.color = withA(0x000000, 0.28f)
        val js = W * 0.09f
        var jx = fmod(-scroll * 0.35f, js)
        while (jx < W) {
            cv.drawRect(jx, railTop, jx + 1.5f * dens, railTop + beamH, p)
            jx += js
        }
    }

    private fun drawTrain(cv: Canvas) {
        val railTop = roadY - H * 0.0205f
        val cyc = 50f
        val dur = 14f
        val ph = fmod(lastT + 12f, cyc)
        if (ph >= dur) return
        val carW = W * 0.195f
        val gap = W * 0.008f
        val segs = 5
        val len = segs * carW + (segs - 1) * gap
        val x = -len + (ph / dur) * (W + len)
        val th = H * 0.0197f
        val ty = railTop - th
        for (i in 0 until segs) {
            val sx = x + i * (carW + gap)
            if (sx > W || sx + carW < 0f) continue
            p.color = 0xFF0C0C14.toInt()
            cv.drawRect(sx - gap, ty + th * 0.2f, sx + 1f, railTop, p)
            p.color = OPAQUE
            p.shader = LinearGradient(0f, ty, 0f, railTop,
                op(lerpC(0xC4CCE4, 0x8790B0, night)), op(lerpC(0x8791B2, 0x464E70, night)), Shader.TileMode.CLAMP)
            rf.set(sx, ty, sx + carW, railTop)
            cv.drawRoundRect(rf, th * 0.35f, th * 0.35f, p)
            p.shader = null
            val wwid = W * 0.028f
            val wst = W * 0.0315f
            val wx0 = sx + (carW - (5 * wst - (wst - wwid))) * 0.5f
            p.color = op(lerpC(0xF2E2BC, 0xFFE7B0, night))
            for (j in 0 until 5) {
                rf.set(wx0 + j * wst, ty + th * 0.20f, wx0 + j * wst + wwid, ty + th * 0.20f + th * 0.37f)
                cv.drawRoundRect(rf, 4f * dens, 4f * dens, p)
            }
            p.color = op(lerpC(0x9AD6F5, 0x8FD0F0, night))
            cv.drawRect(sx + carW * 0.02f, ty + th * 0.74f, sx + carW * 0.98f, ty + th * 0.80f, p)
            p.color = op(lerpC(0x5A607C, 0x2C3048, night))
            cv.drawRect(sx + carW * 0.02f, ty + th * 0.84f, sx + carW * 0.98f, railTop, p)
        }
        val fx = x + len
        val fy = ty + th * 0.72f
        p.xfermode = Gfx.ADD
        p.color = OPAQUE
        p.shader = RadialGradient(fx, fy, W * 0.05f, withA(0xFFF1C8, 0.55f * max(night, 0.3f)), withA(0xFFF1C8, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(fx, fy, W * 0.05f, p)
        p.color = OPAQUE
        p.shader = RadialGradient(x, fy, W * 0.04f, withA(0xFF3B30, 0.55f * max(night, 0.3f)), withA(0xFF3B30, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(x, fy, W * 0.04f, p)
        p.shader = null
        p.xfermode = null
        p.color = 0xFFF4F8FF.toInt()
        cv.drawCircle(fx - 2f * dens, fy, 2.5f * dens, p)
        p.color = 0xFFFF4A4A.toInt()
        cv.drawCircle(x + 2f * dens, fy, 2.5f * dens, p)
    }

    private fun drawRoad(cv: Canvas) {
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = LinearGradient(0f, deckBot, 0f, H,
            op(lerpC(0x3A3A48, 0x0E0E16, night)), op(lerpC(0x20202C, 0x07070C, night)), Shader.TileMode.CLAMP)
        cv.drawRect(0f, deckBot, W, H, p)
        p.shader = null
        // bolle di luce nel livello sotto il viadotto: disegnate PRIMA dei pilastri
        if (night > 0.3f || wx == Weather.RAIN || wx == Weather.SNOW) {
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
        p.color = op(lerpC(0x7A7585, 0x2A2A38, night))
        cv.drawRect(0f, edgeY, W, deckBot, p)
        p.color = withA(0x000000, 0.25f)
        cv.drawRect(0f, edgeY + H * 0.012f, W, deckBot, p)
        p.color = op(lerpC(0x403F4A, 0x181920, night))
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
        if (wx == Weather.RAIN) {
            p.color = withA(0xBFD0FF, 0.10f * wi)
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
        val wet = if (wx == Weather.RAIN) wi else 0f
        val sp = W * 0.53f
        val x0 = fmod(-scroll + W * 0.04f, sp)
        val arm = W * 0.054f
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
        val arm = W * 0.054f
        var k = -1
        while (k * sp + x0 < W + sp) {
            val lx = x0 + k * sp
            val hx = lx + arm
            val hy = ty + 8f * dens
            if (lampOn > 0.05f) {
                p.xfermode = Gfx.ADD
                p.style = Paint.Style.FILL
                p.color = OPAQUE
                p.shader = RadialGradient(hx, hy, W * 0.11f, withA(0xF5E6B8, 0.45f * lampOn), withA(0xF5E6B8, 0f), Shader.TileMode.CLAMP)
                cv.drawCircle(hx, hy, W * 0.11f, p)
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
            k++
        }
    }

    private val lampRelBuf = FloatArray(4)

    /** Posizione dei lampioni vicini all'auto, in unità u relative al centro dell'auto (per illuminarla quando ci passa sotto). */
    private fun nearLamps(cx: Float, u: Float): Int {
        val sp = W * 0.53f
        val x0 = fmod(-scroll + W * 0.04f, sp)
        val arm = W * 0.054f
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
        val colorRgb = Cars.COLORS[cfg.carColor.coerceIn(0, Cars.COLORS.size - 1)]
        val nl = if (lampOn > 0.05f) nearLamps(cx, u) else 0
        cv.save()
        cv.translate(cx, gy + bob)
        Cars.draw(cv, p, path, cfg.car, u, op(colorRgb), night, lightsOn, lastT, scroll, lampRelBuf, nl, lampOn, cfg.headlight / 100f, if (wx == Weather.RAIN) wi else 0f)
        cv.restore()
        p.style = Paint.Style.FILL
        p.shader = null
        p.xfermode = null
    }

    private fun drawBokeh(cv: Canvas) {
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

    private fun drawRain(cv: Canvas) {
        val n = ((80 + 520 * wi) * q).toInt().coerceAtMost(800)
        val len0 = H * 0.028f
        val windV = speedCur * 0.9f
        var k = 0
        for (i in 0 until n) {
            val fall = H * (0.9f + 0.7f * prs[i])
            val y = fmod(pys[i] * H + lastT * fall, H + len0) - len0
            val x = fmod(pxs[i] * W * 1.5f - windPos * (0.7f + 0.5f * prs[i]), W * 1.5f) - W * 0.25f
            val len = len0 * (0.6f + prs[i] * 0.8f)
            val slope = windV * (0.7f + 0.5f * prs[i]) / fall
            rainPts[k++] = x
            rainPts[k++] = y
            rainPts[k++] = x + len * slope
            rainPts[k++] = y - len
        }
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = max(1.5f, 2.2f * dens)
        p.color = withA(lerpC(0xBFD0F0, 0x8090B0, night * 0.5f), 0.55f)
        cv.drawLines(rainPts, 0, k, p)
        p.style = Paint.Style.FILL
    }

    private fun drawSnow(cv: Canvas) {
        val n = ((60 + 360 * wi) * q).toInt().coerceAtMost(800)
        var ka = 0
        var kb = 0
        for (i in 0 until n) {
            val fall = H * (0.05f + 0.06f * prs[i])
            val y = fmod(pys[i] * H + lastT * fall, H)
            val sway = sin(lastT * 0.7f + pys[i] * 30f) * W * 0.02f
            val x = fmod(pxs[i] * W * 1.5f - windPos * (0.5f + 0.5f * prs[i]) + sway, W * 1.5f) - W * 0.25f
            if (prs[i] < 0.55f) {
                snowA[ka++] = x; snowA[ka++] = y
            } else {
                snowB[kb++] = x; snowB[kb++] = y
            }
        }
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.color = withA(0xFFFFFF, 0.9f)
        p.strokeWidth = 3.5f * dens
        cv.drawPoints(snowA, 0, ka, p)
        p.strokeWidth = 6.5f * dens
        cv.drawPoints(snowB, 0, kb, p)
        p.style = Paint.Style.FILL
    }

    private fun drawLightning(cv: Canvas) {
        val ph = fmod(lastT, 7.3f)
        if (ph < 0.18f) {
            var a = (0.18f - ph) / 0.18f * 0.55f
            if (ph > 0.08f && ph < 0.11f) a *= 0.3f
            p.style = Paint.Style.FILL
            p.color = withA(0xDDE6FF, a)
            cv.drawRect(0f, 0f, W, H, p)
        }
    }

    private fun drawBursts(cv: Canvas) {
        if (bursts.isEmpty()) return
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = 5f * dens
        var i = bursts.size - 1
        while (i >= 0) {
            val b = bursts[i]
            val age = lastT - b.t0
            if (age > 1.8f || age < 0f) {
                bursts.removeAt(i)
                i--
                continue
            }
            val a = 1f - age / 1.8f
            val ease = age * (1f - 0.35f * age)
            for (ring in 0 until 2) {
                hsv[0] = (b.hue + ring * 60f) % 360f
                hsv[1] = 0.7f
                hsv[2] = 1f
                p.color = withA(Color.HSVToColor(hsv), a)
                val rs = if (ring == 0) 1f else 0.6f
                for (j in 0 until 32) {
                    val ang = j * (2f * PIF / 32f) + (j % 3) * 0.05f
                    val sp = W * 0.28f * rs * (0.75f + (j % 4) * 0.08f)
                    val px = b.x + cos(ang) * sp * ease
                    val py = b.y + sin(ang) * sp * ease + W * 0.10f * age * age
                    cv.drawPoint(px, py, p)
                }
            }
            i--
        }
        p.style = Paint.Style.FILL
    }
}