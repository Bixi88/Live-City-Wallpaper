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
import app.cityweather.Gfx.withA
import kotlin.math.cos
import kotlin.math.max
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
    }

    private class Rs(val hour: Float, val weather: Int, val intensity: Float, val thunder: Boolean)
    private class Bld(val x: Float, val w: Float, val h: Float, val tier: Int)
    private class Burst(val x: Float, val y: Float, val t0: Float, val hue: Float)

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rf = RectF()
    private val back = ArrayList<Bld>()
    private val front = ArrayList<Bld>()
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
    private val rainPts = FloatArray(800 * 4)
    private val snowA = FloatArray(800 * 2)
    private val snowB = FloatArray(800 * 2)
    private val bursts = ArrayList<Burst>()
    private val hsv = FloatArray(3)

    // stato del frame corrente
    private var lastT = 0f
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
    private var q = 1f
    private var mood = 0
    private var top = 0
    private var bot = 0
    private var backCol = 0
    private var wx = 0
    private var wi = 0f

    init {
        val rnd = java.util.Random(11)
        var x = -0.12f
        while (x < 1.15f) {
            val w = 0.05f + rnd.nextFloat() * 0.06f
            back.add(Bld(x, w, 0.10f + rnd.nextFloat() * 0.22f, rnd.nextInt(3)))
            x += w * 0.75f
        }
        x = -0.1f
        while (x < 1.15f) {
            val w = 0.05f + rnd.nextFloat() * 0.07f
            front.add(Bld(x, w, 0.06f + rnd.nextFloat() * 0.20f, rnd.nextInt(3)))
            x += w + rnd.nextFloat() * 0.012f
        }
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
    }

    fun burst(x: Float, y: Float) {
        bursts.add(Burst(x, y, lastT, (x * 7f + y * 3f + lastT * 40f) % 360f))
        if (bursts.size > 8) bursts.removeAt(0)
    }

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

    fun draw(cv: Canvas, w: Int, h: Int, t: Float, cfg: Config, xOffset: Float) {
        lastT = t
        W = w.toFloat(); H = h.toFloat(); dens = W / 1080f; xOff = xOffset
        p.reset()
        p.isAntiAlias = true
        val r = resolve(cfg)
        wx = r.weather; wi = r.intensity
        mood = cfg.mood.coerceIn(0, 3)
        q = when (cfg.quality) { 0 -> 1f; 1 -> 0.7f; else -> 0.4f }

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
        drawBack(cv)
        drawHaze(cv)
        drawTrain(cv)
        drawFront(cv, cfg.quality < 2)
        drawRoad(cv)
        drawCars(cv, cfg)
        if (wx == Weather.RAIN) drawRain(cv)
        if (wx == Weather.SNOW) drawSnow(cv)
        if (r.thunder || (wx == Weather.RAIN && wi > 0.85f)) drawLightning(cv)
        drawBursts(cv)
    }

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
            cv.drawCircle(starX[i] * W, starY[i] * baseY * 0.85f, (0.8f + starS[i] * 1.4f) * dens, p)
        }
    }

    private fun drawBodies(cv: Canvas, s: Float) {
        // sole
        val pr = (s - 6f) / 12f
        if (pr > -0.04f && pr < 1.04f) {
            val x = W * (0.12f + 0.76f * pr) - xOff * W * 0.02f
            val y = baseY * 0.9f - sin(pr.coerceIn(0f, 1f) * PIF) * baseY * 0.66f
            val a = 1f - cover * 0.85f
            val col = lerpC(0xFFB070, 0xFFF4D0, tw2)
            p.shader = RadialGradient(x, y, W * 0.22f, withA(col, 0.5f * a), withA(col, 0f), Shader.TileMode.CLAMP)
            cv.drawCircle(x, y, W * 0.22f, p)
            p.shader = null
            p.color = withA(col, a)
            cv.drawCircle(x, y, W * 0.045f, p)
        }
        // luna
        val mp = (fmod(s + 12f, 24f) - 6f) / 12f
        if (mp in 0f..1f) {
            val x = W * (0.12f + 0.76f * mp) - xOff * W * 0.02f
            val y = baseY * 0.9f - sin(mp * PIF) * baseY * 0.66f
            val edge = (minOf(mp, 1f - mp) * 8f).coerceIn(0f, 1f)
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
            val x = fmod(cloudX[i] * span + lastT * cloudV[i] * W * 0.012f - xOff * W * 0.05f, span) - W * 0.25f
            val y = baseY * (0.10f + cloudY[i] * 0.42f)
            val r = W * (0.05f + cloudS[i] * 0.05f)
            cv.drawCircle(x, y, r, p)
            cv.drawCircle(x + r * 0.9f, y - r * 0.3f, r * 0.8f, p)
            cv.drawCircle(x - r * 0.9f, y + r * 0.05f, r * 0.7f, p)
            cv.drawCircle(x + r * 1.7f, y + r * 0.1f, r * 0.6f, p)
            cv.drawCircle(x - r * 1.6f, y + r * 0.2f, r * 0.55f, p)
        }
    }

    private fun drawBack(cv: Canvas) {
        var c = lerpC(0x8C93B0, 0x1A1B33, night)
        c = lerpC(c, bot, 0.32f)
        c = lerpC(c, TINT[mood], 0.10f)
        c = lerpC(c, gray(c), cover * 0.3f)
        backCol = c
        p.style = Paint.Style.FILL
        p.color = c
        for (i in 0 until back.size) {
            val b = back[i]
            val bx = b.x * W - xOff * W * 0.03f
            val bw = b.w * W
            val bh = b.h * H
            cv.drawRect(bx, baseY - bh, bx + bw, baseY, p)
            if (b.tier == 1) cv.drawRect(bx + bw * 0.2f, baseY - bh - H * 0.012f, bx + bw * 0.8f, baseY - bh, p)
            else if (b.tier == 2) cv.drawRect(bx + bw * 0.45f, baseY - bh - H * 0.03f, bx + bw * 0.55f, baseY - bh, p)
        }
        // torre
        val cx = W * 0.56f - xOff * W * 0.05f
        val th = H * 0.52f
        val tw = W * 0.08f
        p.color = lerpC(c, 0x000000, 0.10f)
        path.reset()
        path.moveTo(cx - tw * 0.5f, baseY)
        path.lineTo(cx - tw * 0.42f, baseY - th * 0.22f)
        path.lineTo(cx - tw * 0.30f, baseY - th * 0.22f)
        path.lineTo(cx - tw * 0.27f, baseY - th * 0.45f)
        path.lineTo(cx - tw * 0.17f, baseY - th * 0.45f)
        path.lineTo(cx - tw * 0.14f, baseY - th * 0.72f)
        path.lineTo(cx - tw * 0.07f, baseY - th * 0.72f)
        path.lineTo(cx - tw * 0.03f, baseY - th * 0.90f)
        path.lineTo(cx - tw * 0.008f, baseY - th)
        path.lineTo(cx + tw * 0.008f, baseY - th)
        path.lineTo(cx + tw * 0.03f, baseY - th * 0.90f)
        path.lineTo(cx + tw * 0.07f, baseY - th * 0.72f)
        path.lineTo(cx + tw * 0.14f, baseY - th * 0.72f)
        path.lineTo(cx + tw * 0.17f, baseY - th * 0.45f)
        path.lineTo(cx + tw * 0.27f, baseY - th * 0.45f)
        path.lineTo(cx + tw * 0.30f, baseY - th * 0.22f)
        path.lineTo(cx + tw * 0.42f, baseY - th * 0.22f)
        path.lineTo(cx + tw * 0.5f, baseY)
        path.close()
        cv.drawPath(path, p)
        if (night > 0.2f) {
            p.color = withA(0xFF3B30, night * (0.5f + 0.5f * sin(lastT * 3f)))
            cv.drawCircle(cx, baseY - th, 4f * dens, p)
        }
    }

    private fun drawHaze(cv: Canvas) {
        p.shader = LinearGradient(
            0f, baseY - H * 0.25f, 0f, baseY,
            withA(bot, 0f), withA(bot, 0.30f + 0.3f * cover), Shader.TileMode.CLAMP
        )
        cv.drawRect(0f, baseY - H * 0.25f, W, baseY, p)
        p.shader = null
    }

    private fun drawTrain(cv: Canvas) {
        val ry = baseY - H * 0.05f
        p.color = withA(lerpC(0x555A75, 0x20233A, night), 0.9f)
        cv.drawRect(0f, ry, W, ry + H * 0.003f, p)
        val cyc = 50f
        val dur = 14f
        val ph = fmod(lastT + 12f, cyc)
        if (ph < dur) {
            val len = W * 0.8f
            val x = -len + (ph / dur) * (W + len)
            val segs = 5
            val sw = len / segs
            for (i in 0 until segs) {
                val sx = x + i * sw
                p.color = op(lerpC(0xDADDE8, 0x3A3F55, night * 0.7f))
                rf.set(sx + sw * 0.03f, ry - H * 0.014f, sx + sw * 0.97f, ry)
                cv.drawRoundRect(rf, 6f * dens, 6f * dens, p)
                p.color = op(lerpC(0x7C8AAE, 0xFFE7A0, night))
                rf.set(sx + sw * 0.1f, ry - H * 0.011f, sx + sw * 0.9f, ry - H * 0.007f)
                cv.drawRect(rf, p)
            }
        }
    }

    private fun hash(a: Int, b: Int, c: Int): Int {
        var h = a * 73856093 xor b * 19349663 xor c * 83492791
        h = h xor (h ushr 13)
        return h and 0x7fffffff
    }

    private fun drawFront(cv: Canvas, windows: Boolean) {
        var c = lerpC(0x4E5270, 0x0D0E1C, night)
        c = lerpC(c, bot, 0.10f)
        c = lerpC(c, TINT[mood], 0.10f)
        val winOn = windows && night > 0.12f
        val ch = H * 0.0125f
        for (i in 0 until front.size) {
            val b = front[i]
            val bx = b.x * W - xOff * W * 0.08f
            val bw = b.w * W
            val bh = b.h * H
            p.color = c
            cv.drawRect(bx, baseY - bh, bx + bw, baseY, p)
            if (b.tier == 1) cv.drawRect(bx + bw * 0.15f, baseY - bh - H * 0.01f, bx + bw * 0.85f, baseY - bh, p)
            else if (b.tier == 2) cv.drawRect(bx + bw * 0.48f, baseY - bh - H * 0.025f, bx + bw * 0.52f, baseY - bh, p)
            if (winOn) {
                val cols = max(2, (bw / (W * 0.024f)).toInt())
                val rows = (bh / ch).toInt() - 1
                val cw = bw / cols
                p.color = withA(WIN[mood], night * 0.9f)
                for (rv in 1..rows) {
                    for (cc in 0 until cols) {
                        if (hash(i, rv, cc) % 100 < 42) {
                            val wx0 = bx + cc * cw + cw * 0.25f
                            val wy0 = baseY - bh + rv * ch + ch * 0.2f
                            cv.drawRect(wx0, wy0, wx0 + cw * 0.5f, wy0 + ch * 0.5f, p)
                        }
                    }
                }
            }
        }
    }

    private fun drawRoad(cv: Canvas) {
        p.style = Paint.Style.FILL
        p.shader = null
        p.color = op(lerpC(0x2E3040, 0x0A0B12, night))
        cv.drawRect(0f, roadY, W, H, p)
        p.color = op(lerpC(0x4A4D5C, 0x15161F, night))
        cv.drawRect(0f, roadY, W, roadY + rh, p)
        p.color = op(lerpC(0x9A9FB5, 0x2B2D40, night))
        cv.drawRect(0f, roadY - H * 0.007f, W, roadY + H * 0.003f, p)
        // tratteggio corsia
        p.color = withA(0xFFFFFF, 0.55f - 0.3f * night)
        val dw = W * 0.05f
        var x = 0f
        while (x < W) {
            cv.drawRect(x, roadY + rh * 0.48f, x + dw, roadY + rh * 0.48f + H * 0.0025f, p)
            x += dw * 2f
        }
        p.color = op(lerpC(0x7A7F95, 0x23253A, night))
        cv.drawRect(0f, roadY + rh, W, roadY + rh + H * 0.006f, p)
        // lampioni
        for (i in 0 until 5) {
            val lx = W * (i + 0.5f) / 5f
            val ty = roadY - H * 0.045f
            p.color = op(lerpC(0x6B7088, 0x1A1C2A, night))
            cv.drawRect(lx - 2f * dens, ty, lx + 2f * dens, roadY, p)
            cv.drawRect(lx, ty, lx + W * 0.025f, ty + 3f * dens, p)
            if (night > 0.05f) {
                val gx = lx + W * 0.025f
                val gy = ty + 4f * dens
                p.color = withA(0xFFE3A0, 0.10f * night)
                cv.drawCircle(gx, gy, W * 0.06f, p)
                p.color = withA(0xFFE3A0, 0.20f * night)
                cv.drawCircle(gx, gy, W * 0.03f, p)
                p.color = withA(0xFFF6D0, night)
                cv.drawCircle(gx, gy, 4f * dens, p)
            }
        }
        if (wx == Weather.RAIN) {
            p.color = withA(0xBFD0FF, 0.10f * wi)
            cv.drawRect(0f, roadY, W, roadY + rh, p)
        }
        if (wx == Weather.SNOW) {
            p.color = withA(0xFFFFFF, 0.5f * wi * (1f - night * 0.5f))
            cv.drawRect(0f, roadY + rh, W, H, p)
            p.color = withA(0xFFFFFF, 0.8f * wi)
            cv.drawRect(0f, roadY - H * 0.009f, W, roadY - H * 0.006f, p)
        }
    }

    private fun drawCars(cv: Canvas, cfg: Config) {
        val spd = when (cfg.driving) { 1 -> 0.55f; 2 -> 1.9f; else -> 1f }
        // auto in corsia opposta (usa la coupé nera)
        val u2 = W * 0.16f
        val span2 = W + u2 * 2.4f
        val cx2 = W + u2 * 1.2f - fmod(lastT * W * 0.075f * spd + W * 0.35f, span2)
        cv.save()
        cv.translate(cx2, roadY + rh * 0.55f)
        cv.scale(-1f, 1f)
        Cars.draw(cv, p, path, 1, u2, op(0x1A1A20), night, lastT)
        cv.restore()
        // auto scelta
        val u = W * 0.20f
        val span = W + u * 2.4f
        val cx = fmod(lastT * W * 0.12f * spd, span) - u * 1.2f
        val colorRgb = if (cfg.carColor in 1..9) Cars.COLORS[cfg.carColor - 1] else Cars.AUTO[cfg.car]
        cv.save()
        cv.translate(cx, roadY + rh * 0.95f)
        Cars.draw(cv, p, path, cfg.car, u, op(colorRgb), night, lastT)
        cv.restore()
        p.style = Paint.Style.FILL
        p.shader = null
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
