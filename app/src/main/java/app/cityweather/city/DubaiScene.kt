package app.cityweather.city

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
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
import app.cityweather.SceneRenderer
import app.cityweather.SceneRenderer.Companion.COOL
import app.cityweather.SceneRenderer.Companion.PIF
import app.cityweather.SceneRenderer.Companion.TILE
import app.cityweather.SceneRenderer.Companion.WARM
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Scena di Dubai: skyline a tre livelli, ruota panoramica e ferrovia
 * sopraelevata con treno. Separata dal renderer principale come funzioni
 * di estensione su [SceneRenderer], con lo stesso schema di Salerno.
 */

/** Disegna l'intera città di Dubai dietro la strada. */
internal fun SceneRenderer.drawDubai(cv: Canvas, cfg: Config) {
    drawLayer(cv, far, scroll * 0.03f, layerCol(0xA7A9C6, 0x24244A, 0.45f), 0, false, 0)
    drawHaze(cv)
    if (cfg.ferris) drawFerris(cv)
    drawLayer(cv, mid, scroll * 0.09f, layerCol(0x7F82A3, 0x1B1B38, 0.28f), if (cfg.quality == 0) 1 else 0, true, 100)
    drawLayer(cv, near, scroll * 0.20f, layerCol(0x585B7C, 0x14142A, 0.12f), if (cfg.quality < 2) 2 else 0, true, 200)
    drawRail(cv)
    drawTrain(cv)
}

/** Ruota panoramica dietro ai palazzi: chiara di giorno, al neon (ciano/viola) di notte, ruota lentamente. */
internal fun SceneRenderer.drawFerris(cv: Canvas, cxIn: Float = Float.NaN, rIn: Float = -1f) {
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

private fun SceneRenderer.drawLayer(cv: Canvas, list: ArrayList<SceneRenderer.Bld>, off: Float, col: Int, winMode: Int,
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
private fun SceneRenderer.tower(cv: Canvas, cx: Float, tw: Float, th: Float, col: Int) {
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

private fun SceneRenderer.drawRail(cv: Canvas) {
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

private fun SceneRenderer.drawTrain(cv: Canvas) {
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
