package app.cityweather.city

import android.graphics.Canvas
import android.graphics.Paint
import app.cityweather.Gfx.fmod
import app.cityweather.Gfx.lerpC
import app.cityweather.Gfx.op
import app.cityweather.Gfx.withA
import app.cityweather.SceneRenderer
import kotlin.math.sin

/**
 * Salerno Natalizia: stessa Salerno, vestita a festa.
 * Neve a terra e che cade, Luci d'Artista potenziate, cappelli di Babbo
 * Natale sui lampioni, pupazzi di neve, regali giganti, bastoncini di
 * zucchero, ghirlande, calze, albero grande, igloo, renne, elfo,
 * stella cometa e slitta nel cielo. L'auto resta invariata.
 * Tutti gli elementi vivono in coordinate mondo ed entrano/escono interi.
 */
internal fun SceneRenderer.drawSalernoNatale(cv: Canvas) {
    val u = W / 412f
    // --- neve sullo sfondo: cime delle montagne e tetti delle case ---
    p.style = Paint.Style.FILL
    val hillY = roadY - H * 0.34f
    p.color = withA(0xFFFFFF, 0.55f + 0.25f * (1f - night))
    var hx2 = fmod(-scroll * 0.13f, W * 0.9f) - W * 0.9f
    while (hx2 < W + W * 0.9f) {
        path.reset()
        path.moveTo(hx2, hillY + H * 0.10f)
        path.quadTo(hx2 + W * 0.22f, hillY - H * 0.06f, hx2 + W * 0.45f, hillY + H * 0.04f)
        path.quadTo(hx2 + W * 0.68f, hillY - H * 0.03f, hx2 + W * 0.9f, hillY + H * 0.10f)
        path.lineTo(hx2 + W * 0.9f, hillY + H * 0.13f)
        path.quadTo(hx2 + W * 0.45f, hillY + H * 0.07f, hx2, hillY + H * 0.13f)
        path.close(); cv.drawPath(path, p)
        hx2 += W * 0.9f
    }
    // tetti innevati: strisce bianche a varie altezze, in coordinate mondo
    val spR = W * 0.21f
    var rx = fmod(-scroll * 0.55f, spR) - spR
    var ri = Math.floor((scroll * 0.55f / spR).toDouble()).toInt() - 1
    while (rx < W + spR) {
        val rh2 = roadY - H * (0.13f + ((ri * 37 % 5 + 5) % 5) * 0.035f)
        p.color = withA(0xFFFFFF, 0.75f)
        cv.drawRoundRect(rx, rh2, rx + spR * 0.92f, rh2 + 5f * u, 3f * u, 3f * u, p)
        rx += spR; ri++
    }
    // --- neve a terra: lungomare, bordi strada, tracce gomme ---
    p.style = Paint.Style.FILL
    p.color = op(lerpC(0xF4F7FC, 0xAEBBD6, night))
    cv.drawRect(0f, roadY - 4f * u, W, roadY + 2f * u, p)
    // neve sporca in basso: grigino azzurrato, così la UI bianca della lock screen si intravede
    p.color = op(lerpC(0xC9D2DE, 0x5E6B82, night))
    cv.drawRect(0f, edgeY - 3f * u, W, H, p)
    p.color = withA(0x8FA0B5, 0.35f)
    var sx2 = fmod(-scroll * 0.8f, W * 0.16f) - W * 0.16f
    var si = 0
    while (sx2 < W + W * 0.16f) {
        val sy2 = edgeY + ((si * 53 % 90) / 90f) * (H - edgeY) * 0.85f + 8f * u
        cv.drawOval(sx2, sy2, sx2 + (26f + (si % 3) * 14f) * u, sy2 + 7f * u, p)
        sx2 += W * 0.16f; si++
    }
    p.color = withA(0xFFFFFF, 0.35f)
    cv.drawRect(0f, asphY, W, asphY + 5f * u, p)
    cv.drawRect(0f, edgeY - 8f * u, W, edgeY - 3f * u, p)
    // cumuli di neve sul lungomare
    val spM = W * 0.37f
    var mx = fmod(-scroll, spM) - spM
    var mi = Math.floor((scroll / spM).toDouble()).toInt() - 1
    while (mx < W + spM) {
        val r = (if (((mi % 2) + 2) % 2 == 0) 22f else 12f) * u
        p.color = op(lerpC(0xFFFFFF, 0xB9C6DE, night))
        cv.drawOval(mx, roadY - r * 0.55f, mx + r * 2.4f, roadY + 2f * u, p)
        mx += spM; mi++
    }

    // --- elementi mondo a rotazione: pupazzo, regalo, bastoncino, igloo, elfo+albero, renna ---
    val sp = W * 1.35f
    var x = fmod(-scroll * 1f, sp) - sp
    var idx = ((scroll / sp).toInt() % 6 + 6) % 6
    while (x < W + sp) {
        val gy = roadY
        when (idx % 6) {
            0 -> snowman(cv, x, gy, u)
            1 -> gift(cv, x, gy, u)
            2 -> candyCane(cv, x, gy, u)
            3 -> igloo(cv, x, gy, u)
            4 -> elfTree(cv, x, gy, u)
            else -> reindeer(cv, x, gy, u)
        }
        // ghirlanda + calza appese tra un elemento e l'altro, in alto
        wreath(cv, x + sp * 0.42f, roadY - H * 0.085f, u)
        stocking(cv, x + sp * 0.68f, roadY - H * 0.075f, u)
        x += sp; idx++
    }

    // --- albero di Natale grande ogni tanto ---
    val spT = W * 5.4f
    var tx = fmod(-scroll, spT) - spT
    while (tx < W + spT) { bigTree(cv, tx, roadY, u); tx += spT }

    // --- cappelli di Babbo Natale sui lampioni (stessa spaziatura dei lampioni) ---
    val spL = W * 0.53f
    val x0 = fmod(-scroll + W * 0.04f, spL)
    val ty = roadY - H * 0.12f
    var k = -1
    while (k * spL + x0 < W + spL) {
        santaHat(cv, x0 + k * spL, ty - 6f * u, u, tilt = if (k % 2 == 0) 1f else -0.6f)
        k++
    }

    // --- stella cometa fissa nel cielo + slitta che attraversa ---
    val cycle = 26f
    val ph = fmod(lastT, cycle) / cycle
    if (ph < 0.22f) {
        val sx = -W * 0.25f + (W * 1.5f) * (ph / 0.22f)
        val sy = H * 0.14f + sin(ph * 40f) * 6f * u
        sleigh(cv, sx, sy, u)
    }

    // --- neve che cade, con scintillio ---
    p.style = Paint.Style.FILL
    for (i in 0 until 220) {
        val seed = i * 37.7f
        val fx = fmod(seed * 13.1f - scroll * (0.25f + (i % 5) * 0.12f) + sin(lastT * 0.9f + seed) * 14f * u, W + 20f * u) - 10f * u
        val fy = fmod(seed * 7.3f + lastT * (26f + (i % 7) * 9f) * u, H)
        val r = (1.1f + (i % 4) * 0.8f) * u
        val tw = 0.55f + 0.45f * sin(lastT * 3f + seed * 5f)
        p.color = withA(0xFFFFFF, (0.35f + 0.5f * tw).coerceIn(0f, 0.95f))
        cv.drawCircle(fx, fy, r, p)
    }
}

private fun SceneRenderer.santaHat(cv: Canvas, x: Float, y: Float, u: Float, tilt: Float) {
    cv.save(); cv.translate(x, y); cv.rotate(14f * tilt)
    p.style = Paint.Style.FILL
    path.reset()
    path.moveTo(-13f * u, 0f); path.quadTo(0f, -26f * u, 16f * u * tilt, -18f * u)
    path.quadTo(6f * u, -8f * u, 13f * u, 0f); path.close()
    p.color = op(0xC1272D); cv.drawPath(path, p)
    p.color = op(0xFFFFFF)
    cv.drawRoundRect(-14f * u, -3f * u, 14f * u, 4f * u, 3f * u, 3f * u, p)
    cv.drawCircle(16f * u * tilt, -18f * u, 5f * u, p)
    cv.restore()
}

private fun SceneRenderer.snowman(cv: Canvas, x: Float, gy: Float, u: Float) {
    p.style = Paint.Style.FILL
    p.color = op(lerpC(0xFFFFFF, 0xC3CFE4, night))
    cv.drawCircle(x, gy - 14f * u, 16f * u, p)
    cv.drawCircle(x, gy - 38f * u, 11f * u, p)
    p.color = op(0x222222)
    cv.drawCircle(x - 4f * u, gy - 41f * u, 1.6f * u, p)
    cv.drawCircle(x + 4f * u, gy - 41f * u, 1.6f * u, p)
    cv.drawCircle(x, gy - 20f * u, 1.8f * u, p); cv.drawCircle(x, gy - 12f * u, 1.8f * u, p)
    p.color = op(0xE87722)
    path.reset(); path.moveTo(x, gy - 38f * u); path.lineTo(x + 14f * u, gy - 35f * u); path.lineTo(x, gy - 34f * u); path.close()
    cv.drawPath(path, p)
    p.color = op(0xC1272D); cv.drawRect(x - 10f * u, gy - 31f * u, x + 10f * u, gy - 26f * u, p)
    cv.drawRect(x + 6f * u, gy - 26f * u, x + 11f * u, gy - 14f * u, p)
    p.strokeWidth = 2.5f * u; p.style = Paint.Style.STROKE; p.color = op(0x6B4A2B)
    cv.drawLine(x - 14f * u, gy - 22f * u, x - 26f * u, gy - 36f * u, p)
    cv.drawLine(x + 14f * u, gy - 22f * u, x + 26f * u, gy - 34f * u, p)
    p.style = Paint.Style.FILL
    santaHat(cv, x, gy - 47f * u, u * 0.8f, 1f)
}

private fun SceneRenderer.gift(cv: Canvas, x: Float, gy: Float, u: Float) {
    p.style = Paint.Style.FILL
    p.color = op(0x1E7A46); cv.drawRect(x - 20f * u, gy - 34f * u, x + 20f * u, gy, p)
    p.color = op(0xC1272D); cv.drawRect(x - 23f * u, gy - 42f * u, x + 23f * u, gy - 34f * u, p)
    p.color = op(0xF2C14E)
    cv.drawRect(x - 4f * u, gy - 42f * u, x + 4f * u, gy, p)
    cv.drawCircle(x - 8f * u, gy - 47f * u, 6f * u, p)
    cv.drawCircle(x + 8f * u, gy - 47f * u, 6f * u, p)
}

private fun SceneRenderer.candyCane(cv: Canvas, x: Float, gy: Float, u: Float) {
    p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
    p.strokeWidth = 11f * u; p.color = op(0xFFFFFF)
    path.reset(); path.moveTo(x, gy); path.lineTo(x, gy - 58f * u)
    path.arcTo(x, gy - 84f * u, x + 26f * u, gy - 58f * u, 180f, 180f, false)
    cv.drawPath(path, p)
    p.strokeWidth = 11f * u; p.color = op(0xC1272D)
    for (i in 0..4) cv.drawLine(x - 5f * u, gy - (8f + i * 13f) * u, x + 5f * u, gy - (14f + i * 13f) * u, p)
    p.style = Paint.Style.FILL
}

private fun SceneRenderer.igloo(cv: Canvas, x: Float, gy: Float, u: Float) {
    p.style = Paint.Style.FILL
    p.color = op(lerpC(0xEAF2FC, 0xAFC3DE, night))
    cv.drawArc(x - 34f * u, gy - 40f * u, x + 34f * u, gy + 8f * u, 180f, 180f, true, p)
    p.color = withA(0xFFD98A, 0.55f + 0.45f * night)
    cv.drawArc(x - 11f * u, gy - 24f * u, x + 11f * u, gy + 4f * u, 180f, 180f, true, p)
    p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * u; p.color = withA(0x9FB6D4, 0.8f)
    cv.drawArc(x - 24f * u, gy - 32f * u, x + 24f * u, gy + 6f * u, 190f, 160f, false, p)
    p.style = Paint.Style.FILL
}

private fun SceneRenderer.elfTree(cv: Canvas, x: Float, gy: Float, u: Float) {
    pine(cv, x + 16f * u, gy, 62f * u, u)
    // elfo con cappello a punta che decora
    p.style = Paint.Style.FILL
    p.color = op(0x1E7A46); cv.drawRect(x - 16f * u, gy - 30f * u, x - 4f * u, gy - 8f * u, p)
    p.color = op(0xF2C9A0); cv.drawCircle(x - 10f * u, gy - 36f * u, 7f * u, p)
    p.color = op(0xC1272D)
    path.reset(); path.moveTo(x - 17f * u, gy - 40f * u); path.lineTo(x - 4f * u, gy - 58f * u); path.lineTo(x - 3f * u, gy - 40f * u); path.close()
    cv.drawPath(path, p)
    p.color = op(0xFFFFFF); cv.drawCircle(x - 4f * u, gy - 58f * u, 3f * u, p)
    p.color = op(0x333333); cv.drawRect(x - 16f * u, gy - 8f * u, x - 11f * u, gy, p); cv.drawRect(x - 9f * u, gy - 8f * u, x - 4f * u, gy, p)
}

private fun SceneRenderer.pine(cv: Canvas, x: Float, gy: Float, h: Float, u: Float) {
    p.style = Paint.Style.FILL
    p.color = op(0x6B4A2B); cv.drawRect(x - 3f * u, gy - 8f * u, x + 3f * u, gy, p)
    val cols = intArrayOf(0x14532D, 0x1B6B3A, 0x228B4A)
    for (i in 0..2) {
        val wdt = (h * 0.42f) * (1f - i * 0.24f)
        val yb = gy - 6f * u - i * h * 0.28f
        p.color = op(cols[i])
        path.reset(); path.moveTo(x - wdt, yb); path.lineTo(x, yb - h * 0.45f); path.lineTo(x + wdt, yb); path.close()
        cv.drawPath(path, p)
        p.color = withA(0xFFFFFF, 0.85f)
        path.reset(); path.moveTo(x - wdt * 0.45f, yb - h * 0.20f); path.lineTo(x, yb - h * 0.45f); path.lineTo(x + wdt * 0.45f, yb - h * 0.20f)
        path.lineTo(x + wdt * 0.2f, yb - h * 0.24f); path.lineTo(x - wdt * 0.2f, yb - h * 0.24f); path.close()
        cv.drawPath(path, p)
    }
    // lucine
    val bulb = intArrayOf(0xFFD93D, 0xFF5A5A, 0x5AC8FF, 0xFF9FF3)
    for (i in 0 until 14) {
        val fy = gy - 12f * u - (i * 37 % 70) / 70f * h * 0.8f
        val fx = x + ((i * 53 % 40) - 20) * u * (0.4f + (gy - fy) / h)
        val tw = 0.5f + 0.5f * sin(lastT * 4f + i * 1.7f)
        p.color = withA(bulb[i % 4], 0.35f + 0.65f * tw * (0.3f + 0.7f * night))
        cv.drawCircle(fx, fy, 2.2f * u, p)
    }
}

private fun SceneRenderer.bigTree(cv: Canvas, x: Float, gy: Float, u: Float) {
    pine(cv, x, gy, H * 0.30f, u * 1.6f)
    // stella in cima
    val sy = gy - H * 0.30f - 14f * u
    p.style = Paint.Style.FILL; p.color = withA(0xFFD93D, 0.6f + 0.4f * night)
    star(cv, x, sy, 11f * u)
    // regali ai piedi
    gift(cv, x - 34f * u, gy, u * 0.7f)
    gift(cv, x + 36f * u, gy, u * 0.55f)
}

private fun SceneRenderer.star(cv: Canvas, cx: Float, cy: Float, r: Float) {
    path.reset()
    for (i in 0 until 10) {
        val ang = -Math.PI / 2 + i * Math.PI / 5
        val rr = if (i % 2 == 0) r else r * 0.45f
        val px = cx + (rr * kotlin.math.cos(ang)).toFloat()
        val py = cy + (rr * kotlin.math.sin(ang)).toFloat()
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close(); cv.drawPath(path, p)
}

private fun SceneRenderer.wreath(cv: Canvas, x: Float, y: Float, u: Float) {
    p.style = Paint.Style.STROKE; p.strokeWidth = 7f * u; p.color = op(0x1B6B3A)
    cv.drawCircle(x, y, 13f * u, p)
    p.style = Paint.Style.FILL; p.color = op(0xC1272D)
    for (i in 0 until 6) {
        val a = i * Math.PI / 3
        cv.drawCircle(x + (13f * u * kotlin.math.cos(a)).toFloat(), y + (13f * u * kotlin.math.sin(a)).toFloat(), 2.4f * u, p)
    }
    cv.drawCircle(x - 6f * u, y + 15f * u, 5f * u, p)
    cv.drawCircle(x + 6f * u, y + 15f * u, 5f * u, p)
}

private fun SceneRenderer.stocking(cv: Canvas, x: Float, y: Float, u: Float) {
    p.style = Paint.Style.FILL; p.color = op(0xC1272D)
    path.reset()
    path.moveTo(x - 6f * u, y); path.lineTo(x + 6f * u, y); path.lineTo(x + 6f * u, y + 20f * u)
    path.quadTo(x + 18f * u, y + 26f * u, x + 14f * u, y + 34f * u)
    path.quadTo(x + 4f * u, y + 38f * u, x - 6f * u, y + 30f * u)
    path.close(); cv.drawPath(path, p)
    p.color = op(0xFFFFFF); cv.drawRect(x - 7f * u, y - 4f * u, x + 7f * u, y + 3f * u, p)
}

private fun SceneRenderer.reindeer(cv: Canvas, x: Float, gy: Float, u: Float) {
    p.style = Paint.Style.FILL; p.color = op(0x8A5A33)
    cv.drawOval(x - 24f * u, gy - 44f * u, x + 24f * u, gy - 20f * u, p)
    cv.drawRect(x - 20f * u, gy - 24f * u, x - 15f * u, gy, p)
    cv.drawRect(x + 14f * u, gy - 24f * u, x + 19f * u, gy, p)
    cv.save(); cv.translate(x + 24f * u, gy - 44f * u); cv.rotate(-24f)
    cv.drawRect(-5f * u, -22f * u, 6f * u, 4f * u, p)
    cv.drawOval(-4f * u, -34f * u, 16f * u, -20f * u, p)
    p.color = op(0xE33B3B); cv.drawCircle(15f * u, -27f * u, 3.4f * u, p)
    p.style = Paint.Style.STROKE; p.strokeWidth = 2.4f * u; p.color = op(0x6B4A2B)
    cv.drawLine(2f * u, -32f * u, -4f * u, -48f * u, p)
    cv.drawLine(-1f * u, -42f * u, -10f * u, -46f * u, p)
    cv.drawLine(6f * u, -32f * u, 4f * u, -50f * u, p)
    cv.drawLine(5f * u, -44f * u, 13f * u, -50f * u, p)
    cv.restore(); p.style = Paint.Style.FILL
}

private fun SceneRenderer.comet(cv: Canvas, x: Float, y: Float, u: Float) {
    val a = 0.25f + 0.75f * night
    p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
    for (i in 0 until 3) {
        p.strokeWidth = (3.5f - i) * u
        p.color = withA(0xFFE9A8, a * (0.55f - i * 0.15f))
        cv.drawLine(x - (70f - i * 14f) * u, y + (26f - i * 5f) * u, x, y, p)
    }
    p.style = Paint.Style.FILL; p.color = withA(0xFFD93D, a)
    star(cv, x, y, 13f * u)
}

private fun SceneRenderer.sleigh(cv: Canvas, x: Float, y: Float, u: Float) {
    val body = op(lerpC(0x6B4A2B, 0x241118, night))
    val dark = op(lerpC(0x4A3220, 0x180B10, night))
    // redini dalla slitta alle renne
    p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * u; p.color = withA(0xC1272D, 0.9f)
    cv.drawLine(x + 28f * u, y - 16f * u, x + 118f * u, y - 14f * u, p)
    cv.drawLine(x + 28f * u, y - 10f * u, x + 84f * u, y - 10f * u, p)
    // renne dettagliate: corpo, collo, testa, muso, corna ramificate, zampe in corsa, coda, collare con campanellino
    for (r in 0..1) {
        val rx = x + (62f + r * 40f) * u
        val bob = sin(lastT * 7f + r * 1.9f) * 2.5f * u
        val ry = y - 8f * u + bob
        val legSwing = sin(lastT * 10f + r * 2.2f)
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = 3.2f * u; p.color = dark
        // zampe posteriori e anteriori, piegate in corsa
        cv.drawLine(rx - 12f * u, ry + 2f * u, rx - 20f * u - legSwing * 5f * u, ry + 12f * u, p)
        cv.drawLine(rx - 20f * u - legSwing * 5f * u, ry + 12f * u, rx - 14f * u - legSwing * 7f * u, ry + 20f * u, p)
        cv.drawLine(rx + 12f * u, ry + 2f * u, rx + 20f * u + legSwing * 5f * u, ry + 11f * u, p)
        cv.drawLine(rx + 20f * u + legSwing * 5f * u, ry + 11f * u, rx + 27f * u + legSwing * 6f * u, ry + 17f * u, p)
        p.style = Paint.Style.FILL; p.color = body
        cv.drawOval(rx - 19f * u, ry - 11f * u, rx + 19f * u, ry + 6f * u, p) // corpo
        cv.drawOval(rx - 23f * u, ry - 14f * u, rx - 14f * u, ry - 5f * u, p) // coda
        cv.save(); cv.translate(rx + 16f * u, ry - 8f * u); cv.rotate(-32f)
        cv.drawRect(-5f * u, -20f * u, 6f * u, 6f * u, p) // collo
        cv.restore()
        cv.drawOval(rx + 18f * u, ry - 30f * u, rx + 36f * u, ry - 18f * u, p) // testa
        cv.drawOval(rx + 30f * u, ry - 27f * u, rx + 40f * u, ry - 20f * u, p) // muso
        p.color = op(0xE33B3B); cv.drawCircle(rx + 39f * u, ry - 23.5f * u, 3.2f * u, p) // naso rosso
        p.color = op(0x111111); cv.drawCircle(rx + 29f * u, ry - 26f * u, 1.7f * u, p) // occhio
        // corna ramificate
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.2f * u; p.color = dark
        cv.drawLine(rx + 24f * u, ry - 29f * u, rx + 16f * u, ry - 46f * u, p)
        cv.drawLine(rx + 20f * u, ry - 38f * u, rx + 10f * u, ry - 42f * u, p)
        cv.drawLine(rx + 18f * u, ry - 43f * u, rx + 12f * u, ry - 52f * u, p)
        cv.drawLine(rx + 29f * u, ry - 29f * u, rx + 26f * u, ry - 48f * u, p)
        cv.drawLine(rx + 27f * u, ry - 40f * u, rx + 20f * u, ry - 48f * u, p)
        cv.drawLine(rx + 26f * u, ry - 46f * u, rx + 30f * u, ry - 55f * u, p)
        // collare rosso con campanellino dorato
        p.style = Paint.Style.FILL; p.color = op(0xC1272D)
        cv.save(); cv.translate(rx + 15f * u, ry - 13f * u); cv.rotate(-32f)
        cv.drawRect(-6f * u, -3f * u, 7f * u, 3f * u, p); cv.restore()
        p.color = op(0xF2C14E); cv.drawCircle(rx + 17f * u, ry - 6f * u, 3f * u, p)
    }
    // slitta: scafo curvo rosso, bordo dorato, pattini, sacco dei regali
    p.style = Paint.Style.FILL; p.color = op(0xA61E24)
    path.reset()
    path.moveTo(x - 34f * u, y - 4f * u)
    path.quadTo(x - 30f * u, y + 12f * u, x - 6f * u, y + 13f * u)
    path.lineTo(x + 24f * u, y + 10f * u)
    path.quadTo(x + 38f * u, y + 6f * u, x + 36f * u, y - 8f * u)
    path.quadTo(x + 30f * u, y - 16f * u, x + 22f * u, y - 12f * u)
    path.lineTo(x - 24f * u, y - 12f * u)
    path.quadTo(x - 34f * u, y - 12f * u, x - 34f * u, y - 4f * u)
    path.close(); cv.drawPath(path, p)
    p.style = Paint.Style.STROKE; p.strokeWidth = 2.6f * u; p.color = op(0xF2C14E)
    cv.drawLine(x - 30f * u, y - 11f * u, x + 26f * u, y - 11f * u, p)
    // pattini con ricciolo davanti e montanti
    p.strokeWidth = 2.8f * u; p.color = op(0x8A8F9E)
    cv.drawLine(x - 40f * u, y + 20f * u, x + 34f * u, y + 20f * u, p)
    path.reset(); path.moveTo(x + 34f * u, y + 20f * u); path.quadTo(x + 46f * u, y + 18f * u, x + 44f * u, y + 8f * u)
    cv.drawPath(path, p)
    cv.drawLine(x - 22f * u, y + 12f * u, x - 24f * u, y + 20f * u, p)
    cv.drawLine(x + 16f * u, y + 11f * u, x + 18f * u, y + 20f * u, p)
    // sacco dei regali dietro
    p.style = Paint.Style.FILL; p.color = op(0x1E7A46)
    cv.drawOval(x - 38f * u, y - 34f * u, x - 12f * u, y - 8f * u, p)
    p.color = op(0xF2C14E); cv.drawRect(x - 30f * u, y - 36f * u, x - 20f * u, y - 30f * u, p)
    gift(cv, x - 25f * u, y - 30f * u, u * 0.42f)
    // Babbo Natale: corpo, braccio con redini, viso, barba, cappello
    p.color = op(0xC1272D); cv.drawOval(x - 12f * u, y - 34f * u, x + 12f * u, y - 8f * u, p)
    p.color = op(0xFFFFFF); cv.drawRect(x - 2f * u, y - 34f * u, x + 2f * u, y - 12f * u, p)
    p.color = op(0x222222); cv.drawRect(x - 11f * u, y - 18f * u, x + 11f * u, y - 13f * u, p)
    p.color = op(0xF2C14E); cv.drawRect(x - 3.5f * u, y - 18f * u, x + 3.5f * u, y - 13f * u, p)
    p.style = Paint.Style.STROKE; p.strokeWidth = 5f * u; p.strokeCap = Paint.Cap.ROUND; p.color = op(0xC1272D)
    cv.drawLine(x + 8f * u, y - 28f * u, x + 26f * u, y - 18f * u, p) // braccio verso le redini
    p.style = Paint.Style.FILL; p.color = op(0xF2C9A0)
    cv.drawCircle(x + 27f * u, y - 17f * u, 3.4f * u, p) // mano
    cv.drawCircle(x, y - 42f * u, 8f * u, p) // viso
    p.color = op(0xFFFFFF)
    cv.drawOval(x - 8f * u, y - 42f * u, x + 8f * u, y - 26f * u, p) // barba
    cv.drawOval(x - 6f * u, y - 40f * u, x + 6f * u, y - 34f * u, p) // baffi
    p.color = op(0xE8A0A0); cv.drawCircle(x, y - 40f * u, 2.2f * u, p) // naso
    p.color = op(0x222222)
    cv.drawCircle(x - 3f * u, y - 44f * u, 1.2f * u, p)
    cv.drawCircle(x + 3f * u, y - 44f * u, 1.2f * u, p)
    santaHat(cv, x, y - 48f * u, u * 0.85f, -1f)
}
