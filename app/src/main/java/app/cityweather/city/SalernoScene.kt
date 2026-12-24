package app.cityweather.city

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import app.cityweather.Config
import app.cityweather.Gfx
import app.cityweather.Gfx.OPAQUE
import app.cityweather.Gfx.fmod
import app.cityweather.Gfx.gray
import app.cityweather.Gfx.lerpC
import app.cityweather.Gfx.op
import app.cityweather.Gfx.shade
import app.cityweather.Gfx.withA
import app.cityweather.PalmArt
import app.cityweather.SceneRenderer
import app.cityweather.SceneRenderer.Companion.PIF
import app.cityweather.SceneRenderer.Companion.TINT
import app.cityweather.SceneRenderer.Companion.WARM
import app.cityweather.weather.Weather
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Scena di Salerno: lungomare, mare, molo, monumenti e Luci d'Artista.
 *
 * È separata dal renderer principale come funzioni di estensione su
 * [SceneRenderer]: lo stato del frame (dimensioni, luce, scroll, vento)
 * resta condiviso, ma tutto il disegno specifico della città vive qui.
 * Una nuova città segue lo stesso schema in un proprio file.
 */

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

/** Intensità delle Luci d'Artista: spente di giorno, accese solo quando è davvero notte. */
internal fun SceneRenderer.luciA(): Float = ((night - 0.3f) / 0.5f).coerceIn(0f, 1f)

private fun SceneRenderer.salPh(worldX: Float): Float = fmod(worldX, SAL_L * W) / (SAL_L * W)

/** true se la coordinata di mondo cade nei tratti con la città (piazza, centro, Duomo). */
internal fun SceneRenderer.salInCity(worldX: Float): Boolean {
    val ph = salPh(worldX)
    return ph >= P1A && ph <= P3B
}

/** true nel centro dove le Luci d'Artista sono più ricche (tende luminose, globi, dischi). */
internal fun SceneRenderer.salInLuci(worldX: Float): Boolean {
    val ph = salPh(worldX)
    return ph >= P2A - 0.02f && ph <= P2B + 0.02f
}

internal fun SceneRenderer.drawSalerno(cv: Canvas, cfg: Config) {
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

// buffer riusati: nessuna allocazione nel disegno
private val snowX = FloatArray(48)
private val snowY = FloatArray(48)
private val snowD = FloatArray(48)
private val XMAS_COLS = intArrayOf(0xFF4A3D, 0xFFD24A, 0x4CE07A, 0x55B8FF)

// aloni sfumati creati una volta sola (raggio 1, poi scalati)
private val XMAS_GLOW: Array<Shader> by lazy {
    Array<Shader>(4) { RadialGradient(0f, 0f, 1f, withA(XMAS_COLS[it], 0.60f), withA(XMAS_COLS[it], 0f), Shader.TileMode.CLAMP) }
}

/** Lampadina natalizia: alone sfumato e nucleo piccolo, lampeggio lento. */
private fun SceneRenderer.bulb(cv: Canvas, x: Float, y: Float, i: Int) {
    val r = 11f * dens
    if (x < -r || x > W + r) return
    val c = i and 3
    val a = (0.35f + 0.65f * night) * (0.75f + 0.25f * sin(lastT * 2.2f + i * 1.7f))
    p.style = Paint.Style.FILL
    p.xfermode = Gfx.ADD
    p.color = withA(0xFFFFFF, a)
    p.shader = XMAS_GLOW[c]
    cv.save()
    cv.translate(x, y)
    cv.scale(r, r)
    cv.drawCircle(0f, 0f, 1f, p)
    cv.restore()
    p.shader = null
    p.xfermode = null
    p.color = withA(XMAS_COLS[c], 0.95f)
    cv.drawRect(x - 2f * dens, y - 2f * dens, x + 2f * dens, y + 2f * dens, p)
}

/** Abete innevato con lucine e punta dorata. */
private fun SceneRenderer.pine(cv: Canvas, x: Float, y: Float, h: Float, i: Int) {
    p.style = Paint.Style.FILL
    for (k in 0..2) {
        val top = y - h + k * h * 0.25f
        val half = h * (0.18f + 0.08f * k)
        val low = top + h * 0.45f
        path.reset()
        path.moveTo(x, top); path.lineTo(x + half, low); path.lineTo(x - half, low); path.close()
        p.color = op(layerCol(0x2F6B47, 0x10261F, 0.16f))
        cv.drawPath(path, p)
        path.reset()
        path.moveTo(x, top); path.lineTo(x + half * 0.45f, top + h * 0.20f)
        path.lineTo(x, top + h * 0.16f); path.lineTo(x - half * 0.45f, top + h * 0.20f); path.close()
        p.color = op(layerCol(0xF4F7FF, 0x8593BC, 0.10f))
        cv.drawPath(path, p)
    }
    bulb(cv, x - h * 0.12f, y - h * 0.30f, i)
    bulb(cv, x + h * 0.14f, y - h * 0.18f, i + 1)
    bulb(cv, x, y - h, 1)
}

private fun SceneRenderer.drawMountains(cv: Canvas, yHor: Float) {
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
        var np = 0
        while (sx <= W + step) {
            val x = sx + scroll * f
            val a = tw * x / lm
            var v = 0.55f + 0.25f * sin(a + ph) + 0.14f * sin(3f * a + ph * 2.1f) + 0.07f * sin(7f * a + ph * 3.3f)
            var dx = fmod(x - peakX + lm * 0.5f, lm) - lm * 0.5f
            if (dx < 0f) dx = -dx
            val pk = (1f - dx / (W * 0.20f)).coerceAtLeast(0f)
            v = v * 0.75f + 0.55f * pk * pk
            val y = yHor - bs - amp * v
            path.lineTo(sx, y)
            val deep = (v - 0.46f).coerceAtLeast(0f)
            snowX[np] = sx
            snowY[np] = y
            snowD[np] = amp * deep * (0.62f + 0.22f * sin(x / W * 38f))
            np++
            sx += step
        }
        path.lineTo(W + step, yHor + 2f)
        path.close()
        cv.drawPath(path, p)
        if (theme.isChristmas) {
            path.reset()
            path.moveTo(snowX[0], snowY[0])
            for (i in 1 until np) path.lineTo(snowX[i], snowY[i])
            for (i in np - 1 downTo 0) path.lineTo(snowX[i], snowY[i] + snowD[i])
            path.close()
            p.color = op(layerCol(0xF4F7FF, 0x6F7FA8, if (layer == 0) 0.45f else 0.28f))
            cv.drawPath(path, p)
        }
    }
}

private fun SceneRenderer.drawSea(cv: Canvas, yHor: Float) {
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
            val x = fmod(fxr * W * 1.4f - scroll * 0.03f * (0.3f + fyr) + seaPos * (0.3f + fyr), W * 1.4f) - W * 0.2f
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
private fun SceneRenderer.drawCruise(cv: Canvas, yHor: Float) {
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
private fun SceneRenderer.jetSeg(cv: Canvas, y0: Float, f: Float, loop: Float, pa: Float, pb: Float, seed: Int) {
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

private fun SceneRenderer.drawJetty(cv: Canvas, yHor: Float) {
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
private fun SceneRenderer.drawBoats(cv: Canvas, yHor: Float) {
    val f = 0.22f
    val loop = SAL_L * f * W
    p.style = Paint.Style.FILL
    p.shader = null
    for (ii in 0 until 34) {
        val pass = ii / 17
        val i = ii % 17
        val h = hash(i, 31, 2)
        val marina = i >= 9
        val a: Float
        val b: Float
        val n: Int
        val j: Int
        if (i < 6) { a = 0.01f; b = S1B - 0.01f; n = 6; j = i }
        else if (i < 9) { a = S3A + 0.005f; b = 0.995f; n = 3; j = i - 6 }
        else { a = MARA + 0.005f; b = MARB - 0.005f; n = 8; j = i - 9 }
        val row = j % 2
        if (row != pass) continue
        val u = (j + 0.2f + 0.6f * ((h % 100) / 100f)) / n
        val xl = loop * (a + (b - a) * u)
        val yf = (if (row == 0) 0.30f else 0.72f) + 0.16f * (((h shr 7) % 100) / 100f)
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
private fun SceneRenderer.hillY(yHor: Float, t: Float): Float {
    val s = sin(t * PIF).coerceAtLeast(0f)
    val v = powf(s, 0.62f)
    return yHor - H * 0.26f * v
}

/** Montagna di Salerno con il Castello di Arechi in cima (illuminato di notte), boschi e case sui pendii. */
private fun SceneRenderer.drawHill(cv: Canvas, yHor: Float) {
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
    val xmas = theme.isChristmas
    if (xmas) {
        path.reset()
        path.moveTo(sa + wd * 0.16f, hillY(yHor, 0.16f))
        for (i in 1..34) { val t = 0.16f + 0.02f * i; path.lineTo(sa + wd * t, hillY(yHor, t)) }
        for (i in 34 downTo 0) {
            val t = 0.16f + 0.02f * i
            val d = H * 0.06f * sin(i / 34f * PIF).coerceAtLeast(0f) * (if (i % 3 == 0) 1f else 0.6f)
            path.lineTo(sa + wd * t, hillY(yHor, t) + d)
        }
        path.close()
        p.color = op(layerCol(0xF4F7FF, 0x6F7FA8, 0.22f))
        cv.drawPath(path, p)
    }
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
        if (xmas && j % 3 == 0) {
            pine(cv, x, y, H * 0.022f, j)
            p.color = op(layerCol(0x426E3C, 0x0E1A26, 0.22f))
        } else cv.drawCircle(x, y, W * (0.008f + 0.007f * (((h shr 17) % 100) / 100f)), p)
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
        if (xmas) {
            p.color = op(layerCol(0xF4F7FF, 0x8593BC, 0.20f))
            cv.drawRect(x - hw * 0.1f, y - hw * 0.95f, x + hw * 1.1f, y - hw * 0.7f, p)
        }
    }
    // Castello di Arechi, al centro della cima
    val cx = sa + wd * 0.5f
    if (cx < -W * 0.3f || cx > W * 1.3f) return
    val yb = hillY(yHor, 0.5f) + H * 0.003f
    val stone = lerpC(layerCol(0xCDBB9C, 0x2A2E48, 0.18f), 0xF4D26A, night * 0.92f)
    val stone2 = shade(stone, 0.84f)
    val cw = W * 0.13f
    // base di roccia
    p.color = op(shade(stone, 0.72f))
    cv.drawRect(cx - cw * 0.55f, yb, cx + cw * 0.55f, yb + H * 0.026f, p)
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
    // finestre e feritoie: visibili di giorno e di notte (il castello è tutto illuminato, le finestre restano scure)
    p.color = op(shade(stone, 0.40f))
    for (q in 0 until 3) {
        val wx = cx - W * 0.026f + q * W * 0.011f
        cv.drawRect(wx, yb - H * 0.041f, wx + 3.2f * dens, yb - H * 0.033f, p)
        rf.set(wx, yb - H * 0.0445f, wx + 3.2f * dens, yb - H * 0.0385f)
        cv.drawOval(rf, p)
    }
    for (q in 0 until 5) {
        val wx = cx - cw * 0.42f + q * cw * 0.20f
        cv.drawRect(wx, yb - H * 0.0135f, wx + 3f * dens, yb - H * 0.0055f, p)
    }
    cv.drawRect(rtx + tws * 0.42f, yb - H * 0.030f, rtx + tws * 0.58f, yb - H * 0.016f, p)
    cv.drawRect(cx + cw * 0.5f - tws * 0.35f, yb - H * 0.026f, cx + cw * 0.5f - tws * 0.18f, yb - H * 0.014f, p)
    if (xmas) {
        p.color = op(layerCol(0xF4F7FF, 0x9AA8D0, 0.08f))
        cv.drawRect(rtx - dens, yb - H * 0.047f, rtx + tws + dens, yb - H * 0.042f, p)
        cv.drawRect(cx - W * 0.032f, yb - H * 0.056f, cx + W * 0.010f, yb - H * 0.053f, p)
        cv.drawRect(cx + cw * 0.5f - tws * 0.8f, yb - H * 0.037f, cx + cw * 0.5f + tws * 0.4f, yb - H * 0.034f, p)
        // festoni di lucine sulle mura
        for (i in 0..16) {
            val t = i / 16f
            bulb(cv, cx - cw * 0.5f + cw * t, yb - H * 0.017f + H * 0.006f * abs(sin(t * PIF * 4f)), i)
        }
        // albero illuminato sul mastio
        pine(cv, cx - W * 0.011f, yb - H * 0.054f, H * 0.030f, 2)
    }
}

/** Ruota panoramica sul lungomare, dietro al Crescent. */
private fun SceneRenderer.drawSalFerris(cv: Canvas) {
    val f = 0.12f
    val loop = SAL_L * f * W
    val r = W * 0.20f
    val sx = fmod(0.273f * loop - scroll * f + W * 1.3f, loop) - W * 1.3f
    if (sx < -r * 1.4f || sx > W + r * 1.4f) return
    drawFerris(cv, sx, r)
    if (theme.isChristmas) {
        val cy = baseY - r * 1.54f
        p.shader = null
        p.xfermode = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 4f * dens
        p.color = op(layerCol(0xF4F7FF, 0x8593BC, 0.10f))
        rf.set(sx - r, cy - r - 3f * dens, sx + r, cy + r - 3f * dens)
        cv.drawArc(rf, 225f, 90f, false, p)
        for (i in 0 until 32) {
            val a = i / 32f * 2f * PIF + lastT * 0.035f
            bulb(cv, sx + r * cos(a), cy + r * sin(a), i)
        }
        bulb(cv, sx, cy, 1)
    }
}

private fun SceneRenderer.coastH(t: Float): Float {
    val u = (t / 0.9f).coerceIn(0f, 1f)
    return 0.28f * powf(sin(u * PIF).coerceAtLeast(0f), 0.6f)
}

/** Costiera: scogliera con case a terrazze, chiesa con cupola maiolicata e viadotto ad archi sul mare. */
private fun SceneRenderer.drawCoast(cv: Canvas) {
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
    val xmas = theme.isChristmas
    val snow = op(layerCol(0xF4F7FF, 0x8593BC, 0.16f))
    if (xmas) {
        path.reset()
        path.moveTo(sa, sea0 - H * coastH(0f))
        for (i in 1..n) { val t = i / n.toFloat(); path.lineTo(sa + wd * t, sea0 - H * coastH(t)) }
        for (i in n downTo 0) {
            val t = i / n.toFloat()
            path.lineTo(sa + wd * t, sea0 - H * coastH(t) * (if (i % 2 == 0) 0.84f else 0.91f))
        }
        path.close()
        p.color = snow
        cv.drawPath(path, p)
        for (j in 0 until 7) {
            val t = 0.10f + 0.10f * j
            val x = sa + wd * t
            if (x > -W * 0.1f && x < W * 1.1f) pine(cv, x, sea0 - H * coastH(t) + H * 0.004f, H * 0.030f, j)
        }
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
        if (xmas) {
            p.color = snow
            cv.drawRect(x - hw * 0.08f, yb - hh - hw * 0.22f, x + hw * 1.08f, yb - hh - hw * 0.08f, p)
        }
        val wd2 = hw * 0.16f
        p.color = if (night > 0.3f) withA(WARM[mood], 0.8f * night) else op(layerCol(0x2F7A5C, 0x0E2018, 0.16f))
        cv.drawRect(x + hw * 0.18f, yb - hh * 0.72f, x + hw * 0.18f + wd2, yb - hh * 0.40f, p)
        cv.drawRect(x + hw * 0.55f, yb - hh * 0.72f, x + hw * 0.55f + wd2, yb - hh * 0.40f, p)
        if (xmas && j % 2 == 0) for (q in 0..3) bulb(cv, x + hw * q / 3f, yb - hh + (q % 2) * 2f * dens, j + q)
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
        if (xmas) {
            for (q in 0..6) bulb(cv, rf.left + (rf.right - rf.left) * q / 6f, yb - H * 0.042f, q)
            bulb(cv, tcx + tw * 0.5f, yb - H * 0.086f, 1)
        }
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
        if (xmas) {
            p.color = snow
            cv.drawRect(vx0, deck - H * 0.003f, vx1, deck + H * 0.001f, p)
            for (i in 0..30) bulb(cv, vx0 + (vx1 - vx0) * i / 30f, deck + H * 0.005f + H * 0.005f * abs(sin(i * PIF / 6f)), i)
        }
    }
}

private fun SceneRenderer.bot0(): Int = bot

private fun SceneRenderer.drawSalLayer(cv: Canvas, list: ArrayList<SB>, f: Float, mid: Boolean) {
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

private fun SceneRenderer.drawSB(cv: Canvas, b: SB, idx: Int, sx: Float, bw: Float, base: Float, haze: Float, mid: Boolean) {
    val bh = b.h * H
    val yt = base - bh
    val dayC = SB_COLS[b.c]
    val col = layerCol(dayC, lerpC(dayC, 0x141830, 0.86f), haze)
    val c2 = shade(col, 0.86f)
    p.style = Paint.Style.FILL
    p.shader = null
    when (b.kind) {
        10 -> salTeatro(cv, sx, bw, yt, base, lerpC(layerCol(0xE6D8BE, 0x2A2C46, haze), 0xE8C878, night * 0.22f))
        11 -> salCampanile(cv, sx, bw, yt, base, lerpC(layerCol(0xD9C49A, 0x2A2C46, haze), 0xE8C878, night * 0.22f))
        12 -> salCrescent(cv, idx, sx, bw, yt, base, lerpC(layerCol(0xEAE0CA, 0x2A2C46, haze), 0xE8C878, night * 0.22f))
        14 -> salTorre(cv, idx, sx, bw, yt, base, lerpC(layerCol(0xE4DAC6, 0x2A2C46, haze), 0xE8C878, night * 0.22f))
        13 -> salChiesa(cv, sx, bw, yt, base, lerpC(layerCol(0xE8CFA0, 0x2A2C46, haze), 0xE8C878, night * 0.22f))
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
                if (theme.isChristmas) {
                    path.reset()
                    path.moveTo(sx + bw * 0.22f, yt - bw * 0.116f)
                    path.lineTo(sx + bw * 0.5f, yt - bw * 0.22f)
                    path.lineTo(sx + bw * 0.78f, yt - bw * 0.116f)
                    path.lineTo(sx + bw * 0.5f, yt - bw * 0.14f)
                    path.close()
                    p.color = op(layerCol(0xF4F7FF, 0x8593BC, haze))
                    cv.drawPath(path, p)
                }
            } else if (b.kind == 2) {
                p.color = op(shade(col, 0.78f))
                cv.drawRect(sx - bw * 0.02f, yt - H * 0.004f, sx + bw * 1.02f, yt + H * 0.003f, p)
                cv.drawRect(sx + bw * 0.20f, yt - H * 0.014f, sx + bw * 0.42f, yt - H * 0.004f, p)
            } else {
                p.color = op(shade(col, 0.80f))
                cv.drawRect(sx - bw * 0.01f, yt, sx + bw * 1.01f, yt + H * 0.003f, p)
            }
            if (theme.isChristmas) {
                p.color = op(layerCol(0xF4F7FF, 0x8593BC, haze))
                if (b.kind != 1) cv.drawRoundRect(sx - bw * 0.02f, yt - H * 0.006f, sx + bw * 1.02f, yt + H * 0.002f, H * 0.004f, H * 0.004f, p)
                if (!mid) for (q in 0..5) bulb(cv, sx + bw * q / 5f, yt + H * 0.005f + (q % 2) * H * 0.003f, idx + q)
            }
            val cols = max(2, (bw / (W * 0.024f)).toInt())
            salWindows(cv, idx, sx, bw, yt + H * 0.008f, base - H * 0.03f, col, cols, H * (if (mid) 0.0095f else 0.0125f), mid)
            if (!mid && luciA() > 0.05f && hash(idx, 77, 3) % 5 == 0) {
                luceFig(cv, sx + bw * 0.5f, yt + bh * 0.45f, min(bw * 0.4f, H * 0.03f), hash(idx, 78, 3) % 4, idx)
            }
        }
    }
}

private fun SceneRenderer.salWindows(cv: Canvas, idx: Int, sx: Float, bw: Float, y0: Float, y1: Float, col: Int, cols: Int, ch: Float, mid: Boolean, dense: Boolean = false) {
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
private fun SceneRenderer.salCampanile(cv: Canvas, sx: Float, bw: Float, yt: Float, base: Float, col: Int) {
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
    if (theme.isChristmas) {
        p.color = op(layerCol(0xF4F7FF, 0x8593BC, 0.10f))
        rf.set(sx + bw * 0.06f, yt + bh * 0.01f, sx + bw * 0.94f, yt + bh * 0.17f)
        cv.drawArc(rf, 205f, 130f, false, p)
        for (t in 0 until 3) {
            val y0 = yt + bh * ty[t]
            cv.drawRect(sx - bw * 0.05f, y0 - bh * 0.012f, sx + bw * 1.05f, y0 + bh * 0.002f, p)
        }
        for (i in 0..4) bulb(cv, sx + bw * i / 4f, shaftTop, i)
        bulb(cv, sx + bw * 0.5f, yt - bh * 0.10f, 1)
    }
}

/** Teatro Verdi: facciata neoclassica con timpano e colonne. */
private fun SceneRenderer.salTeatro(cv: Canvas, sx: Float, bw: Float, yt: Float, base: Float, col: Int) {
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
    if (theme.isChristmas) {
        p.color = op(layerCol(0xF4F7FF, 0x8593BC, 0.10f))
        path.reset()
        path.moveTo(sx + bw * 0.06f, yt + bh * 0.30f)
        path.lineTo(sx + bw * 0.5f, yt)
        path.lineTo(sx + bw * 0.94f, yt + bh * 0.30f)
        path.lineTo(sx + bw * 0.5f, yt + bh * 0.07f)
        path.close()
        cv.drawPath(path, p)
        cv.drawRect(sx, yt + bh * 0.28f, sx + bw, yt + bh * 0.32f, p)
        for (i in 0..8) bulb(cv, sx + bw * i / 8f, yt + bh * 0.34f, i)
        bulb(cv, sx + bw * 0.5f, yt - bh * 0.03f, 1)
    }
}

/** Chiesa con cupola maiolicata. */
private fun SceneRenderer.salChiesa(cv: Canvas, sx: Float, bw: Float, yt: Float, base: Float, col: Int) {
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
    if (theme.isChristmas) {
        p.color = op(layerCol(0xF4F7FF, 0x8593BC, 0.10f))
        rf.set(sx + bw * 0.24f, yt + bh * 0.10f, sx + bw * 0.76f, yt + bh * 0.46f)
        cv.drawArc(rf, 205f, 130f, false, p)
        cv.drawRect(sx + bw * 0.10f, yt + bh * 0.53f, sx + bw * 0.90f, yt + bh * 0.57f, p)
        for (i in 0..6) bulb(cv, sx + bw * (0.14f + 0.12f * i), yt + bh * 0.59f, i)
        bulb(cv, sx + bw * 0.5f, yt - bh * 0.05f, 1)
    }
}

/** Muretto in mattoni con cappello di granito, pilastri e ringhiera verde (lungomare). */
internal fun SceneRenderer.drawSeawall(cv: Canvas) {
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
internal fun SceneRenderer.drawPaving(cv: Canvas) {
    p.style = Paint.Style.FILL
    p.color = OPAQUE
    p.shader = LinearGradient(0f, deckBot, 0f, H, op(lerpC(0xA08C86, 0x2A2224, night)), op(lerpC(0x6E5C5A, 0x120E10, night)), Shader.TileMode.CLAMP)
    cv.drawRect(0f, deckBot, W, H, p)
    p.shader = null
    if (night > 0.3f || wetness > 0.18f || wx == Weather.SNOW) {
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
private fun SceneRenderer.luceFig(cv: Canvas, cx: Float, cy: Float, r: Float, type: Int, idx: Int) {
    val a = luciA() * (0.75f + 0.25f * sin(lastT * 2f + idx))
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
private fun SceneRenderer.salCrescent(cv: Canvas, idx: Int, sx: Float, bw: Float, yt: Float, base: Float, col: Int) {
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
    if (theme.isChristmas) {
        p.color = op(layerCol(0xF4F7FF, 0x8593BC, 0.10f))
        path.reset()
        path.moveTo(sx, yt + bh * 0.06f)
        path.quadTo(sx + bw * 0.5f, yt - bh * 0.04f, sx + bw, yt + bh * 0.06f)
        path.lineTo(sx + bw, yt + bh * 0.10f)
        path.quadTo(sx + bw * 0.5f, yt + bh * 0.02f, sx, yt + bh * 0.10f)
        path.close()
        cv.drawPath(path, p)
        for (i in 0..36) {
            val t = i / 36f
            bulb(cv, sx + bw * t, yt + bh * (0.11f - 0.16f * t * (1f - t)), i)
        }
    }
}

/** Torre in cemento chiaro accanto al Crescent. */
private fun SceneRenderer.salTorre(cv: Canvas, idx: Int, sx: Float, bw: Float, yt: Float, base: Float, col: Int) {
    val bh = base - yt
    p.color = op(col)
    cv.drawRect(sx, yt, sx + bw, base, p)
    p.color = op(shade(col, 0.86f))
    cv.drawRect(sx + bw * 0.8f, yt, sx + bw, base, p)
    p.color = op(shade(col, 0.70f))
    cv.drawRect(sx - bw * 0.08f, yt - bh * 0.03f, sx + bw * 1.08f, yt, p)
    salWindows(cv, idx, sx + bw * 0.1f, bw * 0.7f, yt + bh * 0.06f, base - bh * 0.05f, col, 3, bh * 0.07f, false, true)
    if (theme.isChristmas) {
        p.color = op(layerCol(0xF4F7FF, 0x8593BC, 0.10f))
        cv.drawRoundRect(sx - bw * 0.10f, yt - bh * 0.055f, sx + bw * 1.10f, yt - bh * 0.025f, bw * 0.08f, bw * 0.08f, p)
        for (i in 0..10) bulb(cv, sx + bw * 0.04f, yt + bh * 0.09f * i, i)
        for (i in 0..10) bulb(cv, sx + bw * 0.96f, yt + bh * 0.09f * i, i + 2)
        bulb(cv, sx + bw * 0.5f, yt - bh * 0.08f, 1)
    }
}

private val PALM_COLS = intArrayOf(0x975F2D, 0x2DA14D, 0x975F2D, 0xBF8F50, 0x743D1D, 0x482310, 0x2DA14D, 0x217F42, 0x58BA55, 0x166036)

/** Palma in stile cartoon piatto (3 varianti vettorializzate dal disegno di riferimento), specchiata e con una leggera oscillazione. */
private fun SceneRenderer.drawPalm(cv: Canvas, x: Float, h: Float, hs: Int, m: Int) {
    val byy = roadY + barH * 0.3f
    val hh = h * 1.65f
    val flip = ((hs shr 5) % 2) == 0
    val layers = PalmArt.variant(hs % PalmArt.COUNT)
    p.style = Paint.Style.FILL
    p.shader = null
    p.xfermode = null
    cv.save()
    cv.translate(x, byy)
    // Oscillazione e inclinazione seguono intensità e direzione del vento.
    val sway = sin(lastT * (0.7f + wind.strength * 1.5f) + m) *
        (0.8f + wind.strength * 3.2f)
    val lean = wind.screenXNorm * 5.5f
    cv.rotate(sway + lean)
    cv.scale(if (flip) -hh else hh, hh)
    for (i in 0 until 10) {
        val c = PALM_COLS[i]
        p.color = op(layerCol(c, lerpC(c, 0x0C1A14, 0.82f), 0.04f))
        cv.drawPath(layers[i], p)
    }
    cv.restore()
}

/** Albero tondo (agrumi) del centro, con le lucine di sera. */
private fun SceneRenderer.drawRoundTree(cv: Canvas, x: Float, h: Float, hs: Int, m: Int) {
    val byy = roadY + barH * 0.3f
    p.style = Paint.Style.FILL
    p.shader = null
    p.xfermode = null
    p.color = op(layerCol(0x7A6650, 0x1E1A1C, 0.05f))
    cv.drawRect(x - 3f * dens, byy - h * 0.5f, x + 3f * dens, byy, p)
    val r = h * 0.36f
    val cy = byy - h * 0.72f
    val canopyX = x + wind.screenXNorm * r * 0.22f +
        sin(lastT * (0.9f + wind.strength) + m) * r * (0.02f + wind.strength * 0.07f)
    p.color = op(layerCol(0x3E7A3C, 0x0F2018, 0.05f))
    cv.drawCircle(canopyX, cy, r, p)
    p.color = op(layerCol(0x4F9048, 0x143020, 0.05f))
    cv.drawCircle(canopyX - r * 0.2f, cy - r * 0.25f, r * 0.7f, p)
    if (luciA() > 0.05f) {
        p.xfermode = Gfx.ADD
        for (i in 0 until 12) {
            val an = i * 0.52f + (hs % 7)
            val rr = r * (0.35f + 0.55f * (((i * 37 + hs) % 10) / 10f))
            val c = if (i % 2 == 0) 0xFFE8B0 else 0xBFD8FF
            p.color = withA(c, luciA() * (0.55f + 0.45f * sin(lastT * 2.5f + i + m)))
            cv.drawCircle(canopyX + cos(an) * rr, cy + sin(an) * rr, 1.8f * dens, p)
        }
        p.xfermode = null
    }
}

/** Palme (o alberi tondi nel centro) equidistanti: una a metà tra due lampioni. */
private fun SceneRenderer.drawPalms(cv: Canvas) {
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
internal fun SceneRenderer.luceGarland(cv: Canvas, hx: Float, hy: Float, sp: Float, k: Int, rich: Boolean) {
    val swayX = wind.screenXNorm * W * 0.008f +
        sin(lastT * (1.1f + wind.strength * 1.6f) + k) * W * (0.0015f + wind.strength * 0.005f)
    val sag = H * (0.030f - wind.strength * 0.006f)
    p.xfermode = null
    p.shader = null
    p.style = Paint.Style.STROKE
    p.strokeWidth = 1.2f * dens
    p.color = withA(0x000000, 0.30f * luciA())
    path.reset()
    path.moveTo(hx, hy)
    path.quadTo(hx + sp * 0.5f + swayX, hy + 2f * sag, hx + sp, hy)
    cv.drawPath(path, p)
    p.style = Paint.Style.FILL
    p.xfermode = Gfx.ADD
    for (j in 1..12) {
        val t = j / 13f
        val x = hx + sp * t + swayX * 4f * t * (1f - t)
        val y = hy + sag * 4f * t * (1f - t)
        val c = when ((j + k) % 3) { 0 -> 0xFFE8B0; 1 -> 0x9CC8FF; else -> 0xFFA8D0 }
        val a = luciA() * (0.6f + 0.4f * sin(lastT * 3f + k + j))
        p.shader = null
        p.color = withA(c, 0.95f * a)
        cv.drawCircle(x, y, 2.2f * dens, p)
    }
    if (rich) {
        for (mm in 1..3) {
            val t = mm / 4f
            val x = hx + sp * t
            val y = hy + sag * 4f * t * (1f - t)
            val a = luciA() * (0.75f + 0.25f * sin(lastT * 2f + k + mm))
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

internal fun SceneRenderer.salLamp(cv: Canvas, lx: Float, ty: Float, hy: Float, luci: Boolean) {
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
    if (luci && luciA() > 0.05f) luceFig(cv, lx, hy - H * 0.034f, H * 0.020f, 3, 0)
}
