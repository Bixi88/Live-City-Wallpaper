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
    private var sal = false   // città Salerno (lungomare) invece di Dubai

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
        sal = cfg.city == 1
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
        if (sal) {
            drawSalerno(cv, cfg)
        } else {
            drawLayer(cv, far, scroll * 0.03f, layerCol(0xA7A9C6, 0x24244A, 0.45f), 0, false, 0)
            drawHaze(cv)
            if (cfg.ferris) drawFerris(cv)
            drawLayer(cv, mid, scroll * 0.09f, layerCol(0x7F82A3, 0x1B1B38, 0.28f), if (cfg.quality == 0) 1 else 0, true, 100)
            drawLayer(cv, near, scroll * 0.20f, layerCol(0x585B7C, 0x14142A, 0.12f), if (cfg.quality < 2) 2 else 0, true, 200)
            drawRail(cv)
            drawTrain(cv)
        }
        drawRoad(cv)
        if (sal) drawSeawall(cv)
        drawRoadReflections(cv)
        drawLamps(cv)
        drawCar(cv, cfg)
        if (wx == Weather.RAIN) drawRain(cv)
        if (wx == Weather.SNOW) drawSnow(cv)
        if (r.thunder || (wx == Weather.RAIN && wi > 0.85f)) drawLightning(cv)
        drawBursts(cv)
    }

    /** Ruota panoramica dietro ai palazzi: chiara di giorno, al neon (ciano/viola) di notte, ruota lentamente. */
    private fun drawFerris(cv: Canvas, cxIn: Float = Float.NaN, rIn: Float = -1f) {
        val R = if (rIn > 0f) rIn else W * 0.26f
        // spessori con un minimo in pixel: nella mini anteprima (schermo piccolo) le linee sottili sparivano
        fun sw(v: Float, minPx: Float): Float = max(v * dens, minPx)
        p.shader = null
        p.xfermode = null
        val cx = if (cxIn.isNaN()) fmod(W * 1.22f - scroll * 0.04f, W * 2.4f) - W * 0.6f else cxIn
        if (cx < -R * 1.3f || cx > W + R * 1.3f) return
        val cy = baseY - R * 1.54f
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
                        if (dayA > 0.02f && hh % 100 < 26) {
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
        if (sal) {
            drawPaving(cv)
        } else {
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
        val arm = if (sal) 0f else W * 0.054f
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
        val arm = if (sal) 0f else W * 0.054f
        var k = -1
        while (k * sp + x0 < W + sp) {
            val lx = x0 + k * sp
            val hx = lx + arm
            val hy = ty + 8f * dens
            if (sal && lampOn > 0.05f && salInCity(lx + scroll) && salInCity(lx + sp + scroll)) luceGarland(cv, hx, hy, sp, k, salInLuci(lx + scroll))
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
            if (sal) {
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

    private val lampRelBuf = FloatArray(4)

    /** Posizione dei lampioni vicini all'auto, in unità u relative al centro dell'auto (per illuminarla quando ci passa sotto). */
    private fun nearLamps(cx: Float, u: Float): Int {
        val sp = W * 0.53f
        val x0 = fmod(-scroll + W * 0.04f, sp)
        val arm = if (sal) 0f else W * 0.054f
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

    // =====================================================================
    //  SALERNO: lungomare, mare, molo, luoghi e monumenti, Luci d'Artista
    //  Tutto è sincronizzato su un "giro" lungo SAL_L larghezze di schermo (alla velocità della strada).
    //  Fasi del giro: mare e molo -> marina -> Piazza della Libertà (Crescent + ruota) -> centro con le Luci d'Artista
    //  -> Duomo, Teatro Verdi e Castello di Arechi -> Costiera (scogliera, case e viadotto) -> mare.
    // =====================================================================
    private class SB(val x: Float, val w: Float, val h: Float, val kind: Int, val c: Int)
    private class LM(val frac: Float, val kind: Int, val w: Float, val h: Float)

    private val SAL_L = 36f
    private val S1B = 0.16f                  // fine del primo tratto di mare
    private val MARA = 0.16f                 // marina
    private val MARB = 0.23f
    private val P1A = 0.23f                  // Piazza della Libertà
    private val P1B = 0.36f
    private val P2A = 0.38f                  // centro con le Luci d'Artista
    private val P2B = 0.55f
    private val P3A = 0.57f                  // Duomo, Teatro, Castello
    private val P3B = 0.75f
    private val P4A = 0.77f                  // Costiera
    private val P4B = 0.93f
    private val S3A = 0.94f                  // secondo tratto di mare
    private val SB_COLS = intArrayOf(0xE0B878, 0xD9A08C, 0xEBD9B0, 0xC9795A, 0xE8CF7A, 0xB5C8D4, 0xEDE6DA, 0xD6B4A0)
    private val BOAT_COLS = intArrayOf(0xF2F2EE, 0xC8402E, 0x2B4C9E, 0xEFEFE6, 0xD8B040)

    private fun powf(a: Float, b: Float): Float = Math.pow(a.toDouble(), b.toDouble()).toFloat()
    private fun expf(a: Float): Float = Math.exp(a.toDouble()).toFloat()
    private fun ffloor(v: Float): Int = Math.floor(v.toDouble()).toInt()
    private fun sstep(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun genWin(out: ArrayList<SB>, rnd: java.util.Random, f: Float, pa: Float, pb: Float,
                       wMin: Float, wMax: Float, hMin: Float, hMax: Float, cols: IntArray, lms: Array<LM>) {
        val a = pa * SAL_L * f
        val b = pb * SAL_L * f
        var li = 0
        var x = a
        while (x < b) {
            if (li < lms.size && x >= a + lms[li].frac * (b - a)) {
                out.add(SB(x, lms[li].w, lms[li].h, lms[li].kind, 2))
                x += lms[li].w + 0.004f
                li++
                continue
            }
            val w = wMin + rnd.nextFloat() * (wMax - wMin)
            if (x + w > b) break
            out.add(SB(x, w, hMin + rnd.nextFloat() * (hMax - hMin), rnd.nextInt(3), cols[rnd.nextInt(cols.size)]))
            x += w * (0.98f + 0.04f * rnd.nextFloat())
        }
    }

    private val salNear: ArrayList<SB> by lazy {
        val out = ArrayList<SB>()
        val rnd = java.util.Random(5)
        val any = intArrayOf(0, 1, 2, 3, 4, 5, 6, 7)
        genWin(out, rnd, 0.20f, P1A, P1B, 0.06f, 0.09f, 0.05f, 0.10f, intArrayOf(2, 6, 0, 7),
            arrayOf(LM(0.0f, 12, 0.62f, 0.17f), LM(0.80f, 14, 0.07f, 0.24f)))
        genWin(out, rnd, 0.20f, P2A, P2B, 0.09f, 0.13f, 0.18f, 0.28f, intArrayOf(4, 2, 0, 7, 4), emptyArray<LM>())
        genWin(out, rnd, 0.20f, P3A, P3B, 0.07f, 0.11f, 0.10f, 0.19f, any,
            arrayOf(LM(0.04f, 10, 0.16f, 0.12f), LM(0.36f, 11, 0.07f, 0.30f), LM(0.70f, 13, 0.12f, 0.21f)))
        out
    }
    private val salMid: ArrayList<SB> by lazy {
        val out = ArrayList<SB>()
        val rnd = java.util.Random(9)
        val any = intArrayOf(0, 1, 2, 3, 4, 5, 6, 7)
        genWin(out, rnd, 0.14f, P1A, P1B, 0.035f, 0.07f, 0.05f, 0.11f, any, emptyArray<LM>())
        genWin(out, rnd, 0.14f, P2A, P2B, 0.035f, 0.07f, 0.06f, 0.13f, any, emptyArray<LM>())
        genWin(out, rnd, 0.14f, P3A, P3B, 0.035f, 0.07f, 0.05f, 0.11f, any, emptyArray<LM>())
        out
    }

    private fun salPh(worldX: Float): Float = fmod(worldX, SAL_L * W) / (SAL_L * W)

    /** true se la coordinata di mondo cade nei tratti con la città (piazza, centro, Duomo). */
    private fun salInCity(worldX: Float): Boolean {
        val ph = salPh(worldX)
        return ph >= P1A && ph <= P3B
    }

    /** true nel centro dove le Luci d'Artista sono più ricche (tende luminose, globi, dischi). */
    private fun salInLuci(worldX: Float): Boolean {
        val ph = salPh(worldX)
        return ph >= P2A - 0.02f && ph <= P2B + 0.02f
    }

    private fun drawSalerno(cv: Canvas, cfg: Config) {
        val yHor = baseY - H * 0.10f
        drawMountains(cv, yHor)
        drawHaze(cv)
        drawSea(cv, yHor)
        drawCruise(cv, yHor)
        drawJetty(cv, yHor)
        drawBoats(cv, yHor)
        drawHill(cv, yHor)
        if (cfg.ferris) drawSalFerris(cv)
        drawCoast(cv)
        drawSalLayer(cv, salMid, 0.14f, true)
        drawSalLayer(cv, salNear, 0.20f, false)
        drawPalms(cv)
    }

    private fun drawMountains(cv: Canvas, yHor: Float) {
        val lm = W * 6f
        val tw = 2f * PIF
        for (layer in 0..1) {
            val f = if (layer == 0) 0.02f else 0.04f
            val amp = H * (if (layer == 0) 0.13f else 0.10f)
            val bs = H * (if (layer == 0) 0.045f else 0.02f)
            val col = if (layer == 0) layerCol(0xA9BBCB, 0x1B2745, 0.55f) else layerCol(0x7C9A86, 0x14203A, 0.38f)
            val ph = if (layer == 0) 0.7f else 2.4f
            val peakX = if (layer == 0) lm * 0.30f else lm * 0.62f
            p.style = Paint.Style.FILL
            p.shader = null
            p.color = op(col)
            path.reset()
            path.moveTo(0f, yHor + 2f)
            val step = W / 40f
            var sx = 0f
            while (sx <= W + step) {
                val x = sx + scroll * f
                val a = tw * x / lm
                var v = 0.55f + 0.25f * sin(a + ph) + 0.14f * sin(3f * a + ph * 2.1f) + 0.07f * sin(7f * a + ph * 3.3f)
                var dx = fmod(x - peakX + lm * 0.5f, lm) - lm * 0.5f
                if (dx < 0f) dx = -dx
                val pk = (1f - dx / (W * 0.20f)).coerceAtLeast(0f)
                v = v * 0.75f + 0.55f * pk * pk
                path.lineTo(sx, yHor - bs - amp * v)
                sx += step
            }
            path.lineTo(W + step, yHor + 2f)
            path.close()
            cv.drawPath(path, p)
        }
    }

    private fun drawSea(cv: Canvas, yHor: Float) {
        val yb = baseY + H * 0.03f
        val c1 = lerpC(lerpC(0x57B0C4, 0x0E1D36, night), bot, 0.22f)
        val c2 = lerpC(lerpC(0x1E6C8E, 0x070F20, night), TINT[mood], 0.06f)
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = LinearGradient(0f, yHor, 0f, yb, lerpC(c1, gray(c1), cover * 0.4f), lerpC(c2, gray(c2), cover * 0.4f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, yHor, W, yb, p)
        p.shader = null
        p.color = withA(0xFFFFFF, 0.25f * (1f - night))
        cv.drawRect(0f, yHor, W, yHor + 1.5f * dens, p)
        // luccichii sul mare di giorno
        val spk = (1f - night) * (1f - cover)
        if (spk > 0.05f) {
            for (i in 0 until 46) {
                val hx = hash(i, 17, 3)
                val fxr = (hx % 1000) / 1000f
                val fyr = ((hx shr 10) % 1000) / 1000f
                val twk = 0.5f + 0.5f * sin(lastT * (1.2f + (hx % 7) * 0.2f) + i)
                val y = yHor + (yb - yHor) * (0.05f + 0.9f * fyr)
                val ln = W * (0.012f + 0.03f * fyr)
                val x = fmod(fxr * W * 1.4f - scroll * 0.03f * (0.3f + fyr), W * 1.4f) - W * 0.2f
                p.color = withA(0xFFFFFF, 0.55f * spk * twk * (0.3f + fyr))
                cv.drawRect(x, y, x + ln, y + 1.6f * dens, p)
            }
        }
        // di notte: luci della costa lontana con il loro riflesso
        if (night > 0.3f) {
            p.xfermode = Gfx.ADD
            for (i in 0 until 16) {
                val hx = hash(i, 5, 11)
                val x = fmod((hx % 1000) / 1000f * W * 1.6f - scroll * 0.04f, W * 1.6f) - W * 0.3f
                val a = night * (1f - cover * 0.5f) * (0.5f + 0.5f * sin(lastT * 1.1f + i))
                p.shader = null
                p.color = withA(0xFFD890, 0.8f * a)
                cv.drawCircle(x, yHor - 1.5f * dens, 2.2f * dens, p)
                p.color = OPAQUE
                p.shader = LinearGradient(0f, yHor, 0f, yHor + H * (0.03f + 0.04f * ((hx shr 12) % 10) / 10f), withA(0xFFD890, 0.35f * a), withA(0xFFD890, 0f), Shader.TileMode.CLAMP)
                cv.drawRect(x - 1.5f * dens, yHor, x + 1.5f * dens, yHor + H * 0.07f, p)
            }
            p.shader = null
            p.xfermode = null
        }
    }

    /** Nave da crociera che attraversa l'orizzonte: scafo scuro, ponti bianchi con file di finestre, fumaiolo. */
    private fun drawCruise(cv: Canvas, yHor: Float) {
        val len = W * 0.34f
        val x = fmod(lastT * W * 0.010f, W * 2.4f) - W * 0.7f
        if (x > W || x + len < 0f) return
        val wl = yHor + H * 0.013f
        val hull = op(layerCol(0x1F2D4A, 0x0A1020, 0.25f))
        val white = op(layerCol(0xF2F4F8, 0x2C3556, 0.25f))
        val glass = op(layerCol(0x33476A, 0x1A2238, 0.25f))
        p.style = Paint.Style.FILL
        p.shader = null
        p.xfermode = null
        // scafo
        path.reset()
        path.moveTo(x, wl - H * 0.013f)
        path.lineTo(x + len * 0.99f, wl - H * 0.017f)
        path.lineTo(x + len * 0.93f, wl)
        path.lineTo(x + len * 0.03f, wl)
        path.close()
        p.color = white
        cv.drawPath(path, p)
        p.color = hull
        cv.drawRect(x + len * 0.03f, wl - H * 0.005f, x + len * 0.94f, wl, p)
        // ponti
        for (i in 0 until 5) {
            val y1 = wl - H * 0.013f - i * H * 0.0062f
            val y0 = y1 - H * 0.0062f
            val l = x + len * (0.07f + 0.018f * i)
            val r = x + len * (0.88f - 0.035f * i)
            p.color = white
            cv.drawRect(l, y0, r, y1, p)
            p.color = glass
            cv.drawRect(l + len * 0.01f, y0 + H * 0.0021f, r - len * 0.01f, y0 + H * 0.0036f, p)
            if (night > 0.3f) {
                p.color = withA(WARM[mood], 0.75f * night)
                cv.drawRect(l + len * 0.01f, y0 + H * 0.0021f, r - len * 0.01f, y0 + H * 0.0036f, p)
            }
        }
        // plancia a prua e fumaiolo
        val topY = wl - H * 0.013f - 5 * H * 0.0062f
        p.color = white
        cv.drawRect(x + len * 0.70f, topY - H * 0.006f, x + len * 0.78f, topY, p)
        p.color = glass
        cv.drawRect(x + len * 0.71f, topY - H * 0.004f, x + len * 0.77f, topY - H * 0.0025f, p)
        p.color = op(layerCol(0xE8B030, 0x5A4A20, 0.25f))
        cv.drawRect(x + len * 0.42f, topY - H * 0.010f, x + len * 0.47f, topY, p)
        p.color = hull
        cv.drawRect(x + len * 0.42f, topY - H * 0.010f, x + len * 0.47f, topY - H * 0.007f, p)
    }

    /** Frangiflutti di massi: solo nei tratti di mare. */
    private fun jetSeg(cv: Canvas, y0: Float, f: Float, loop: Float, pa: Float, pb: Float, seed: Int) {
        val cd = layerCol(0xA6A39C, 0x20243A, 0.2f)
        val end = pb * loop
        var x = pa * loop
        var i = 0
        p.style = Paint.Style.FILL
        while (x < end) {
            val h = hash(i, 23, seed + 1)
            val bw = W * (0.020f + 0.016f * ((h % 100) / 100f))
            val bh = H * (0.010f + 0.011f * (((h shr 8) % 100) / 100f))
            val sx = fmod(x - scroll * f + W * 1.3f, loop) - W * 1.3f
            if (sx < W && sx + bw > 0f) {
                val r2 = ((h shr 4) % 10) / 10f
                path.reset()
                path.moveTo(sx, y0 + H * 0.004f)
                path.lineTo(sx + bw * 0.12f, y0 - bh)
                path.lineTo(sx + bw * 0.88f, y0 - bh * (0.7f + 0.3f * r2))
                path.lineTo(sx + bw, y0 + H * 0.004f)
                path.close()
                p.color = op(shade(cd, 0.84f + 0.04f * (h % 5)))
                cv.drawPath(path, p)
                p.color = op(shade(cd, 1.14f))
                cv.drawRect(sx + bw * 0.15f, y0 - bh, sx + bw * 0.85f, y0 - bh + H * 0.0022f, p)
            }
            x += bw * 0.93f
            i++
        }
    }

    private fun drawJetty(cv: Canvas, yHor: Float) {
        val f = 0.16f
        val loop = SAL_L * f * W
        val y0 = yHor + H * 0.040f
        jetSeg(cv, y0, f, loop, 0.012f, S1B - 0.012f, 0)
        jetSeg(cv, y0, f, loop, S3A + 0.01f, 0.995f, 50)
        // faro in fondo al primo molo
        val lx = fmod((S1B - 0.008f) * loop - scroll * f + W * 1.3f, loop) - W * 1.3f
        if (lx > -W * 0.1f && lx < W) {
            val lw = W * 0.014f
            val lh = H * 0.05f
            p.style = Paint.Style.FILL
            p.shader = null
            p.color = op(layerCol(0xF0EEE8, 0x2A3050, 0.2f))
            cv.drawRect(lx, y0 - lh, lx + lw, y0, p)
            p.color = op(layerCol(0xC8402E, 0x3A1E2A, 0.2f))
            cv.drawRect(lx, y0 - lh * 0.62f, lx + lw, y0 - lh * 0.40f, p)
            p.color = op(layerCol(0xE8D890, 0x6A6040, 0.1f))
            cv.drawRect(lx - lw * 0.1f, y0 - lh - H * 0.006f, lx + lw * 1.1f, y0 - lh, p)
            if (night > 0.2f) {
                val bl = if ((lastT % 4f) < 0.5f) 1f else 0.15f
                p.xfermode = Gfx.ADD
                p.color = OPAQUE
                val cx = lx + lw * 0.5f
                val cy = y0 - lh - H * 0.003f
                p.shader = RadialGradient(cx, cy, W * 0.10f, withA(0xFFE8A0, 0.55f * night * bl), withA(0xFFE8A0, 0f), Shader.TileMode.CLAMP)
                cv.drawCircle(cx, cy, W * 0.10f, p)
                p.shader = null
                p.xfermode = null
            }
        }
    }

    /** Barche nel mare aperto e yacht con alberi e vele nella marina. */
    private fun drawBoats(cv: Canvas, yHor: Float) {
        val f = 0.22f
        val loop = SAL_L * f * W
        p.style = Paint.Style.FILL
        p.shader = null
        for (i in 0 until 19) {
            val h = hash(i, 31, 2)
            val marina = i >= 11
            val a: Float
            val b: Float
            val n: Int
            val j: Int
            if (i < 6) { a = 0.01f; b = S1B - 0.01f; n = 6; j = i }
            else if (i < 11) { a = S3A + 0.005f; b = 0.995f; n = 5; j = i - 6 }
            else { a = MARA + 0.005f; b = MARB - 0.005f; n = 8; j = i - 11 }
            val u = (j + 0.2f + 0.6f * ((h % 100) / 100f)) / n
            val xl = loop * (a + (b - a) * u)
            val yf = 0.45f + 0.5f * (((h shr 7) % 100) / 100f)
            val sx = fmod(xl - scroll * f + W * 1.3f, loop) - W * 1.3f
            val bl = if (marina) W * (0.040f + 0.020f * yf) else W * (0.05f + 0.045f * yf)
            if (sx > W || sx + bl < 0f) continue
            val y = yHor + (baseY - yHor) * (0.25f + 0.55f * yf) + sin(lastT * 1.3f + i * 2f) * H * 0.0015f
            val hc = lerpC(if (marina) 0xF4F4F0 else BOAT_COLS[h % BOAT_COLS.size], 0x0E1428, night * 0.8f)
            val st = lerpC(BOAT_COLS[(h shr 3) % BOAT_COLS.size], 0x0E1428, night * 0.8f)
            p.color = withA(0x000000, 0.16f)
            cv.drawRect(sx + bl * 0.10f, y, sx + bl * 0.90f, y + bl * 0.07f, p)
            if (marina || h % 3 == 0) {
                // albero e vela
                p.color = op(lerpC(0xDDDDE0, 0x2A3048, night * 0.8f))
                cv.drawRect(sx + bl * 0.45f, y - bl * 0.95f, sx + bl * 0.45f + 1.4f * dens, y - bl * 0.18f, p)
                if (!marina || h % 2 == 0) {
                    path.reset()
                    path.moveTo(sx + bl * 0.48f, y - bl * 0.92f)
                    path.lineTo(sx + bl * 0.48f, y - bl * 0.26f)
                    path.lineTo(sx + bl * 0.86f, y - bl * 0.26f)
                    path.close()
                    p.color = op(lerpC(0xF8F8F4, 0x3A4060, night * 0.8f))
                    cv.drawPath(path, p)
                }
            }
            path.reset()
            path.moveTo(sx, y - bl * 0.16f)
            path.lineTo(sx + bl, y - bl * 0.22f)
            path.lineTo(sx + bl * 0.88f, y)
            path.lineTo(sx + bl * 0.10f, y)
            path.close()
            p.color = op(hc)
            cv.drawPath(path, p)
            p.color = op(st)
            cv.drawRect(sx + bl * 0.02f, y - bl * 0.12f, sx + bl * 0.97f, y - bl * 0.08f, p)
            if (!marina) {
                p.color = op(shade(hc, 0.85f))
                cv.drawRect(sx + bl * 0.55f, y - bl * 0.34f, sx + bl * 0.80f, y - bl * 0.20f, p)
            }
            if (night > 0.3f) {
                p.xfermode = Gfx.ADD
                p.color = withA(0xFFD890, 0.7f * night)
                cv.drawCircle(sx + bl * 0.50f, y - bl * (if (marina) 1.0f else 0.36f), 2.2f * dens, p)
                p.xfermode = null
            }
        }
    }

    /** Profilo della montagna del Castello (0 = livello dell'orizzonte): cima piatta dove sta il castello, al centro. */
    private fun hillY(yHor: Float, t: Float): Float {
        val s = sin(t * PIF).coerceAtLeast(0f)
        val v = min(powf(s, 0.85f), 0.90f)
        return yHor - H * 0.26f * v
    }

    /** Montagna di Salerno con il Castello di Arechi in cima (illuminato di notte), boschi e case sui pendii. */
    private fun drawHill(cv: Canvas, yHor: Float) {
        val f = 0.10f
        val loop = SAL_L * f * W
        val a = P3A * loop
        val wd = (P3B - P3A) * loop
        val sa = fmod(a - scroll * f + W * 1.3f, loop) - W * 1.3f
        if (sa > W || sa + wd < 0f) return
        val col = layerCol(0x6E8F5A, 0x14223A, 0.22f)
        p.style = Paint.Style.FILL
        p.xfermode = null
        p.color = OPAQUE
        p.shader = LinearGradient(0f, yHor - H * 0.30f, 0f, baseY, lerpC(col, 0xFFFFFF, 0.10f), shade(col, 0.80f), Shader.TileMode.CLAMP)
        path.reset()
        path.moveTo(sa, baseY)
        val n = 40
        for (i in 0..n) {
            val t = i / n.toFloat()
            path.lineTo(sa + wd * t, hillY(yHor, t))
        }
        path.lineTo(sa + wd, baseY)
        path.close()
        cv.drawPath(path, p)
        p.shader = null
        // boschi
        p.color = op(layerCol(0x426E3C, 0x0E1A26, 0.22f))
        for (j in 0 until 44) {
            val h = hash(j, 43, 6)
            val t = 0.04f + 0.92f * ((h % 1000) / 1000f)
            val x = sa + wd * t
            if (x < -W * 0.05f || x > W + W * 0.05f) continue
            if (t > 0.38f && t < 0.62f && (h shr 10) % 100 < 70) continue   // lascia libera la cima del castello
            val yt = hillY(yHor, t)
            val y = yt + (baseY - yt) * (0.05f + 0.55f * (((h shr 10) % 100) / 100f))
            cv.drawCircle(x, y, W * (0.008f + 0.007f * (((h shr 17) % 100) / 100f)), p)
        }
        // case sparse sui pendii (di notte con le finestre accese)
        for (j in 0 until 22) {
            val h = hash(j, 41, 6)
            val t = 0.06f + 0.88f * ((j + 0.5f) / 22f) + ((h % 100) / 100f - 0.5f) * 0.02f
            val x = sa + wd * t
            if (x < -W * 0.05f || x > W) continue
            val yt = hillY(yHor, t)
            val y = yt + (baseY - yt) * (0.25f + 0.45f * (((h shr 7) % 100) / 100f))
            val hw = W * (0.012f + 0.007f * (((h shr 14) % 100) / 100f))
            p.color = op(lerpC(layerCol(SB_COLS[h % SB_COLS.size], 0x1A1E34, 0.30f), 0xFFD27A, night * 0.85f))
            cv.drawRect(x, y - hw * 0.7f, x + hw, y, p)
        }
        // Castello di Arechi, al centro della cima
        val cx = sa + wd * 0.5f
        if (cx < -W * 0.3f || cx > W * 1.3f) return
        val yb = hillY(yHor, 0.5f) + H * 0.003f
        val stone = lerpC(layerCol(0xCDBB9C, 0x2A2E48, 0.18f), 0xF0CE78, night * 0.85f)
        val stone2 = shade(stone, 0.84f)
        val cw = W * 0.13f
        // base di roccia
        p.color = op(shade(stone, 0.72f))
        cv.drawRect(cx - cw * 0.55f, yb, cx + cw * 0.55f, yb + H * 0.014f, p)
        // mura con i merli
        p.color = op(stone)
        cv.drawRect(cx - cw * 0.5f, yb - H * 0.018f, cx + cw * 0.5f, yb + H * 0.004f, p)
        var mx = cx - cw * 0.5f
        while (mx < cx + cw * 0.5f - 3f * dens) {
            cv.drawRect(mx, yb - H * 0.022f, mx + 3f * dens, yb - H * 0.018f, p)
            mx += 6f * dens
        }
        // torre tonda a sinistra e torre d'angolo a destra
        val tws = W * 0.022f
        val rtx = cx - cw * 0.5f - tws * 0.9f
        cv.drawRect(rtx, yb - H * 0.040f, rtx + tws, yb + H * 0.004f, p)
        rf.set(rtx, yb - H * 0.046f, rtx + tws, yb - H * 0.034f)
        p.color = op(shade(stone, 0.78f))
        cv.drawOval(rf, p)
        p.color = op(stone)
        cv.drawRect(cx + cw * 0.5f - tws * 0.7f, yb - H * 0.034f, cx + cw * 0.5f + tws * 0.3f, yb + H * 0.004f, p)
        // mastio quadrato
        p.color = op(stone2)
        cv.drawRect(cx - W * 0.030f, yb - H * 0.050f, cx + W * 0.008f, yb - H * 0.018f, p)
        p.color = op(stone)
        cv.drawRect(cx - W * 0.030f, yb - H * 0.050f, cx - W * 0.004f, yb - H * 0.018f, p)
        var kx = cx - W * 0.030f
        while (kx < cx + W * 0.006f) {
            cv.drawRect(kx, yb - H * 0.054f, kx + 3f * dens, yb - H * 0.050f, p)
            kx += 6f * dens
        }
        // feritoie (di notte illuminate)
        p.color = if (night > 0.3f) withA(0xFFF2B0, 0.95f) else op(shade(stone, 0.40f))
        cv.drawRect(cx - W * 0.018f, yb - H * 0.040f, cx - W * 0.015f, yb - H * 0.032f, p)
        cv.drawRect(cx + W * 0.002f, yb - H * 0.040f, cx + W * 0.005f, yb - H * 0.032f, p)
        cv.drawRect(cx + cw * 0.18f, yb - H * 0.013f, cx + cw * 0.18f + 3f * dens, yb - H * 0.006f, p)
        cv.drawRect(cx - cw * 0.25f, yb - H * 0.013f, cx - cw * 0.25f + 3f * dens, yb - H * 0.006f, p)
        if (night > 0.2f) {
            // faro di luce e bagliore caldo: il castello è illuminato come nella foto
            p.xfermode = Gfx.ADD
            p.color = OPAQUE
            p.shader = RadialGradient(cx, yb - H * 0.02f, W * 0.20f, withA(0xFFD890, 0.42f * night), withA(0xFFD890, 0f), Shader.TileMode.CLAMP)
            cv.drawCircle(cx, yb - H * 0.02f, W * 0.20f, p)
            p.shader = RadialGradient(rtx, yb - H * 0.046f, W * 0.05f, withA(0xFFFFFF, 0.90f * night), withA(0xFFFFFF, 0f), Shader.TileMode.CLAMP)
            cv.drawCircle(rtx, yb - H * 0.046f, W * 0.05f, p)
            p.shader = null
            p.color = withA(0xFFF2B0, 0.85f * night)
            var lx2 = cx - cw * 0.45f
            while (lx2 < cx + cw * 0.45f) {
                cv.drawCircle(lx2, yb - H * 0.012f, 1.6f * dens, p)
                lx2 += cw * 0.18f
            }
            p.xfermode = null
        }
    }

    /** Ruota panoramica sul lungomare, dietro al Crescent. */
    private fun drawSalFerris(cv: Canvas) {
        val f = 0.12f
        val loop = SAL_L * f * W
        val r = W * 0.20f
        val sx = fmod(0.273f * loop - scroll * f + W * 1.3f, loop) - W * 1.3f
        if (sx < -r * 1.4f || sx > W + r * 1.4f) return
        drawFerris(cv, sx, r)
    }

    private fun coastH(t: Float): Float {
        return if (t < 0.55f) 0.28f * sstep(t / 0.30f) else 0.28f * (1f - sstep((t - 0.55f) / 0.25f))
    }

    /** Costiera: scogliera con case a terrazze, chiesa con cupola maiolicata e viadotto ad archi sul mare. */
    private fun drawCoast(cv: Canvas) {
        val f = 0.18f
        val loop = SAL_L * f * W
        val a = P4A * loop
        val wd = (P4B - P4A) * loop
        val sa = fmod(a - scroll * f + W * 1.3f, loop) - W * 1.3f
        if (sa > W || sa + wd < 0f) return
        val sea0 = baseY + H * 0.02f
        val rock = layerCol(0xB9A68C, 0x1C2236, 0.16f)
        p.style = Paint.Style.FILL
        p.xfermode = null
        p.color = OPAQUE
        p.shader = LinearGradient(0f, sea0 - H * 0.30f, 0f, sea0, lerpC(rock, 0xFFFFFF, 0.12f), shade(rock, 0.80f), Shader.TileMode.CLAMP)
        path.reset()
        path.moveTo(sa, sea0)
        val n = 32
        for (i in 0..n) {
            val t = i / n.toFloat()
            path.lineTo(sa + wd * t, sea0 - H * coastH(t))
        }
        path.lineTo(sa + wd, sea0)
        path.close()
        cv.drawPath(path, p)
        p.shader = null
        // strati di roccia
        p.color = withA(0x000000, 0.08f)
        for (i in 0 until 7) {
            val t0 = 0.05f + 0.1f * i
            val x0 = sa + wd * t0
            if (x0 < -W * 0.2f || x0 > W) continue
            cv.drawRect(x0, sea0 - H * coastH(t0) * 0.95f, x0 + 2f * dens, sea0 - H * 0.01f, p)
        }
        // case a terrazze
        val hc = intArrayOf(0xF3EFE6, 0xE8C6BC, 0xEBD9B0, 0xF3EFE6, 0xD9A08C)
        for (j in 0 until 30) {
            val h = hash(j, 61, 8)
            val t = 0.06f + 0.66f * ((h % 1000) / 1000f)
            val x = sa + wd * t
            if (x < -W * 0.1f || x > W + W * 0.1f) continue
            val row = (h shr 10) % 3
            val yb = sea0 - H * coastH(t) * (0.30f + 0.22f * row)
            val hw = W * (0.022f + 0.012f * (((h shr 13) % 100) / 100f))
            val hh = hw * 0.85f
            val wc = layerCol(hc[(h shr 5) % hc.size], 0x1A1E34, 0.16f)
            p.color = op(wc)
            cv.drawRect(x, yb - hh, x + hw, yb, p)
            p.color = op(shade(wc, 0.86f))
            cv.drawRect(x + hw * 0.82f, yb - hh, x + hw, yb, p)
            p.color = op(layerCol(0xD9733C, 0x2E1C28, 0.16f))
            cv.drawRect(x - hw * 0.05f, yb - hh - hw * 0.14f, x + hw * 1.05f, yb - hh, p)
            val wd2 = hw * 0.16f
            p.color = if (night > 0.3f) withA(WARM[mood], 0.8f * night) else op(layerCol(0x2F7A5C, 0x0E2018, 0.16f))
            cv.drawRect(x + hw * 0.18f, yb - hh * 0.72f, x + hw * 0.18f + wd2, yb - hh * 0.40f, p)
            cv.drawRect(x + hw * 0.55f, yb - hh * 0.72f, x + hw * 0.55f + wd2, yb - hh * 0.40f, p)
        }
        // chiesa con campanile e cupola maiolicata (come ad Atrani), sulla parte alta e piatta della scogliera
        val tcx = sa + wd * 0.30f
        if (tcx > -W * 0.2f && tcx < W + W * 0.1f) {
            val yb = sea0 - H * coastH(0.34f) * 0.72f
            val tw = W * 0.024f
            // campanile
            p.color = op(layerCol(0xD9BC82, 0x2A2C46, 0.16f))
            cv.drawRect(tcx, yb - H * 0.080f, tcx + tw, yb, p)
            p.color = op(layerCol(0xB9A06C, 0x2A2C46, 0.16f))
            cv.drawRect(tcx - tw * 0.08f, yb - H * 0.082f, tcx + tw * 1.08f, yb - H * 0.078f, p)
            p.color = op(layerCol(0x4A3A28, 0x0E1018, 0.16f))
            rf.set(tcx + tw * 0.22f, yb - H * 0.066f, tcx + tw * 0.78f, yb - H * 0.046f)
            cv.drawRoundRect(rf, tw * 0.28f, tw * 0.28f, p)
            // corpo della chiesa e tetto
            p.color = op(layerCol(0xF3EFE6, 0x2A2C46, 0.16f))
            cv.drawRect(tcx + tw, yb - H * 0.030f, tcx + tw * 3.7f, yb, p)
            p.color = op(layerCol(0xD9733C, 0x2E1C28, 0.16f))
            cv.drawRect(tcx + tw, yb - H * 0.034f, tcx + tw * 3.7f, yb - H * 0.030f, p)
            // tamburo e cupola a spicchi verdi e gialli
            val cxd = tcx + tw * 2.35f
            p.color = op(layerCol(0xF3EFE6, 0x2A2C46, 0.16f))
            cv.drawRect(cxd - tw * 0.55f, yb - H * 0.042f, cxd + tw * 0.55f, yb - H * 0.034f, p)
            rf.set(cxd - tw * 0.75f, yb - H * 0.068f, cxd + tw * 0.75f, yb - H * 0.040f)
            cv.save()
            path.reset()
            path.addOval(rf, Path.Direction.CW)
            cv.clipPath(path)
            p.color = op(layerCol(0x5FB58A, 0x1C3A34, 0.16f))
            cv.drawRect(rf.left, rf.top, rf.right, rf.bottom, p)
            p.color = op(layerCol(0xE5D35A, 0x5A5030, 0.16f))
            for (q in 0 until 3) {
                val qx = rf.left + (rf.right - rf.left) * (0.18f + 0.30f * q)
                cv.drawRect(qx, rf.top, qx + (rf.right - rf.left) * 0.14f, rf.bottom, p)
            }
            cv.restore()
            p.color = op(layerCol(0xE8D060, 0x5A5030, 0.16f))
            cv.drawRect(cxd - 1f * dens, yb - H * 0.078f, cxd + 1f * dens, yb - H * 0.068f, p)
            cv.drawRect(cxd - 3f * dens, yb - H * 0.075f, cxd + 3f * dens, yb - H * 0.0735f, p)
        }
        // viadotto ad archi sul mare
        val vx0 = sa + wd * 0.40f
        val vx1 = sa + wd * 1.0f
        if (vx1 > 0f && vx0 < W) {
            val deck = baseY - H * 0.050f
            val bot = baseY + H * 0.010f
            val stone = layerCol(0x8F7F6A, 0x1E2034, 0.12f)
            val seaC = lerpC(lerpC(0x2E9DB4, 0x0E1D36, night), bot0(), 0.10f)
            p.color = op(stone)
            cv.drawRect(vx0, deck, vx1, bot, p)
            p.color = op(shade(stone, 0.80f))
            cv.drawRect(vx0, deck, vx1, deck + H * 0.004f, p)
            val na = 5
            val sw = (vx1 - vx0) / na
            for (i in 0 until na) {
                val ax = vx0 + sw * i + sw * 0.16f
                val aw = sw * 0.68f
                val ay = deck + H * 0.014f
                p.color = op(seaC)
                cv.drawRect(ax, ay + aw * 0.5f, ax + aw, bot, p)
                rf.set(ax, ay, ax + aw, ay + aw)
                cv.drawArc(rf, 180f, 180f, true, p)
                p.color = op(shade(stone, 0.70f))
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2f * dens
                cv.drawArc(rf, 180f, 180f, false, p)
                p.style = Paint.Style.FILL
            }
        }
    }

    private fun bot0(): Int = bot

    private fun drawSalLayer(cv: Canvas, list: ArrayList<SB>, f: Float, mid: Boolean) {
        val loop = SAL_L * f * W
        val haze = if (mid) 0.30f else 0.10f
        val base = baseY + H * 0.02f
        for (i in 0 until list.size) {
            val b = list[i]
            val bw = b.w * W
            val sx = fmod(b.x * W - scroll * f + W * 1.3f, loop) - W * 1.3f
            if (sx > W || sx + bw < 0f) continue
            drawSB(cv, b, i, sx, bw, base, haze, mid)
        }
    }

    private fun drawSB(cv: Canvas, b: SB, idx: Int, sx: Float, bw: Float, base: Float, haze: Float, mid: Boolean) {
        val bh = b.h * H
        val yt = base - bh
        val dayC = SB_COLS[b.c]
        val col = layerCol(dayC, lerpC(dayC, 0x141830, 0.86f), haze)
        val c2 = shade(col, 0.86f)
        p.style = Paint.Style.FILL
        p.shader = null
        when (b.kind) {
            10 -> salTeatro(cv, sx, bw, yt, base, layerCol(0xE6D8BE, 0x2A2C46, haze))
            11 -> salCampanile(cv, sx, bw, yt, base, layerCol(0xD9C49A, 0x2A2C46, haze))
            12 -> salCrescent(cv, idx, sx, bw, yt, base, layerCol(0xEAE0CA, 0x2A2C46, haze))
            14 -> salTorre(cv, idx, sx, bw, yt, base, layerCol(0xE4DAC6, 0x2A2C46, haze))
            13 -> salChiesa(cv, sx, bw, yt, base, layerCol(0xE8CFA0, 0x2A2C46, haze))
            else -> {
                p.color = op(col)
                cv.drawRect(sx, yt, sx + bw, base, p)
                p.color = op(c2)
                cv.drawRect(sx + bw * 0.86f, yt, sx + bw, base, p)
                if (b.kind == 1) {
                    path.reset()
                    path.moveTo(sx - bw * 0.03f, yt)
                    path.lineTo(sx + bw * 0.5f, yt - bw * 0.22f)
                    path.lineTo(sx + bw * 1.03f, yt)
                    path.close()
                    p.color = op(layerCol(0xB8654A, 0x2A1E2A, haze))
                    cv.drawPath(path, p)
                } else if (b.kind == 2) {
                    p.color = op(shade(col, 0.78f))
                    cv.drawRect(sx - bw * 0.02f, yt - H * 0.004f, sx + bw * 1.02f, yt + H * 0.003f, p)
                    cv.drawRect(sx + bw * 0.20f, yt - H * 0.014f, sx + bw * 0.42f, yt - H * 0.004f, p)
                } else {
                    p.color = op(shade(col, 0.80f))
                    cv.drawRect(sx - bw * 0.01f, yt, sx + bw * 1.01f, yt + H * 0.003f, p)
                }
                val cols = max(2, (bw / (W * 0.024f)).toInt())
                salWindows(cv, idx, sx, bw, yt + H * 0.008f, base - H * 0.03f, col, cols, H * (if (mid) 0.0095f else 0.0125f), mid)
                if (!mid && lampOn > 0.15f && hash(idx, 77, 3) % 5 == 0) {
                    luceFig(cv, sx + bw * 0.5f, yt + bh * 0.45f, min(bw * 0.4f, H * 0.03f), hash(idx, 78, 3) % 4, idx)
                }
            }
        }
        if (b.kind >= 10 && night > 0.2f) {
            p.xfermode = Gfx.ADD
            p.color = withA(0xFFD890, 0.13f * night)
            cv.drawRect(sx, yt, sx + bw, base, p)
            p.xfermode = null
        }
    }

    private fun salWindows(cv: Canvas, idx: Int, sx: Float, bw: Float, y0: Float, y1: Float, col: Int, cols: Int, ch: Float, mid: Boolean, dense: Boolean = false) {
        val rows = ((y1 - y0) / ch).toInt()
        if (rows < 1 || cols < 1) return
        val cw = bw / cols
        val dayA = (1f - night * 1.6f).coerceIn(0f, 1f) * (if (mid) 0.40f else 0.60f)
        val litA = (0.92f * night + 0.20f * cover).coerceAtMost(1f) * (if (mid) 0.60f else 0.90f)
        val dayCol = shade(col, 0.58f)
        val seed = idx + (if (mid) 300 else 0)
        p.style = Paint.Style.FILL
        for (rv in 0 until rows) {
            for (cc in 0 until cols) {
                val hh = hash(seed, rv, cc)
                val x0 = sx + cc * cw + cw * 0.30f
                val yy = y0 + rv * ch + ch * 0.22f
                if (dayA > 0.02f && hh % 100 < (if (dense) 100 else 55)) {
                    p.color = withA(dayCol, dayA)
                    cv.drawRect(x0, yy, x0 + cw * 0.40f, yy + ch * 0.55f, p)
                }
                if (litA > 0.02f && hh % 100 < (if (dense) 52 else 38)) {
                    p.color = withA(WARM[mood], litA)
                    cv.drawRect(x0, yy, x0 + cw * 0.40f, yy + ch * 0.55f, p)
                }
            }
        }
    }

    /** Campanile del Duomo: fusto in pietra, tre piani di archi, tamburo e cupola con lanterna. */
    private fun salCampanile(cv: Canvas, sx: Float, bw: Float, yt: Float, base: Float, col: Int) {
        val bh = base - yt
        val c2 = shade(col, 0.84f)
        val dk = shade(col, 0.42f)
        val shaftTop = yt + bh * 0.20f
        p.color = op(col)
        cv.drawRect(sx, shaftTop, sx + bw, base, p)
        p.color = op(c2)
        cv.drawRect(sx + bw * 0.80f, shaftTop, sx + bw, base, p)
        val ty = floatArrayOf(0.30f, 0.52f, 0.72f)
        for (t in 0 until 3) {
            val y0 = yt + bh * ty[t]
            p.color = op(shade(col, 0.78f))
            cv.drawRect(sx - bw * 0.04f, y0, sx + bw * 1.04f, y0 + bh * 0.012f, p)
            val n = t + 1
            val aw = bw * (0.50f / n)
            for (k in 0 until n) {
                val ax = sx + bw * ((k + 0.5f) / n) - aw * 0.5f
                p.color = if (t == 2 && night > 0.3f) withA(WARM[mood], 0.85f * night) else op(dk)
                rf.set(ax, y0 + bh * 0.03f, ax + aw, y0 + bh * 0.13f)
                cv.drawRoundRect(rf, aw * 0.5f, aw * 0.5f, p)
            }
        }
        // tamburo, cupola e lanterna
        p.color = op(c2)
        cv.drawRect(sx + bw * 0.10f, yt + bh * 0.10f, sx + bw * 0.90f, shaftTop, p)
        p.color = op(lerpC(col, 0x6F8F86, 0.6f))
        rf.set(sx + bw * 0.06f, yt + bh * 0.01f, sx + bw * 0.94f, yt + bh * 0.17f)
        cv.drawOval(rf, p)
        p.color = op(col)
        cv.drawRect(sx + bw * 0.42f, yt - bh * 0.04f, sx + bw * 0.58f, yt + bh * 0.04f, p)
        p.color = op(dk)
        cv.drawRect(sx + bw * 0.49f, yt - bh * 0.09f, sx + bw * 0.51f, yt - bh * 0.04f, p)
    }

    /** Teatro Verdi: facciata neoclassica con timpano e colonne. */
    private fun salTeatro(cv: Canvas, sx: Float, bw: Float, yt: Float, base: Float, col: Int) {
        val bh = base - yt
        p.color = op(col)
        cv.drawRect(sx, yt + bh * 0.30f, sx + bw, base, p)
        path.reset()
        path.moveTo(sx + bw * 0.06f, yt + bh * 0.30f)
        path.lineTo(sx + bw * 0.5f, yt)
        path.lineTo(sx + bw * 0.94f, yt + bh * 0.30f)
        path.close()
        p.color = op(shade(col, 0.92f))
        cv.drawPath(path, p)
        p.color = op(shade(col, 0.55f))
        cv.drawRect(sx + bw * 0.12f, yt + bh * 0.34f, sx + bw * 0.88f, base - bh * 0.12f, p)
        p.color = op(lerpC(col, 0xFFFFFF, 0.25f))
        for (i in 0 until 6) {
            val x = sx + bw * (0.14f + 0.145f * i)
            cv.drawRect(x, yt + bh * 0.34f, x + bw * 0.05f, base - bh * 0.12f, p)
        }
        p.color = op(shade(col, 0.90f))
        cv.drawRect(sx - bw * 0.02f, base - bh * 0.10f, sx + bw * 1.02f, base, p)
    }

    /** Chiesa con cupola maiolicata. */
    private fun salChiesa(cv: Canvas, sx: Float, bw: Float, yt: Float, base: Float, col: Int) {
        val bh = base - yt
        p.color = op(col)
        cv.drawRect(sx + bw * 0.12f, yt + bh * 0.55f, sx + bw * 0.88f, base, p)
        p.color = op(shade(col, 0.88f))
        cv.drawRect(sx + bw * 0.28f, yt + bh * 0.34f, sx + bw * 0.72f, yt + bh * 0.56f, p)
        p.color = op(lerpC(col, 0x5E9A7C, 0.65f))
        rf.set(sx + bw * 0.24f, yt + bh * 0.10f, sx + bw * 0.76f, yt + bh * 0.46f)
        cv.drawOval(rf, p)
        p.color = op(shade(col, 0.80f))
        cv.drawRect(sx + bw * 0.46f, yt + bh * 0.02f, sx + bw * 0.54f, yt + bh * 0.12f, p)
        cv.drawRect(sx + bw * 0.49f, yt - bh * 0.04f, sx + bw * 0.51f, yt + bh * 0.02f, p)
        p.color = op(shade(col, 0.45f))
        rf.set(sx + bw * 0.42f, base - bh * 0.22f, sx + bw * 0.58f, base)
        cv.drawRoundRect(rf, bw * 0.08f, bw * 0.08f, p)
    }

    /** Muretto in mattoni con cappello di granito, pilastri e ringhiera verde (lungomare). */
    private fun drawSeawall(cv: Canvas) {
        p.style = Paint.Style.FILL
        p.shader = null
        p.color = op(lerpC(0xB5523A, 0x3A2226, night))
        cv.drawRect(0f, roadY, W, asphY, p)
        p.color = withA(0x000000, 0.22f)
        cv.drawRect(0f, roadY + barH * 0.5f, W, roadY + barH * 0.5f + 1.2f * dens, p)
        val bs = W * 0.045f
        var bx = fmod(-scroll, bs) - bs
        var row = 0
        while (bx < W) {
            cv.drawRect(bx, roadY, bx + 1.2f * dens, roadY + barH * 0.5f, p)
            cv.drawRect(bx + bs * 0.5f, roadY + barH * 0.5f, bx + bs * 0.5f + 1.2f * dens, asphY, p)
            bx += bs
            row++
        }
        // pilastri
        val sp = W * 0.30f
        val x0 = fmod(-scroll + W * 0.12f, sp)
        val gran = op(lerpC(0x9A9690, 0x45454E, night))
        var k = -1
        while (k * sp + x0 < W + sp) {
            val x = x0 + k * sp
            p.color = op(lerpC(0xA24630, 0x32201F, night))
            cv.drawRect(x, roadY - H * 0.012f, x + W * 0.03f, asphY, p)
            p.color = gran
            cv.drawRect(x - W * 0.004f, roadY - H * 0.016f, x + W * 0.034f, roadY - H * 0.012f, p)
            k++
        }
        // cappello continuo in granito
        p.color = gran
        cv.drawRect(0f, roadY - H * 0.0035f, W, roadY + barH * 0.16f, p)
        // ringhiera verde
        p.color = op(lerpC(0x2E6B4C, 0x10241C, night))
        cv.drawRect(0f, roadY - H * 0.030f, W, roadY - H * 0.030f + 2.6f * dens, p)
        cv.drawRect(0f, roadY - H * 0.014f, W, roadY - H * 0.014f + 2.6f * dens, p)
        val ps = W * 0.02f
        var px = fmod(-scroll, ps) - ps
        while (px < W) {
            cv.drawRect(px, roadY - H * 0.030f, px + 2.2f * dens, roadY - H * 0.0035f, p)
            px += ps
        }
    }

    /** Lastricato del marciapiede/lungomare nella parte bassa dello schermo. */
    private fun drawPaving(cv: Canvas) {
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = LinearGradient(0f, deckBot, 0f, H, op(lerpC(0xA08C86, 0x2A2224, night)), op(lerpC(0x6E5C5A, 0x120E10, night)), Shader.TileMode.CLAMP)
        cv.drawRect(0f, deckBot, W, H, p)
        p.shader = null
        if (night > 0.3f || wx == Weather.RAIN || wx == Weather.SNOW) {
            cv.save()
            cv.clipRect(0f, deckBot, W, H)
            drawBokeh(cv)
            cv.restore()
        }
        // giunti del lastricato
        p.color = withA(0x000000, 0.14f)
        var y = deckBot + H * 0.012f
        var r = 0
        while (y < H) {
            cv.drawRect(0f, y, W, y + 1.3f * dens, p)
            val sw = W * 0.09f
            var x = fmod(-scroll * (1f + r * 0.02f) + (r % 2) * sw * 0.5f, sw) - sw
            while (x < W) {
                cv.drawRect(x, y, x + 1.3f * dens, y + H * 0.014f, p)
                x += sw
            }
            y += H * 0.014f
            r++
        }
        // linea bianca (pista ciclabile)
        p.color = withA(0xFFFFFF, 0.55f - 0.25f * night)
        cv.drawRect(0f, deckBot + H * 0.045f, W, deckBot + H * 0.045f + 3f * dens, p)
    }

    /** Luci d'Artista: festoni tra i lampioni e figure luminose sui palazzi. */
    private fun luceFig(cv: Canvas, cx: Float, cy: Float, r: Float, type: Int, idx: Int) {
        val a = lampOn * (0.75f + 0.25f * sin(lastT * 2f + idx))
        val c = when (type) { 0 -> 0xFFE8B0; 1 -> 0x9CC8FF; 2 -> 0xFFA8D0; else -> 0xB8FFE0 }
        p.xfermode = Gfx.ADD
        p.shader = RadialGradient(cx, cy, r * 2.6f, withA(c, 0.30f * a), withA(c, 0f), Shader.TileMode.CLAMP)
        p.style = Paint.Style.FILL
        cv.drawCircle(cx, cy, r * 2.6f, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = 2f * dens
        p.color = withA(c, 0.95f * a)
        when (type) {
            0 -> for (i in 0 until 8) {
                val an = i * PIF / 4f
                val rr = if (i % 2 == 0) r else r * 0.62f
                cv.drawLine(cx, cy, cx + cos(an) * rr, cy + sin(an) * rr, p)
            }
            1 -> {
                p.style = Paint.Style.FILL
                cv.drawCircle(cx + r * 0.4f, cy - r * 0.3f, r * 0.30f, p)
                p.style = Paint.Style.STROKE
                for (i in 0 until 3) cv.drawLine(cx + r * 0.3f, cy - r * 0.3f + (i - 1) * r * 0.22f, cx - r * 0.9f, cy + r * 0.5f + (i - 1) * r * 0.30f, p)
            }
            2 -> for (i in 0 until 3) {
                val y0 = cy - r + i * r * 0.55f
                val hw = r * (0.35f + 0.28f * i)
                cv.drawLine(cx, y0, cx - hw, y0 + r * 0.6f, p)
                cv.drawLine(cx, y0, cx + hw, y0 + r * 0.6f, p)
                cv.drawLine(cx - hw, y0 + r * 0.6f, cx + hw, y0 + r * 0.6f, p)
            }
            else -> for (i in 0 until 6) {
                val an = i * PIF / 3f
                cv.drawLine(cx, cy, cx + cos(an) * r, cy + sin(an) * r, p)
            }
        }
        p.style = Paint.Style.FILL
        p.xfermode = null
    }

    /** Crescent di piazza della Libertà: grande edificio basso a mezzaluna con porticato e file di finestre. */
    private fun salCrescent(cv: Canvas, idx: Int, sx: Float, bw: Float, yt: Float, base: Float, col: Int) {
        val bh = base - yt
        path.reset()
        path.moveTo(sx, base)
        path.lineTo(sx, yt + bh * 0.06f)
        path.quadTo(sx + bw * 0.5f, yt - bh * 0.04f, sx + bw, yt + bh * 0.06f)
        path.lineTo(sx + bw, base)
        path.close()
        p.color = op(col)
        cv.drawPath(path, p)
        // piano terra a porticato: vetrate scure e colonne
        val gy = base - bh * 0.20f
        p.color = op(shade(col, 0.42f))
        cv.drawRect(sx, gy, sx + bw, base, p)
        p.color = op(lerpC(col, 0xFFFFFF, 0.15f))
        var cxp = sx + bw * 0.01f
        while (cxp < sx + bw) {
            cv.drawRect(cxp, gy, cxp + bw * 0.006f, base, p)
            cxp += bw * 0.032f
        }
        // varco centrale
        p.color = op(shade(col, 0.30f))
        cv.drawRect(sx + bw * 0.47f, yt + bh * 0.06f, sx + bw * 0.53f, base, p)
        // fasce dei piani e lato destro in ombra
        p.color = withA(0x000000, 0.10f)
        var y = yt + bh * 0.10f
        while (y < gy) {
            cv.drawRect(sx, y, sx + bw, y + 1.4f * dens, p)
            y += bh * 0.14f
        }
        p.color = op(shade(col, 0.90f))
        cv.drawRect(sx + bw * 0.94f, yt + bh * 0.08f, sx + bw, gy, p)
        salWindows(cv, idx, sx, bw, yt + bh * 0.11f, gy - bh * 0.01f, col, 40, bh * 0.14f, false, true)
    }

    /** Torre in cemento chiaro accanto al Crescent. */
    private fun salTorre(cv: Canvas, idx: Int, sx: Float, bw: Float, yt: Float, base: Float, col: Int) {
        val bh = base - yt
        p.color = op(col)
        cv.drawRect(sx, yt, sx + bw, base, p)
        p.color = op(shade(col, 0.86f))
        cv.drawRect(sx + bw * 0.8f, yt, sx + bw, base, p)
        p.color = op(shade(col, 0.70f))
        cv.drawRect(sx - bw * 0.08f, yt - bh * 0.03f, sx + bw * 1.08f, yt, p)
        salWindows(cv, idx, sx + bw * 0.1f, bw * 0.7f, yt + bh * 0.06f, base - bh * 0.05f, col, 3, bh * 0.07f, false, true)
    }

    /** Palma: fusto rastremato con anelli e chioma di foglie piene. */
    private fun drawPalm(cv: Canvas, x: Float, h: Float, hs: Int, m: Int) {
        val byy = roadY + barH * 0.3f
        val lean = (((hs shr 3) % 100) / 100f - 0.5f) * W * 0.025f
        val tx = x + lean + sin(lastT * 0.8f + m) * dens * 1.5f
        val ty = byy - h
        val qx = x + lean * 0.2f
        val qy = byy - h * 0.55f
        val trunk = op(layerCol(0x7A6650, 0x1E1A1C, 0.05f))
        val leaf = op(layerCol(0x4C8A52, 0x12281C, 0.05f))
        val leaf2 = op(layerCol(0x356B3F, 0x0C1E14, 0.05f))
        p.style = Paint.Style.FILL
        p.shader = null
        p.xfermode = null
        path.reset()
        path.moveTo(x - 5.5f * dens, byy)
        path.quadTo(qx - 3.5f * dens, qy, tx - 3f * dens, ty)
        path.lineTo(tx + 3f * dens, ty)
        path.quadTo(qx + 3.5f * dens, qy, x + 5.5f * dens, byy)
        path.close()
        p.color = trunk
        cv.drawPath(path, p)
        // anelli del fusto
        p.color = withA(0x000000, 0.22f)
        for (r in 1..8) {
            val t = r / 9f
            val xr = (1f - t) * (1f - t) * x + 2f * t * (1f - t) * qx + t * t * tx
            val yr = (1f - t) * (1f - t) * byy + 2f * t * (1f - t) * qy + t * t * ty
            cv.drawRect(xr - 4f * dens, yr, xr + 4f * dens, yr + 1.3f * dens, p)
        }
        // chioma
        val fl = H * 0.062f
        for (j in 0 until 11) {
            val an = PIF * (0.03f + 0.94f * j / 10f)
            val ca = cos(an)
            val sa = sin(an)
            val ex = tx + ca * fl
            val ey = ty - sa * fl * 0.55f + abs(ca) * fl * 0.45f
            val qxl = tx + ca * fl * 0.55f
            val qyl = ty - sa * fl * 0.85f
            val wd = fl * 0.11f
            path.reset()
            path.moveTo(tx, ty)
            path.quadTo(qxl, qyl - wd, ex, ey)
            path.quadTo(qxl, qyl + wd * 1.4f, tx, ty)
            p.color = if (j % 2 == 0) leaf else leaf2
            cv.drawPath(path, p)
        }
        p.color = op(layerCol(0x6B4A2C, 0x1A120C, 0.05f))
        cv.drawCircle(tx - 3f * dens, ty + 4f * dens, 3f * dens, p)
        cv.drawCircle(tx + 3f * dens, ty + 4f * dens, 3f * dens, p)
    }

    /** Albero tondo (agrumi) del centro, con le lucine di sera. */
    private fun drawRoundTree(cv: Canvas, x: Float, h: Float, hs: Int, m: Int) {
        val byy = roadY + barH * 0.3f
        p.style = Paint.Style.FILL
        p.shader = null
        p.xfermode = null
        p.color = op(layerCol(0x7A6650, 0x1E1A1C, 0.05f))
        cv.drawRect(x - 3f * dens, byy - h * 0.5f, x + 3f * dens, byy, p)
        val r = h * 0.36f
        val cy = byy - h * 0.72f
        p.color = op(layerCol(0x3E7A3C, 0x0F2018, 0.05f))
        cv.drawCircle(x, cy, r, p)
        p.color = op(layerCol(0x4F9048, 0x143020, 0.05f))
        cv.drawCircle(x - r * 0.2f, cy - r * 0.25f, r * 0.7f, p)
        if (lampOn > 0.15f) {
            p.xfermode = Gfx.ADD
            for (i in 0 until 12) {
                val an = i * 0.52f + (hs % 7)
                val rr = r * (0.35f + 0.55f * (((i * 37 + hs) % 10) / 10f))
                val c = if (i % 2 == 0) 0xFFE8B0 else 0xBFD8FF
                p.color = withA(c, lampOn * (0.55f + 0.45f * sin(lastT * 2.5f + i + m)))
                cv.drawCircle(x + cos(an) * rr, cy + sin(an) * rr, 1.8f * dens, p)
            }
            p.xfermode = null
        }
    }

    /** Palme (o alberi tondi nel centro) equidistanti: una a metà tra due lampioni. */
    private fun drawPalms(cv: Canvas) {
        val sp = W * 0.53f
        val x0 = fmod(-scroll + W * 0.04f, sp)
        var k = -1
        while (k * sp + x0 < W + sp) {
            val x = x0 + k * sp + sp * 0.5f
            val wx = x + scroll
            val m = Math.round((wx - W * 0.04f - sp * 0.5f) / sp)
            val ph = salPh(wx)
            val hs = hash(m, 3, 5)
            val h = H * (0.095f + 0.025f * ((hs % 100) / 100f))
            if (ph >= P2A && ph <= P2B) drawRoundTree(cv, x, h, hs, m) else drawPalm(cv, x, h, hs, m)
            k++
        }
    }

    /** Luci d'Artista: filo con lampadine tra due lampioni e, nel centro, tende luminose, globi dorati e dischi. */
    private fun luceGarland(cv: Canvas, hx: Float, hy: Float, sp: Float, k: Int, rich: Boolean) {
        val sag = H * 0.030f
        p.xfermode = null
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.2f * dens
        p.color = withA(0x000000, 0.30f * lampOn)
        path.reset()
        path.moveTo(hx, hy)
        path.quadTo(hx + sp * 0.5f, hy + 2f * sag, hx + sp, hy)
        cv.drawPath(path, p)
        p.style = Paint.Style.FILL
        p.xfermode = Gfx.ADD
        for (j in 1..12) {
            val t = j / 13f
            val x = hx + sp * t
            val y = hy + sag * 4f * t * (1f - t)
            val c = when ((j + k) % 3) { 0 -> 0xFFE8B0; 1 -> 0x9CC8FF; else -> 0xFFA8D0 }
            val a = lampOn * (0.6f + 0.4f * sin(lastT * 3f + k + j))
            p.shader = null
            p.color = withA(c, 0.95f * a)
            cv.drawCircle(x, y, 2.2f * dens, p)
        }
        if (rich) {
            for (mm in 1..3) {
                val t = mm / 4f
                val x = hx + sp * t
                val y = hy + sag * 4f * t * (1f - t)
                val a = lampOn * (0.75f + 0.25f * sin(lastT * 2f + k + mm))
                when ((k + mm) % 3) {
                    0 -> for (b in 0 until 6) {
                        val byy = y + b * H * 0.0075f
                        p.shader = null
                        p.color = withA(0xDDEBFF, 0.95f * a)
                        cv.drawCircle(x, byy, 2f * dens, p)
                        p.color = OPAQUE
                        p.shader = RadialGradient(x, byy, 7f * dens, withA(0xBFD8FF, 0.30f * a), withA(0xBFD8FF, 0f), Shader.TileMode.CLAMP)
                        cv.drawCircle(x, byy, 7f * dens, p)
                    }
                    1 -> {
                        val r = H * 0.016f
                        p.color = OPAQUE
                        p.shader = RadialGradient(x, y + r, r * 2.4f, withA(0xFFC850, 0.80f * a), withA(0xFFC850, 0f), Shader.TileMode.CLAMP)
                        cv.drawCircle(x, y + r, r * 2.4f, p)
                        p.shader = null
                        p.color = withA(0xFFE9A8, 0.85f * a)
                        cv.drawCircle(x, y + r, r * 0.75f, p)
                    }
                    else -> {
                        val r = H * 0.013f
                        p.color = OPAQUE
                        p.shader = RadialGradient(x, y + r, r * 2.2f, withA(0x9CC8FF, 0.60f * a), withA(0x9CC8FF, 0f), Shader.TileMode.CLAMP)
                        cv.drawCircle(x, y + r, r * 2.2f, p)
                        p.shader = null
                        p.color = withA(0xEAF4FF, 0.90f * a)
                        cv.drawCircle(x, y + r, r * 0.55f, p)
                    }
                }
            }
        }
        p.shader = null
        p.xfermode = null
    }

    private fun salLamp(cv: Canvas, lx: Float, ty: Float, hy: Float, luci: Boolean) {
        p.style = Paint.Style.FILL
        p.shader = null
        p.xfermode = null
        p.color = op(lerpC(0x2B2B31, 0x15151A, night))
        cv.drawRect(lx - 2.2f * dens, ty + 14f * dens, lx + 2.2f * dens, roadY + barH * 0.3f, p)
        cv.drawRect(lx - 4.5f * dens, roadY - H * 0.012f, lx + 4.5f * dens, roadY + barH * 0.3f, p)
        cv.drawRect(lx - 3.5f * dens, ty + H * 0.03f, lx + 3.5f * dens, ty + H * 0.03f + 3f * dens, p)
        path.reset()
        path.moveTo(lx - 10f * dens, hy - 12f * dens)
        path.lineTo(lx + 10f * dens, hy - 12f * dens)
        path.lineTo(lx + 5.5f * dens, hy + 7f * dens)
        path.lineTo(lx - 5.5f * dens, hy + 7f * dens)
        path.close()
        p.color = if (lampOn > 0.05f) withA(0xFFF1CC, 0.65f + 0.35f * lampOn) else 0xFFC9CCDA.toInt()
        cv.drawPath(path, p)
        p.color = op(lerpC(0x2B2B31, 0x15151A, night))
        path.reset()
        path.moveTo(lx - 12f * dens, hy - 12f * dens)
        path.lineTo(lx, hy - 20f * dens)
        path.lineTo(lx + 12f * dens, hy - 12f * dens)
        path.close()
        cv.drawPath(path, p)
        cv.drawRect(lx - 2f * dens, hy + 7f * dens, lx + 2f * dens, hy + 11f * dens, p)
        // fiocco di neve luminoso sul lampione (Luci d'Artista)
        if (luci && lampOn > 0.15f) luceFig(cv, lx, hy - H * 0.034f, H * 0.020f, 3, 0)
    }
}
