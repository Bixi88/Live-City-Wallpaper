package app.cityweather

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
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
        private val TINT = intArrayOf(0x6A5ACD, 0x2A7F8E, 0xB07A9A, 0x9A7A50)
        private val WIN = intArrayOf(0xFFE8A0, 0x9FF0FF, 0xFFD0E0, 0xFFC870)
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
    private val bkX = FloatArray(10)
    private val bkY = FloatArray(10)
    private val bkS = FloatArray(10)
    private val rainPts = FloatArray(800 * 4)
    private val snowA = FloatArray(800 * 2)
    private val snowB = FloatArray(800 * 2)
    private val bursts = ArrayList<Burst>()
    private val hsv = FloatArray(3)

    // movimento
    private var lastT = 0f
    private var scroll = 0f
    private var speedCur = 0f
    private var tiltX = 0f
    private var tiltY = 0f

    // stato del frame corrente
    private var W = 1f
    private var H = 1f
    private var dens = 1f
    private var xOff = 0f
    private var roadY = 0f
    private var rh = 0f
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
        gen(far, rnd, 0.06f, 0.11f, 0.12f, 0.34f, 0.7f)
        gen(mid, rnd, 0.06f, 0.10f, 0.10f, 0.26f, 0.85f)
        gen(near, rnd, 0.05f, 0.09f, 0.06f, 0.20f, 1.0f)
        far.add(Bld(0.35f, 0.075f, 0.50f, 5))
        far.add(Bld(1.05f, 0.07f, 0.44f, 6))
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

    private fun parX(d: Float): Float = tiltX * W * 0.035f * d
    private fun parY(d: Float): Float = tiltY * H * 0.006f * d

    private fun resolve(cfg: Config): Rs {
        if (cfg.live) {
            val d = WeatherRepo.data
            if (d != null && d.cityIndex == cfg.cityIndex) {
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

    fun draw(cv: Canvas, w: Int, h: Int, t: Float, cfg: Config, xOffset: Float, tx: Float, ty: Float) {
        val dt = (t - lastT).coerceIn(0f, 0.1f)
        lastT = t
        W = w.toFloat(); H = h.toFloat(); dens = W / 1080f; xOff = xOffset
        tiltX = if (cfg.tilt) tx else 0f
        tiltY = if (cfg.tilt) ty else 0f
        p.reset()
        p.isAntiAlias = true
        val r = resolve(cfg)
        wx = r.weather; wi = r.intensity
        mood = cfg.mood.coerceIn(0, 3)
        q = when (cfg.quality) { 0 -> 1f; 1 -> 0.7f; else -> 0.4f }

        // velocità dell'auto = velocità dello sfondo
        val spdMul = when (cfg.driving) { 1 -> 0.55f; 2 -> 2.0f; else -> 1f }
        val target = W * 0.30f * spdMul
        speedCur += (target - speedCur) * min(1f, dt * 3f)
        scroll += speedCur * dt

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
        top = lerpC(lerpC(sk[0], sk[2], tw1), sk[4], tw2)
        bot = lerpC(lerpC(sk[1], sk[3], tw1), sk[5], tw2)
        val dk = cover * 0.65f
        top = lerpC(top, lerpC(gray(top), 0x000000, 0.15f), dk)
        bot = lerpC(bot, lerpC(gray(bot), 0x000000, 0.15f), dk)

        roadY = H * (0.80f - 0.28f * cfg.position)
        rh = H * 0.07f
        baseY = roadY

        drawSky(cv)
        drawStars(cv)
        drawBodies(cv, s)
        drawClouds(cv)
        drawPlane(cv)
        drawHeli(cv)
        drawLayer(cv, far, scroll * 0.03f, layerCol(0xA7A9C6, 0x2A2B4A, 0.45f), 0, parX(0.3f), parY(0.3f), 0)
        drawHaze(cv)
        drawLayer(cv, mid, scroll * 0.07f, layerCol(0x7F82A3, 0x1C1D38, 0.28f), if (cfg.quality == 0) 1 else 0, parX(0.6f), parY(0.6f), 100)
        drawLayer(cv, near, scroll * 0.15f, layerCol(0x585B7C, 0x10111F, 0.12f), if (cfg.quality < 2) 2 else 0, parX(1f), parY(1f), 200)
        drawTrain(cv)
        drawRoad(cv)
        drawLamps(cv)
        drawCars(cv, cfg)
        if (wx == Weather.RAIN || wx == Weather.SNOW) drawBokeh(cv)
        if (wx == Weather.RAIN) drawRain(cv)
        if (wx == Weather.SNOW) drawSnow(cv)
        if (r.thunder || (wx == Weather.RAIN && wi > 0.85f)) drawLightning(cv)
        drawBursts(cv)
    }

    private fun layerCol(day: Int, nightC: Int, haze: Float): Int {
        var c = lerpC(day, nightC, night)
        c = lerpC(c, bot, haze)
        c = lerpC(c, TINT[mood], 0.10f)
        return lerpC(c, gray(c), cover * 0.3f)
    }

    // ---------- cielo ----------

    private fun drawSky(cv: Canvas) {
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0f, 0f, baseY, top, bot, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, W, H, p)
        p.shader = null
    }

    private fun drawStars(cv: Canvas) {
        val a = (1f - tw1) * (1f - cover * 1.2f)
        if (a <= 0.03f) return
        val n = (starX.size * (0.4f + 0.6f * q)).toInt()
        for (i in 0 until n) {
            val tw = 0.55f + 0.45f * sin(lastT * (0.8f + starS[i]) + i)
            p.color = withA(0xFFFFFF, a * tw)
            cv.drawCircle(starX[i] * W + parX(0.1f), starY[i] * baseY * 0.85f, (0.8f + starS[i] * 1.4f) * dens, p)
        }
    }

    private fun drawBodies(cv: Canvas, s: Float) {
        val pr = (s - 6f) / 12f
        if (pr > -0.04f && pr < 1.04f) {
            val x = W * (0.12f + 0.76f * pr) - xOff * W * 0.02f + parX(0.15f)
            val y = baseY * 0.9f - sin(pr.coerceIn(0f, 1f) * PIF) * baseY * 0.66f
            val a = 1f - cover * 0.85f
            val col = lerpC(0xFFB070, 0xFFF4D0, tw2)
            p.shader = RadialGradient(x, y, W * 0.22f, withA(col, 0.5f * a), withA(col, 0f), Shader.TileMode.CLAMP)
            cv.drawCircle(x, y, W * 0.22f, p)
            p.shader = null
            p.color = withA(col, a)
            cv.drawCircle(x, y, W * 0.045f, p)
        }
        val mp = (fmod(s + 12f, 24f) - 6f) / 12f
        if (mp in 0f..1f) {
            val x = W * (0.12f + 0.76f * mp) - xOff * W * 0.02f + parX(0.15f)
            val y = baseY * 0.9f - sin(mp * PIF) * baseY * 0.66f
            val edge = (min(mp, 1f - mp) * 8f).coerceIn(0f, 1f)
            val a = edge * (1f - cover * 0.9f)
            p.shader = RadialGradient(x, y, W * 0.16f, withA(0xBFD0FF, 0.25f * a), withA(0xBFD0FF, 0f), Shader.TileMode.CLAMP)
            cv.drawCircle(x, y, W * 0.16f, p)
            p.shader = null
            p.color = withA(0xF2EFE0, a)
            cv.drawCircle(x, y, W * 0.04f, p)
            p.color = withA(0xB8B5A8, 0.35f * a)
            cv.drawCircle(x - W * 0.012f, y - W * 0.008f, W * 0.008f, p)
            cv.drawCircle(x + W * 0.01f, y + W * 0.01f, W * 0.006f, p)
        }
    }

    private fun drawClouds(cv: Canvas) {
        val nVis = (2 + cover * 6f + 0.5f).toInt().coerceAtMost(8)
        val a = 0.28f + 0.6f * cover
        var col = lerpC(bot, lerpC(0x40466A, 0xFFFFFF, light), 0.55f)
        col = lerpC(col, 0x5A6073, cover * 0.55f)
        col = lerpC(bot, col, a)
        p.color = op(col)
        val span = W * 1.5f
        for (i in 0 until nVis) {
            val x = fmod(cloudX[i] * span + lastT * cloudV[i] * W * 0.012f - scroll * 0.01f - xOff * W * 0.05f + parX(0.2f), span) - W * 0.25f
            val y = baseY * (0.10f + cloudY[i] * 0.42f)
            val r = W * (0.05f + cloudS[i] * 0.05f)
            cv.drawCircle(x, y, r, p)
            cv.drawCircle(x + r * 0.9f, y - r * 0.3f, r * 0.8f, p)
            cv.drawCircle(x - r * 0.9f, y + r * 0.05f, r * 0.7f, p)
            cv.drawCircle(x + r * 1.7f, y + r * 0.1f, r * 0.6f, p)
            cv.drawCircle(x - r * 1.6f, y + r * 0.2f, r * 0.55f, p)
        }
    }

    // ---------- aereo ed elicottero ----------

    private fun drawPlane(cv: Canvas) {
        val dur = 22f
        val ph = fmod(lastT + 20f, 70f)
        if (ph >= dur) return
        val s = W * 0.07f
        val x = W * 1.1f - (ph / dur) * (W * 1.3f) + parX(0.25f)
        val y = baseY * 0.20f + sin(ph * 0.3f) * H * 0.003f
        val col = lerpC(0xE6E8F2, 0x30344D, night * 0.7f)
        // scia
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
        }
    }

    private fun drawHeli(cv: Canvas) {
        val dur = 26f
        val ph = fmod(lastT + 45f, 90f)
        if (ph >= dur) return
        val s = W * 0.06f
        val x = -W * 0.15f + (ph / dur) * (W * 1.3f) + parX(0.3f)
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
            p.shader = LinearGradient(x + s * 0.2f, y + s * 0.1f, x + s * 0.5f, y + s * 1.6f,
                withA(0xFFF1C8, 0.20f * night), withA(0xFFF1C8, 0f), Shader.TileMode.CLAMP)
            path.reset()
            path.moveTo(x + s * 0.2f, y + s * 0.1f); path.lineTo(x + s * 0.15f, y + s * 1.6f)
            path.lineTo(x + s * 0.85f, y + s * 1.6f); path.close()
            cv.drawPath(path, p)
            p.shader = null
        }
    }

    // ---------- skyline a strati ----------

    private fun hash(a: Int, b: Int, c: Int): Int {
        var h = a * 73856093 xor b * 19349663 xor c * 83492791
        h = h xor (h ushr 13)
        return h and 0x7fffffff
    }

    private fun drawLayer(cv: Canvas, list: ArrayList<Bld>, off: Float, col: Int, winMode: Int,
                          pX: Float, pY: Float, idBase: Int) {
        val tile = W * TILE
        val c2 = shade(col, 0.88f)
        val ch = H * 0.0125f
        val bottom = baseY + H * 0.02f
        val winA = (0.05f + 0.90f * night + 0.25f * cover).coerceAtMost(1f)
        p.style = Paint.Style.FILL
        for (i in 0 until list.size) {
            val b = list[i]
            val bw = b.w * W
            val px = fmod(b.x * W - off + pX, tile) - W * 0.15f
            if (px > W || px + bw < 0f) continue
            val bh = b.h * H
            val y0 = baseY - bh + pY
            if (b.tier >= 5) {
                tower(cv, px + bw * 0.5f, y0, bw, bh, shade(col, 0.92f))
                continue
            }
            p.color = col
            if (b.tier == 3) {
                path.reset()
                path.moveTo(px, bottom); path.lineTo(px, y0)
                path.lineTo(px + bw, y0 - H * 0.04f); path.lineTo(px + bw, bottom); path.close()
                cv.drawPath(path, p)
            } else {
                cv.drawRect(px, y0, px + bw, bottom, p)
                if (b.tier == 1) cv.drawRect(px + bw * 0.15f, y0 - H * 0.01f, px + bw * 0.85f, y0, p)
                else if (b.tier == 2) cv.drawRect(px + bw * 0.48f, y0 - H * 0.025f, px + bw * 0.52f, y0, p)
            }
            p.color = c2
            cv.drawRect(px + bw * 0.74f, y0, px + bw, bottom, p)
            if (winMode > 0) {
                val cols = max(2, (bw / (W * (if (winMode == 2) 0.024f else 0.034f))).toInt())
                val rows = (bh / ch).toInt() - 1
                val cw = bw / cols
                p.color = withA(WIN[mood], winA * (if (winMode == 2) 0.9f else 0.55f))
                for (rv in 1..rows) {
                    for (cc in 0 until cols) {
                        if (hash(idBase + i, rv, cc) % 100 < 42) {
                            val wx0 = px + cc * cw + cw * 0.25f
                            val wy0 = y0 + rv * ch + ch * 0.2f
                            cv.drawRect(wx0, wy0, wx0 + cw * 0.5f, wy0 + ch * 0.5f, p)
                        }
                    }
                }
            }
        }
    }

    private fun tower(cv: Canvas, cx: Float, y0: Float, tw: Float, th: Float, col: Int) {
        val by = baseY + H * 0.02f
        p.color = col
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
        if (night > 0.2f) {
            p.color = withA(0xFF3B30, night * (0.5f + 0.5f * sin(lastT * 3f)))
            cv.drawCircle(cx, by - th, 4f * dens, p)
        }
        if (y0 < 0f) return
    }

    private fun drawHaze(cv: Canvas) {
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(
            0f, baseY - H * 0.25f, 0f, baseY,
            withA(bot, 0f), withA(bot, 0.30f + 0.3f * cover), Shader.TileMode.CLAMP
        )
        cv.drawRect(0f, baseY - H * 0.25f, W, baseY, p)
        p.shader = null
    }

    private fun drawTrain(cv: Canvas) {
        val ry = roadY - H * 0.004f + parY(1.2f)
        p.style = Paint.Style.FILL
        p.color = withA(lerpC(0x555A75, 0x20233A, night), 0.9f)
        cv.drawRect(0f, ry, W, ry + H * 0.003f, p)
        val cyc = 50f
        val dur = 14f
        val ph = fmod(lastT + 12f, cyc)
        if (ph >= dur) return
        val len = W * 0.8f
        val x = -len + (ph / dur) * (W + len) + parX(1.2f)
        val segs = 5
        val sw = len / segs
        val th = H * 0.026f
        for (i in 0 until segs) {
            val sx = x + i * sw
            p.color = op(lerpC(0xDADDE8, 0x3A3F55, night * 0.7f))
            rf.set(sx + sw * 0.03f, ry - th, sx + sw * 0.97f, ry)
            cv.drawRoundRect(rf, 8f * dens, 8f * dens, p)
            p.color = op(lerpC(0x7C8AAE, 0xFFE7A0, night))
            rf.set(sx + sw * 0.1f, ry - th * 0.78f, sx + sw * 0.9f, ry - th * 0.42f)
            cv.drawRect(rf, p)
        }
        // faro del treno (davanti = a destra)
        val hx = x + len
        p.xfermode = Gfx.ADD
        p.shader = RadialGradient(hx, ry - th * 0.4f, W * 0.07f, withA(0xFFF1C8, 0.55f * max(night, 0.3f)), withA(0xFFF1C8, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(hx, ry - th * 0.4f, W * 0.07f, p)
        p.shader = null
        p.xfermode = null
    }

    // ---------- strada sopraelevata ----------

    private fun drawRoad(cv: Canvas) {
        val pY = parY(1.5f)
        val rY = roadY + pY
        p.style = Paint.Style.FILL
        p.shader = null
        // sotto il viadotto
        p.shader = LinearGradient(0f, rY + rh, 0f, H,
            op(lerpC(0x3A3A48, 0x15151F, night)), op(lerpC(0x1E1E28, 0x07070C, night)), Shader.TileMode.CLAMP)
        cv.drawRect(0f, rY + rh, W, H, p)
        p.shader = null
        // pilastri
        val sp = W * 0.55f
        val x0 = fmod(-scroll + parX(1.5f), sp)
        p.color = op(lerpC(0x6A6A78, 0x22222E, night))
        var k = -1
        while (k * sp + x0 < W + sp) {
            val x = x0 + k * sp
            cv.drawRect(x, rY + rh + H * 0.012f, x + W * 0.035f, H, p)
            k++
        }
        // trave del viadotto
        p.color = op(lerpC(0x8A8A98, 0x2C2C3A, night))
        cv.drawRect(0f, rY + rh, W, rY + rh + H * 0.012f, p)
        // asfalto
        p.color = op(lerpC(0x4A4D5C, 0x15161F, night))
        cv.drawRect(0f, rY, W, rY + rh, p)
        // striscia chiara bordo corsia
        p.color = withA(0xFFFFFF, 0.35f - 0.2f * night)
        cv.drawRect(0f, rY + rh * 0.93f, W, rY + rh * 0.945f, p)
        // tratteggio che scorre
        p.color = withA(0xFFFFFF, 0.55f - 0.3f * night)
        val dw = W * 0.06f
        val per = dw * 2f
        var x = fmod(-scroll + parX(1.5f), per) - per
        while (x < W) {
            cv.drawRect(x, rY + rh * 0.48f, x + dw, rY + rh * 0.48f + H * 0.0025f, p)
            x += per
        }
        // pozzanghere/riflessi se piove
        if (wx == Weather.RAIN) {
            p.color = withA(0xBFD0FF, 0.10f * wi)
            cv.drawRect(0f, rY, W, rY + rh, p)
        }
        // barriera
        p.color = op(lerpC(0x9A9FB5, 0x2B2D40, night))
        cv.drawRect(0f, rY - H * 0.010f, W, rY + H * 0.003f, p)
        p.color = op(lerpC(0x7A7F95, 0x23253A, night))
        val ps = W * 0.05f
        var bx = fmod(-scroll + parX(1.5f), ps) - ps
        while (bx < W) {
            cv.drawRect(bx, rY - H * 0.010f, bx + W * 0.006f, rY + H * 0.003f, p)
            bx += ps
        }
        if (wx == Weather.SNOW) {
            p.color = withA(0xFFFFFF, 0.8f * wi)
            cv.drawRect(0f, rY - H * 0.012f, W, rY - H * 0.009f, p)
        }
    }

    private fun drawLamps(cv: Canvas) {
        val pY = parY(1.5f)
        val rY = roadY + pY
        val sp = W * 0.5f
        val x0 = fmod(-scroll + parX(1.5f), sp)
        val ph = H * 0.085f
        var k = -1
        while (k * sp + x0 < W + sp) {
            val lx = x0 + k * sp
            val ty = rY - ph
            p.style = Paint.Style.FILL
            p.color = op(lerpC(0x6B7088, 0x1A1C2A, night))
            cv.drawRect(lx - 2.5f * dens, ty, lx + 2.5f * dens, rY, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 4f * dens
            p.strokeCap = Paint.Cap.ROUND
            path.reset()
            path.moveTo(lx, ty + 6f * dens)
            path.quadTo(lx, ty - 6f * dens, lx + W * 0.035f, ty)
            cv.drawPath(path, p)
            p.style = Paint.Style.FILL
            val gx = lx + W * 0.035f
            val gy = ty + 3f * dens
            if (lampOn > 0.05f) {
                p.xfermode = Gfx.ADD
                p.shader = RadialGradient(gx, gy, W * 0.09f, withA(0xFFE3A0, 0.45f * lampOn), withA(0xFFE3A0, 0f), Shader.TileMode.CLAMP)
                cv.drawCircle(gx, gy, W * 0.09f, p)
                p.shader = LinearGradient(gx, gy, gx, rY + rh * 0.8f, withA(0xFFE3A0, 0.20f * lampOn), withA(0xFFE3A0, 0f), Shader.TileMode.CLAMP)
                path.reset()
                path.moveTo(gx - 3f * dens, gy); path.lineTo(gx + 3f * dens, gy)
                path.lineTo(gx + W * 0.07f, rY + rh * 0.8f); path.lineTo(gx - W * 0.07f, rY + rh * 0.8f); path.close()
                cv.drawPath(path, p)
                p.shader = null
                p.xfermode = null
                p.color = withA(0xFFF6D0, lampOn)
                cv.drawCircle(gx, gy, 4.5f * dens, p)
            } else {
                p.color = 0xFFC9CCDA.toInt()
                cv.drawCircle(gx, gy, 3.5f * dens, p)
            }
            k++
        }
    }

    // ---------- veicoli ----------

    private fun drawCars(cv: Canvas, cfg: Config) {
        val spdFrac = (speedCur / (W * 0.30f)).coerceIn(0f, 1.6f)
        // auto in corsia opposta (appare ogni tanto)
        val u2 = W * 0.20f
        val span2 = W * 4.5f
        val pos2 = fmod(scroll * 1.6f + W * 1.0f, span2)
        val cx2 = W + u2 * 1.2f - pos2
        if (cx2 > -u2 * 1.3f && cx2 < W + u2 * 1.3f) {
            cv.save()
            cv.translate(cx2, roadY + rh * 0.52f + parY(1.5f))
            cv.scale(-1f, 1f)
            Cars.draw(cv, p, path, 1, u2, op(0x1A1A20), night, lightsOn, lastT, scroll * 1.6f)
            cv.restore()
        }
        // auto scelta: ferma sullo schermo, comanda lo sfondo
        val u = W * 0.36f
        val gy = roadY + rh * 0.88f + parY(1.5f)
        val bob = sin(lastT * 11f) * u * 0.0016f * spdFrac
        val cx = W * 0.34f + parX(1.5f)
        val colorRgb = if (cfg.carColor in 1..9) Cars.COLORS[cfg.carColor - 1] else Cars.AUTO[cfg.car]
        cv.save()
        cv.translate(cx, gy + bob)
        Cars.draw(cv, p, path, cfg.car, u, op(colorRgb), night, lightsOn, lastT, scroll)
        cv.restore()
        p.style = Paint.Style.FILL
        p.shader = null
        p.xfermode = null
    }

    // ---------- meteo ----------

    private fun drawBokeh(cv: Canvas) {
        val a = 0.07f + 0.08f * lampOn
        p.style = Paint.Style.FILL
        p.color = withA(0xFFE3C0, a)
        for (i in bkX.indices) {
            val x = fmod(bkX[i] * W - scroll * 0.2f * (0.5f + bkS[i]), W)
            val y = roadY + rh + (H - roadY - rh) * (0.15f + 0.8f * bkY[i])
            cv.drawCircle(x, y, W * (0.012f + 0.02f * bkS[i]), p)
        }
    }

    private fun drawRain(cv: Canvas) {
        val n = ((80 + 520 * wi) * q).toInt().coerceAtMost(800)
        val len0 = H * 0.028f
        var k = 0
        for (i in 0 until n) {
            val fall = H * (0.9f + 0.7f * prs[i])
            val y = fmod(pys[i] * H + lastT * fall, H + len0) - len0
            val x = fmod(pxs[i] * W * 1.3f - lastT * W * 0.10f * (0.6f + prs[i]), W * 1.3f) - W * 0.15f
            val len = len0 * (0.6f + prs[i] * 0.8f)
            rainPts[k++] = x
            rainPts[k++] = y
            rainPts[k++] = x + len * 0.12f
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
            val x = pxs[i] * W + sin(lastT * 0.7f + pys[i] * 30f) * W * 0.025f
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
