package app.cityweather.effects

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import app.cityweather.Gfx.fmod
import app.cityweather.Gfx.lerpC
import app.cityweather.Gfx.withA
import app.cityweather.SceneRenderer
import app.cityweather.weather.Weather
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Effetti meteo disegnati sopra la città: pioviggine, pioggia, temporale,
 * grandine, neve, nebbia, lampi e fuochi d'artificio al tocco.
 *
 * L'inclinazione e la deriva delle precipitazioni combinano il movimento
 * dell'auto con il vento reale ([SceneRenderer.wind]): un vento da ovest
 * raddrizza e ribalta le tracce, uno da est le inclina di più.
 */

/** Disegna la precipitazione corrente e gli eventuali lampi. */
internal fun SceneRenderer.drawPrecipitation(cv: Canvas, thunder: Boolean) {
    when (wx) {
        Weather.DRIZZLE -> {
            drawRainStyle(cv, drizzle = true)
            drawSplashes(cv, 0.35f)
        }
        Weather.RAIN -> {
            drawRainStyle(cv, drizzle = false)
            drawSplashes(cv, 0.7f)
        }
        Weather.THUNDERSTORM -> {
            drawRainStyle(cv, drizzle = false)
            drawSplashes(cv, 1f)
        }
        Weather.HAIL -> {
            drawRainStyle(cv, drizzle = false, amountScale = 0.35f)
            drawHail(cv)
            drawSplashes(cv, 0.8f)
        }
        Weather.SNOW -> drawSnow(cv)
    }
    if (thunder || Weather.isThundery(wx) || (wx == Weather.RAIN && wi > 0.85f)) {
        drawLightning(cv)
    }
}

/** Fattore di raffica: il vento forte non è mai perfettamente costante. */
private fun SceneRenderer.gustFactor(): Float {
    val s = wind.strength
    return 1f + s * (0.20f * sin(lastT * 0.9f) + 0.10f * sin(lastT * 2.7f + 1.3f))
}

private fun SceneRenderer.drawRainStyle(cv: Canvas, drizzle: Boolean, amountScale: Float = 1f) {
    val thunder = wx == Weather.THUNDERSTORM
    val baseCount = when {
        drizzle -> 90f + 300f * wi
        thunder -> 200f + 620f * wi
        else -> 80f + 520f * wi
    }
    val n = (baseCount * amountScale * q).toInt().coerceIn(0, 800)
    if (n <= 0) return
    val len0 = H * when {
        drizzle -> 0.013f
        thunder -> 0.038f
        else -> 0.030f
    }
    // Inclinazione: base storica della scena corretta dal vento reale.
    // Pioviggine e grandine sono più leggere/pesanti e reagiscono in modo diverso.
    val tanA = when {
        drizzle -> wind.precipTan(0.10f, 0.007f)
        thunder -> wind.precipTan(0.34f, 0.014f * gustFactor())
        wx == Weather.HAIL -> wind.precipTan(0.18f, 0.006f)
        else -> wind.precipTan(0.28f, 0.011f * gustFactor())
    }
    var k = 0
    for (i in 0 until n) {
        val fall = H * when {
            drizzle -> 0.26f + 0.24f * prs[i]
            thunder -> 0.78f + 0.55f * prs[i]
            else -> 0.55f + 0.45f * prs[i]
        }
        val y = fmod(pys[i] * H + lastT * fall, H + len0 * 2f) - len0 * 2f
        // La goccia si sposta di tanA per ogni pixel di caduta: resta sulla sua traccia.
        val x = fmod(pxs[i] * W * 1.5f - lastT * fall * tanA, W * 1.5f) - W * 0.25f
        val len = len0 * (0.6f + prs[i] * 0.8f)
        rainPts[k++] = x
        rainPts[k++] = y
        rainPts[k++] = x + len * tanA
        rainPts[k++] = y - len
    }
    p.style = Paint.Style.STROKE
    p.strokeCap = Paint.Cap.ROUND
    p.strokeWidth = max(1.2f, (if (drizzle) 1.3f else 2.0f) * dens)
    val alpha = when {
        drizzle -> 0.34f
        thunder -> 0.62f
        else -> 0.55f
    }
    p.color = withA(lerpC(0xBFD0F0, 0x8090B0, night * 0.5f), alpha)
    cv.drawLines(rainPts, 0, k, p)
    p.style = Paint.Style.FILL
}

/** Schizzi e cerchi sull'asfalto quando piove. */
private fun SceneRenderer.drawSplashes(cv: Canvas, strength: Float) {
    val n = ((14 + 34 * wi) * q).toInt()
    if (n <= 0) return
    p.style = Paint.Style.STROKE
    p.strokeWidth = max(1f, 1.4f * dens)
    for (i in 0 until n) {
        val phase = fmod(lastT * (1.4f + wi * 1.6f) + pys[i] * 7.31f, 1f)
        val x = fmod(pxs[i] * W * 1.2f - scroll, W * 1.2f) - W * 0.1f
        val y = asphY + rh * (0.18f + 0.72f * prs[i])
        val rx = W * (0.004f + 0.013f * phase)
        val ry = rx * 0.28f
        p.color = withA(0xDDE8FF, (1f - phase) * 0.30f * strength * (0.35f + 0.65f * wi))
        rf.set(x - rx, y - ry, x + rx, y + ry)
        cv.drawOval(rf, p)
    }
    p.style = Paint.Style.FILL
}

private fun SceneRenderer.drawSnow(cv: Canvas) {
    val n = ((60 + 360 * wi) * q).toInt().coerceAtMost(800)
    var ka = 0
    var kb = 0
    val swayAmp = W * (0.008f + 0.028f * wind.strength)
    val swayFreq = 0.7f + 1.7f * wind.strength
    // Un vento da nord spinge i fiocchi verso il basso, uno da sud li rallenta.
    val fallScale = (1f + wind.screenYKmh / 220f).coerceIn(0.65f, 1.45f)
    for (i in 0 until n) {
        val fall = H * (0.05f + 0.06f * prs[i]) * fallScale
        val y = fmod(pys[i] * H + lastT * fall, H)
        val sway = sin(lastT * swayFreq + pys[i] * 30f) * swayAmp
        // windPos accumula sia il movimento dell'auto sia la deriva del vento reale.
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

/** Chicchi di grandine: cadono veloci, rimbalzano sull'asfalto e schizzano. */
private fun SceneRenderer.drawHail(cv: Canvas) {
    val n = ((45 + 280 * wi) * q).toInt().coerceAtMost(420)
    if (n <= 0) return
    val ground = asphY + rh * 0.72f
    val cycle = ground + H * 0.045f
    val tanA = wind.precipTan(0.16f, 0.005f)
    p.style = Paint.Style.FILL
    for (i in 0 until n) {
        val fall = H * (0.85f + 0.60f * prs[i])
        val rawY = fmod(pys[i] * cycle + lastT * fall, cycle)
        var x = fmod(pxs[i] * W * 1.5f - lastT * fall * tanA, W * 1.5f) - W * 0.25f
        var y = rawY
        var bounce = 0f
        if (rawY > ground) {
            bounce = ((rawY - ground) / (H * 0.045f)).coerceIn(0f, 1f)
            y = ground - sin(bounce * PI.toFloat()) * H * 0.014f * (0.45f + prs[i])
            x += bounce * W * 0.012f * (if (prs[i] > 0.5f) 1f else -1f)
        }
        val r = (1.8f + 3.0f * prs[i]) * dens
        p.color = withA(0xF4F8FF, 0.92f)
        cv.drawCircle(x, y, r, p)
        p.color = withA(0xB9CBE8, 0.55f)
        cv.drawCircle(x + r * 0.35f, y + r * 0.35f, r * 0.55f, p)
        if (bounce in 0.02f..0.35f) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = max(1f, 1.3f * dens)
            p.color = withA(0xEAF2FF, (0.35f - bounce) * 1.4f * wi)
            val rx = W * (0.006f + 0.016f * bounce)
            rf.set(x - rx, ground - rx * 0.22f, x + rx, ground + rx * 0.22f)
            cv.drawOval(rf, p)
            p.style = Paint.Style.FILL
        }
    }
}

/**
 * Banchi di nebbia che derivano con il vento. [foreground] disegna veli più
 * leggeri davanti a strada e auto; altrimenti la nebbia sta dietro la strada
 * e nasconde skyline, mare e monumenti.
 */
internal fun SceneRenderer.drawFog(cv: Canvas, foreground: Boolean) {
    if (wx != Weather.FOG) return
    val fogCol = lerpC(lerpC(0x848AA3, 0xD9DEE8, light), bot, 0.30f)
    val bands = if (foreground) 3 else 7
    val baseAlpha = (0.10f + 0.24f * wi) * if (foreground) 0.45f else 1f
    p.style = Paint.Style.FILL
    for (band in 0 until bands) {
        val k = band / max(1, bands - 1).toFloat()
        val cy = if (foreground) {
            roadY + (H - roadY) * (0.10f + 0.55f * k)
        } else {
            baseY * (0.34f + 0.62f * k)
        }
        val bandH = H * (0.045f + 0.035f * ((band * 37 % 5) / 4f))
        val drift = fogPos * (0.25f + 0.16f * band) + band * W * 0.43f
        val cx = fmod(drift, W * 1.8f) - W * 0.4f
        val alpha = baseAlpha * (0.55f + 0.45f * k)
        for (copy in 0..1) {
            val x = cx + copy * W * 1.8f
            if (x < -W * 0.8f || x > W * 1.8f) continue
            cv.save()
            cv.translate(x, cy)
            cv.scale(1f, bandH / (W * 0.62f))
            p.color = app.cityweather.Gfx.OPAQUE
            p.shader = android.graphics.RadialGradient(
                0f, 0f, W * 0.62f,
                withA(fogCol, alpha), withA(fogCol, 0f),
                android.graphics.Shader.TileMode.CLAMP
            )
            cv.drawCircle(0f, 0f, W * 0.62f, p)
            cv.restore()
        }
    }
    p.shader = null
    // Velo uniforme vicino all'orizzonte: è quello che "mangia" i palazzi lontani.
    if (!foreground) {
        p.color = app.cityweather.Gfx.OPAQUE
        p.shader = android.graphics.LinearGradient(
            0f, baseY * 0.45f, 0f, baseY + H * 0.03f,
            withA(fogCol, 0.05f + 0.18f * wi),
            withA(fogCol, 0.22f + 0.42f * wi),
            android.graphics.Shader.TileMode.CLAMP
        )
        cv.drawRect(0f, baseY * 0.45f, W, baseY + H * 0.03f, p)
        p.shader = null
    }
}

private fun SceneRenderer.drawLightning(cv: Canvas) {
    val cycle = when (wx) {
        Weather.THUNDERSTORM -> 4.6f
        Weather.HAIL -> 5.8f
        else -> 7.3f
    }
    val cycleIndex = (lastT / cycle).toInt()
    val ph = fmod(lastT, cycle)
    if (ph >= 0.22f) return
    var a = (0.22f - ph) / 0.22f * if (wx == Weather.THUNDERSTORM) 0.62f else 0.50f
    if (ph > 0.09f && ph < 0.13f) a *= 0.30f // doppio lampo
    p.style = Paint.Style.FILL
    p.color = withA(0xDDE6FF, a)
    cv.drawRect(0f, 0f, W, H, p)

    // Ogni tanto si vede anche la saetta, non solo il bagliore.
    if (ph < 0.14f && hash(cycleIndex, 41, 7) % 3 != 0) {
        val h = hash(cycleIndex, 13, 29)
        var x = W * (0.15f + 0.70f * ((h % 1000) / 1000f))
        var y = baseY * 0.10f
        val boltAlpha = a * 1.5f
        for (pass in 0..1) {
            p.style = Paint.Style.STROKE
            p.strokeCap = Paint.Cap.ROUND
            p.strokeJoin = Paint.Join.ROUND
            p.strokeWidth = (if (pass == 0) 7f else 2.6f) * dens
            p.color = withA(if (pass == 0) 0x9FB8FF else 0xFFFFFF, boltAlpha * if (pass == 0) 0.35f else 0.95f)
            path.reset()
            path.moveTo(x, y)
            var bx = x
            var by = y
            for (seg in 1..6) {
                val sh = hash(cycleIndex, seg, 53)
                bx += W * (((sh % 100) / 100f) - 0.5f) * 0.055f
                by += baseY * 0.075f
                path.lineTo(bx, by)
            }
            cv.drawPath(path, p)
        }
        p.style = Paint.Style.FILL
    }
}

/** Fuochi d'artificio: al tocco e, nelle ricorrenze, automatici. */
internal fun SceneRenderer.drawBursts(cv: Canvas) {
    if (bursts.isEmpty()) return
    p.style = Paint.Style.STROKE
    p.strokeCap = Paint.Cap.ROUND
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
        p.strokeWidth = 5f * dens * min(1.6f, b.scale)
        for (ring in 0 until 2) {
            hsv[0] = (b.hue + ring * 60f) % 360f
            hsv[1] = 0.7f
            hsv[2] = 1f
            p.color = withA(Color.HSVToColor(hsv), a)
            val rs = if (ring == 0) 1f else 0.6f
            for (j in 0 until 32) {
                val ang = j * (2f * SceneRenderer.PIF / 32f) + (j % 3) * 0.05f
                val sp = W * 0.28f * rs * b.scale * (0.75f + (j % 4) * 0.08f)
                val px = b.x + cos(ang) * sp * ease
                val py = b.y + sin(ang) * sp * ease + W * 0.10f * age * age
                cv.drawPoint(px, py, p)
            }
        }
        i--
    }
    p.style = Paint.Style.FILL
}
