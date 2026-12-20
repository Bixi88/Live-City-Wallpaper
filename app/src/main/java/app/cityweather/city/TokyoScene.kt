package app.cityweather.city

import android.graphics.Canvas
import android.graphics.Paint
import app.cityweather.Config
import app.cityweather.Gfx
import app.cityweather.Gfx.fmod
import app.cityweather.Gfx.gray
import app.cityweather.Gfx.lerpC
import app.cityweather.Gfx.op
import app.cityweather.Gfx.shade
import app.cityweather.Gfx.withA
import app.cityweather.SceneRenderer
import app.cityweather.SceneRenderer.Companion.TILE
import app.cityweather.weather.Weather
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Scena di Tokyo: Fuji, skyline neon a tre livelli, vicoli con lanterne,
 * ferrovia sopraelevata, Senso-ji, porto con vulcano e galeone.
 *
 * Tutto è disegnato con Canvas e forme vettoriali, nello stesso schema di
 * Dubai e Salerno: una corsia in primo piano e livelli che scorrono con
 * parallasse diverse dietro l'auto scelta dall'utente.
 */

private val TOKYO_SIGN_COLORS = intArrayOf(
    0x00E5FF, 0xFF2EAD, 0xFFD400, 0xFF3B30, 0x7C4DFF, 0x00E676, 0xFF7A00
)

// Testi generici e inventati: nessun marchio reale.
private val TOKYO_VERTICAL_SIGNS = arrayOf(
    arrayOf("営", "業", "中"),
    arrayOf("ラ", "ー", "メ", "ン"),
    arrayOf("居", "酒", "屋"),
    arrayOf("薬"),
    arrayOf("駅"),
    arrayOf("出", "口"),
    arrayOf("割", "引"),
    arrayOf("カ", "ラ", "オ", "ケ"),
    arrayOf("ゲ", "ー", "ム"),
    arrayOf("夜", "市"),
    arrayOf("さ", "く", "ら"),
    arrayOf("喫", "茶")
)
private val TOKYO_TRAFFIC_COLORS = intArrayOf(0xFF3B30, 0xFFC857, 0x2ECC71)
private val TOKYO_BILLBOARDS = arrayOf(
    "東京 夜市", "ラーメン", "居酒屋", "営業中", "カラオケ", "ゲーム", "さくら", "割引"
)

private fun SceneRenderer.tokyoState(): TokyoSeasonalState =
    TokyoEvents.resolve(calMonth, calDay, calDayOfWeek, hourOfDay)

private fun SceneRenderer.tokyoRect(cv: Canvas, x: Float, y: Float, w: Float, h: Float, col: Int, alpha: Float = 1f) {
    p.style = Paint.Style.FILL
    p.shader = null
    p.xfermode = null
    p.color = withA(col, alpha)
    cv.drawRect(x, y, x + w, y + h, p)
}

private fun SceneRenderer.tokyoRoundRect(
    cv: Canvas, x: Float, y: Float, w: Float, h: Float,
    radius: Float, col: Int, alpha: Float = 1f
) {
    p.style = Paint.Style.FILL
    p.shader = null
    p.xfermode = null
    p.color = withA(col, alpha)
    rf.set(x, y, x + w, y + h)
    cv.drawRoundRect(rf, radius, radius, p)
}

private fun SceneRenderer.tokyoLine(
    cv: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
    col: Int, alpha: Float, width: Float
) {
    p.style = Paint.Style.STROKE
    p.strokeCap = Paint.Cap.ROUND
    p.strokeWidth = max(1f, width * dens)
    p.shader = null
    p.xfermode = null
    p.color = withA(col, alpha)
    cv.drawLine(x1, y1, x2, y2, p)
    p.style = Paint.Style.FILL
}

private fun SceneRenderer.tokyoGlowRect(
    cv: Canvas, x: Float, y: Float, w: Float, h: Float,
    col: Int, alpha: Float
) {
    if (alpha <= 0.01f) return
    p.style = Paint.Style.FILL
    p.shader = null
    p.xfermode = Gfx.ADD
    p.color = withA(col, alpha)
    cv.drawRect(x, y, x + w, y + h, p)
    p.xfermode = null
}

private fun SceneRenderer.tokyoFlicker(seed: Int): Float {
    val wave = 0.86f + 0.14f * sin(lastT * 2.1f + seed * 1.73f)
    // Ogni tanto una insegna cala per un istante, senza lampeggiare in modo nervoso.
    val dip = if (sin(lastT * 0.37f + seed * 2.91f) > 0.965f) 0.45f else 1f
    return wave * dip
}

/** Disegna l'intera città di Tokyo dietro la strada. */
internal fun SceneRenderer.drawTokyo(cv: Canvas, cfg: Config) {
    val state = tokyoState()
    p.shader = null
    p.xfermode = null
    p.style = Paint.Style.FILL

    tokyoDrawFuji(cv)
    tokyoDrawRainbowBridge(cv)
    tokyoDrawLayer(cv, cfg, far, scroll * 0.025f, layerCol(0x8E9BB8, 0x1D2148, 0.42f), 0, 300)
    tokyoDrawTokyoTower(cv)
    tokyoDrawSkytree(cv)
    drawHaze(cv)
    tokyoDrawLayer(cv, cfg, mid, scroll * 0.085f, layerCol(0x69739B, 0x171A3D, 0.24f), 1, 400)
    tokyoDrawSensoji(cv, state)
    tokyoDrawLayer(cv, cfg, near, scroll * 0.19f, layerCol(0x4B527A, 0x11142E, 0.10f), 2, 500)
    tokyoDrawHarbor(cv)
    tokyoDrawRail(cv)
    tokyoDrawTrain(cv)
    tokyoDrawStreetFurniture(cv, cfg, state)
    if (state.sakura) tokyoDrawSakuraBranches(cv)
    if (state.sakura || state.autumnLeaves) {
        tokyoDrawFallingLeaves(cv, cfg, sakura = state.sakura, foreground = false)
    }

    p.shader = null
    p.xfermode = null
    p.style = Paint.Style.FILL
    p.textAlign = Paint.Align.LEFT
}

/**
 * Elementi di Tokyo sopra l'asfalto ma dietro l'auto principale:
 * traffico della corsia lontana, strisce, tenji, scie e riflessi neon.
 */
internal fun SceneRenderer.drawTokyoForeground(cv: Canvas, cfg: Config) {
    val state = tokyoState()
    tokyoDrawCrosswalkAndTenji(cv)
    tokyoDrawNeonReflections(cv, cfg)
    tokyoDrawTraffic(cv, cfg)
    tokyoDrawLightTrails(cv, cfg)
    if (state.sakura || state.autumnLeaves) {
        tokyoDrawFallingLeaves(cv, cfg, sakura = state.sakura, foreground = true)
    }
    p.shader = null
    p.xfermode = null
    p.style = Paint.Style.FILL
    p.textAlign = Paint.Align.LEFT
}

private fun SceneRenderer.tokyoDrawFuji(cv: Canvas) {
    var visibility = (1f - cover * 1.45f).coerceIn(0f, 1f)
    if (wx == Weather.FOG || wx == Weather.RAIN || wx == Weather.THUNDERSTORM || wx == Weather.HAIL) {
        visibility *= 0.18f
    } else if (wx == Weather.DRIZZLE || wx == Weather.SNOW) {
        visibility *= 0.45f
    }
    if (visibility <= 0.02f) return

    val cx = W * 0.43f - scroll * 0.004f % (W * 0.08f)
    val peakY = baseY - H * 0.485f
    val footY = baseY + H * 0.015f
    val halfW = W * 0.62f
    val twilight = (1f - abs(night - 0.48f) * 2f).coerceIn(0f, 1f)
    var body = lerpC(0x7E93B4, 0x111A38, night)
    body = lerpC(body, 0x6E5A8E, twilight * 0.28f)
    body = lerpC(body, gray(body), cover * 0.45f)
    var snow = lerpC(0xFFFFFF, 0x8FA3C8, night * 0.72f)
    snow = lerpC(snow, 0xFFB7C9, twilight * 0.55f)

    p.style = Paint.Style.FILL
    p.shader = null
    p.xfermode = null
    p.color = withA(body, 0.88f * visibility)
    path.reset()
    path.moveTo(cx - halfW, footY)
    path.quadTo(cx - halfW * 0.46f, baseY - H * 0.20f, cx - W * 0.075f, peakY + H * 0.018f)
    path.lineTo(cx + W * 0.075f, peakY + H * 0.018f)
    path.quadTo(cx + halfW * 0.46f, baseY - H * 0.20f, cx + halfW, footY)
    path.close()
    cv.drawPath(path, p)

    // Versante destro in ombra.
    p.color = withA(0x000000, 0.16f * visibility)
    path.reset()
    path.moveTo(cx, peakY + H * 0.012f)
    path.lineTo(cx + W * 0.075f, peakY + H * 0.018f)
    path.quadTo(cx + halfW * 0.46f, baseY - H * 0.20f, cx + halfW, footY)
    path.lineTo(cx, footY)
    path.close()
    cv.drawPath(path, p)

    // Cima innevata con bordo irregolare.
    p.color = withA(snow, 0.96f * visibility)
    path.reset()
    path.moveTo(cx - W * 0.118f, peakY + H * 0.082f)
    path.lineTo(cx - W * 0.075f, peakY + H * 0.018f)
    path.lineTo(cx + W * 0.075f, peakY + H * 0.018f)
    path.lineTo(cx + W * 0.118f, peakY + H * 0.082f)
    path.lineTo(cx + W * 0.070f, peakY + H * 0.068f)
    path.lineTo(cx + W * 0.035f, peakY + H * 0.092f)
    path.lineTo(cx, peakY + H * 0.070f)
    path.lineTo(cx - W * 0.038f, peakY + H * 0.094f)
    path.lineTo(cx - W * 0.072f, peakY + H * 0.066f)
    path.close()
    cv.drawPath(path, p)
}

private fun SceneRenderer.tokyoDrawLayer(
    cv: Canvas,
    cfg: Config,
    list: ArrayList<SceneRenderer.Bld>,
    off: Float,
    col: Int,
    level: Int,
    idBase: Int
) {
    val tile = W * TILE
    val bottom = baseY + H * 0.02f
    val darkSide = shade(col, 0.78f)
    val roofCol = shade(col, 1.12f)
    val windowAlpha = (0.10f + 0.88f * night + 0.18f * cover).coerceAtMost(1f)
    val dayWindowAlpha = (1f - night * 1.5f).coerceIn(0f, 1f) * 0.42f

    for (i in 0 until list.size) {
        val b = list[i]
        val bw = b.w * W * if (level == 2) 1.08f else 1f
        val px = fmod(b.x * W - off, tile) - W * 0.15f
        if (px > W || px + bw < 0f) continue
        val heightScale = when (level) {
            0 -> 1.18f
            1 -> 1.08f
            else -> 0.92f
        }
        val bh = b.h * H * heightScale
        val y0 = baseY - bh
        val seed = hash(idBase + i, level, 17)

        // Corpo dell'edificio e lato in ombra.
        tokyoRect(cv, px, y0, bw, bottom - y0, col)
        tokyoRect(cv, px + bw * 0.76f, y0, bw * 0.24f, bottom - y0, darkSide)
        tokyoRect(cv, px, y0, bw, max(1.5f, 2f * dens), roofCol, 0.75f)

        // Tetti, antenne, serbatoi e unità esterne.
        when (b.tier) {
            0 -> {
                tokyoRect(cv, px + bw * 0.14f, y0 - H * 0.010f, bw * 0.72f, H * 0.010f, col)
                if (seed % 3 == 0) {
                    tokyoLine(cv, px + bw * 0.5f, y0 - H * 0.010f, px + bw * 0.5f, y0 - H * 0.045f, col, 0.9f, 2f)
                    if (night > 0.2f) {
                        val blink = if ((lastT * 1.1f + i).toInt() % 2 == 0) 1f else 0.25f
                        p.color = withA(0xFF3B30, night * blink)
                        cv.drawCircle(px + bw * 0.5f, y0 - H * 0.046f, 2.2f * dens, p)
                    }
                }
            }
            1 -> {
                tokyoRect(cv, px + bw * 0.20f, y0 - H * 0.018f, bw * 0.42f, H * 0.018f, shade(col, 0.92f))
                tokyoRect(cv, px + bw * 0.66f, y0 - H * 0.012f, bw * 0.20f, H * 0.012f, shade(col, 0.86f))
            }
            2 -> {
                path.reset()
                path.moveTo(px, y0)
                path.lineTo(px + bw * 0.5f, y0 - H * 0.026f)
                path.lineTo(px + bw, y0)
                path.close()
                p.color = op(shade(col, 0.90f))
                cv.drawPath(path, p)
            }
            else -> {
                tokyoRect(cv, px + bw * 0.34f, y0 - H * 0.030f, bw * 0.32f, H * 0.030f, col)
                tokyoLine(cv, px + bw * 0.5f, y0 - H * 0.030f, px + bw * 0.5f, y0 - H * 0.052f, col, 0.85f, 1.6f)
            }
        }
        if (wx == Weather.SNOW) {
            tokyoRect(cv, px, y0 - H * 0.002f, bw, H * 0.004f, 0xFFFFFF, 0.55f * wi)
        }

        // Finestre: più rade a qualità bassa e nel livello lontano.
        val cols = max(2, (bw / (W * if (level == 0) 0.024f else 0.020f)).toInt())
        val rowH = H * if (level == 0) 0.016f else 0.014f
        val rows = max(1, (bh / rowH).toInt() - 1)
        val colW = bw / cols
        val step = when {
            cfg.quality == 2 && level == 0 -> 2
            cfg.quality == 2 -> 1
            else -> 1
        }
        var row = 1
        while (row <= rows) {
            var c = 0
            while (c < cols) {
                val h = hash(idBase + i, row, c)
                val wx0 = px + c * colW + colW * 0.30f
                val wy0 = y0 + row * rowH + rowH * 0.28f
                if (dayWindowAlpha > 0.03f && h % 100 < 30) {
                    tokyoRect(cv, wx0, wy0, colW * 0.36f, rowH * 0.30f, shade(col, 0.55f), dayWindowAlpha)
                }
                if (h % 100 < if (level == 0) 22 else 30) {
                    val wc = when ((h shr 8) % 7) {
                        0 -> 0x9FE8FF
                        1 -> 0xFFB7D9
                        2 -> 0xB8FFD8
                        else -> 0xFFE0A3
                    }
                    val slowOff = (h shr 12) % 17 == 0 && ((lastT * 0.18f).toInt() + (h shr 4)) % 6 < 2
                    if (!slowOff) {
                        tokyoRect(
                            cv, wx0, wy0, colW * 0.36f, rowH * 0.30f, wc,
                            windowAlpha * if (level == 0) 0.72f else 0.95f
                        )
                    }
                }
                c += step
            }
            row += if (cfg.quality == 2 && level == 0) 2 else 1
        }

        if (level > 0) {
            tokyoDrawBuildingSigns(cv, cfg, px, y0, bw, bh, seed, level)
        }
        if (level == 2) {
            tokyoDrawStorefront(cv, px, bw, seed)
        }
    }
}

private fun SceneRenderer.tokyoDrawBuildingSigns(
    cv: Canvas,
    cfg: Config,
    px: Float,
    y0: Float,
    bw: Float,
    bh: Float,
    seed: Int,
    level: Int
) {
    val signChance = when {
        cfg.quality == 2 -> 42
        cfg.quality == 1 -> 62
        else -> 78
    }
    if (seed % 100 >= signChance) return

    val neon = TOKYO_SIGN_COLORS[(seed shr 4) % TOKYO_SIGN_COLORS.size]
    val flicker = tokyoFlicker(seed)
    val glowAlpha = night * flicker * (0.16f + 0.10f * wetness)
    val panelCol = lerpC(0xE8E4DA, 0x090B1E, night)
    val textCol = lerpC(shade(neon, 0.72f), neon, night)

    // Insegna verticale, tipica dei palazzi stretti.
    val signW = min(W * 0.052f, bw * 0.42f)
    val signH = min(bh * 0.58f, H * 0.19f)
    val signX = px + bw * if ((seed shr 7) % 2 == 0) 0.08f else 0.58f
    val signY = y0 + bh * 0.10f
    if (signH > H * 0.055f) {
        tokyoGlowRect(cv, signX - 7f * dens, signY - 7f * dens, signW + 14f * dens, signH + 14f * dens, neon, glowAlpha)
        tokyoRoundRect(cv, signX, signY, signW, signH, 5f * dens, panelCol, 0.96f)
        p.style = Paint.Style.STROKE
        p.strokeWidth = max(1.2f, 2.2f * dens)
        p.color = withA(neon, 0.28f + 0.72f * night * flicker)
        rf.set(signX, signY, signX + signW, signY + signH)
        cv.drawRoundRect(rf, 5f * dens, 5f * dens, p)
        p.style = Paint.Style.FILL

        val chars = TOKYO_VERTICAL_SIGNS[(seed shr 9) % TOKYO_VERTICAL_SIGNS.size]
        p.textAlign = Paint.Align.CENTER
        p.isFakeBoldText = true
        p.textSize = min(signW * 0.68f, signH / (chars.size + 0.45f))
        p.color = withA(textCol, 0.55f + 0.45f * night * flicker)
        val startY = signY + signH * 0.5f - (chars.size - 1) * p.textSize * 0.58f + p.textSize * 0.36f
        for (j in chars.indices) {
            cv.drawText(chars[j], signX + signW * 0.5f, startY + j * p.textSize * 1.16f, p)
        }
        p.isFakeBoldText = false
        p.textAlign = Paint.Align.LEFT
    }

    // Cartellone orizzontale su alcuni edifici del livello medio.
    if (level == 1 && (seed shr 11) % 3 == 0 && bw > W * 0.055f) {
        val boardW = bw * 0.86f
        val boardH = H * 0.034f
        val boardX = px + bw * 0.07f
        val boardY = y0 + bh * 0.16f
        val boardNeon = TOKYO_SIGN_COLORS[(seed shr 13) % TOKYO_SIGN_COLORS.size]
        tokyoGlowRect(cv, boardX - 6f * dens, boardY - 6f * dens, boardW + 12f * dens, boardH + 12f * dens, boardNeon, glowAlpha * 0.8f)
        tokyoRoundRect(cv, boardX, boardY, boardW, boardH, 4f * dens, panelCol, 0.96f)
        p.style = Paint.Style.STROKE
        p.strokeWidth = max(1f, 1.8f * dens)
        p.color = withA(boardNeon, 0.30f + 0.70f * night * flicker)
        rf.set(boardX, boardY, boardX + boardW, boardY + boardH)
        cv.drawRoundRect(rf, 4f * dens, 4f * dens, p)
        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER
        p.isFakeBoldText = true
        p.textSize = boardH * 0.58f
        p.color = withA(lerpC(shade(boardNeon, 0.70f), boardNeon, night), 0.55f + 0.45f * night * flicker)
        cv.drawText(
            TOKYO_BILLBOARDS[(seed shr 15) % TOKYO_BILLBOARDS.size],
            boardX + boardW * 0.5f,
            boardY + boardH * 0.72f,
            p
        )
        p.isFakeBoldText = false
        p.textAlign = Paint.Align.LEFT
    }
}

private fun SceneRenderer.tokyoDrawStorefront(cv: Canvas, px: Float, bw: Float, seed: Int) {
    val shopH = H * 0.052f
    val shopY = baseY - shopH
    val warm = lerpC(0xFFE2B0, 0xFFB85C, night)
    val cool = lerpC(0xDFF4FF, 0x9FE8FF, night)

    // Vetrine calde e tende.
    tokyoRect(cv, px + bw * 0.06f, shopY, bw * 0.88f, shopH, lerpC(0x4A4038, 0x1B1220, night), 0.96f)
    tokyoRect(cv, px + bw * 0.10f, shopY + shopH * 0.24f, bw * 0.34f, shopH * 0.58f, warm, 0.28f + 0.62f * lightsOn)
    tokyoRect(cv, px + bw * 0.52f, shopY + shopH * 0.24f, bw * 0.34f, shopH * 0.58f, cool, 0.22f + 0.58f * lightsOn)
    val awning = TOKYO_SIGN_COLORS[(seed shr 5) % TOKYO_SIGN_COLORS.size]
    path.reset()
    path.moveTo(px + bw * 0.04f, shopY + shopH * 0.18f)
    path.lineTo(px + bw * 0.96f, shopY + shopH * 0.18f)
    path.lineTo(px + bw * 0.90f, shopY + shopH * 0.34f)
    path.lineTo(px + bw * 0.10f, shopY + shopH * 0.34f)
    path.close()
    p.color = withA(lerpC(shade(awning, 0.72f), awning, night * 0.55f), 0.96f)
    cv.drawPath(path, p)

    when (seed % 4) {
        0 -> {
            // Lanterne rosse da izakaya e tendina noren.
            for (j in 0 until 3) {
                val lx = px + bw * (0.22f + j * 0.28f)
                val ly = shopY - H * 0.012f
                tokyoLine(cv, lx, shopY - H * 0.026f, lx, ly - H * 0.010f, 0x2A1A1A, 0.8f, 1.4f)
                p.color = withA(0xE5392E, 0.55f + 0.45f * lightsOn)
                rf.set(lx - W * 0.014f, ly - H * 0.011f, lx + W * 0.014f, ly + H * 0.011f)
                cv.drawOval(rf, p)
                p.color = withA(0xFFE8C8, 0.75f * lightsOn)
                cv.drawCircle(lx, ly, 2.2f * dens, p)
                if (night > 0.1f) {
                    p.xfermode = Gfx.ADD
                    p.color = withA(0xFF5A3C, 0.18f * night)
                    cv.drawCircle(lx, ly, W * 0.030f, p)
                    p.xfermode = null
                }
            }
            for (j in 0 until 4) {
                tokyoRect(
                    cv, px + bw * (0.18f + j * 0.17f), shopY + shopH * 0.34f,
                    bw * 0.13f, shopH * 0.34f, 0x243B6B, 0.92f
                )
            }
        }
        1 -> {
            // Distributori automatici bianco-azzurri.
            for (j in 0 until 2) {
                val vx = px + bw * (0.16f + j * 0.42f)
                val vw = bw * 0.30f
                val vh = shopH * 0.86f
                val vy = baseY - vh
                tokyoGlowRect(cv, vx - 4f * dens, vy - 4f * dens, vw + 8f * dens, vh + 8f * dens, 0x9FE8FF, 0.13f * night)
                tokyoRoundRect(cv, vx, vy, vw, vh, 3f * dens, lerpC(0xE8F4FF, 0xBFE9FF, night), 0.97f)
                tokyoRect(cv, vx + vw * 0.12f, vy + vh * 0.12f, vw * 0.58f, vh * 0.52f, 0x18324A, 0.92f)
                for (r in 0 until 3) {
                    for (c in 0 until 3) {
                        val col = TOKYO_SIGN_COLORS[(seed + r * 3 + c) % TOKYO_SIGN_COLORS.size]
                        tokyoRect(
                            cv, vx + vw * (0.17f + c * 0.17f), vy + vh * (0.18f + r * 0.16f),
                            vw * 0.10f, vh * 0.09f, col, 0.55f + 0.40f * lightsOn
                        )
                    }
                }
                tokyoRect(cv, vx + vw * 0.78f, vy + vh * 0.16f, vw * 0.10f, vh * 0.34f, 0x334155, 0.9f)
                tokyoRect(cv, vx + vw * 0.14f, vy + vh * 0.74f, vw * 0.52f, vh * 0.12f, 0x334155, 0.9f)
            }
        }
        2 -> {
            // Insegna bassa e menu illuminato.
            val neon = TOKYO_SIGN_COLORS[(seed shr 8) % TOKYO_SIGN_COLORS.size]
            tokyoGlowRect(cv, px + bw * 0.12f, shopY - H * 0.020f, bw * 0.76f, H * 0.018f, neon, 0.16f * night)
            tokyoRoundRect(cv, px + bw * 0.14f, shopY - H * 0.018f, bw * 0.72f, H * 0.016f, 3f * dens, lerpC(0xF2EEE4, 0x0A0C22, night), 0.97f)
            p.textAlign = Paint.Align.CENTER
            p.isFakeBoldText = true
            p.textSize = H * 0.011f
            p.color = withA(lerpC(shade(neon, 0.7f), neon, night), 0.65f + 0.35f * night)
            cv.drawText(TOKYO_BILLBOARDS[(seed shr 10) % TOKYO_BILLBOARDS.size], px + bw * 0.5f, shopY - H * 0.006f, p)
            p.isFakeBoldText = false
            p.textAlign = Paint.Align.LEFT
        }
        else -> {
            // Porta scorrevole e piccola lanterna singola.
            tokyoRect(cv, px + bw * 0.38f, shopY + shopH * 0.28f, bw * 0.24f, shopH * 0.72f, 0x2B2118, 0.96f)
            p.color = withA(0xE5392E, 0.55f + 0.45f * lightsOn)
            rf.set(px + bw * 0.78f, shopY - H * 0.018f, px + bw * 0.94f, shopY + H * 0.004f)
            cv.drawOval(rf, p)
        }
    }
}

private fun SceneRenderer.tokyoDrawTokyoTower(cv: Canvas) {
    val period = W * 2.75f
    val cx = fmod(W * 0.78f - scroll * 0.028f, period) - W * 0.55f
    val h = H * 0.43f
    val w = W * 0.17f
    if (cx < -w || cx > W + w) return
    val base = baseY + H * 0.01f
    val topY = base - h
    val col = lerpC(0xD94F30, 0xFF6A2A, night)
    val alpha = 0.72f + 0.28f * night

    if (night > 0.08f) {
        p.xfermode = Gfx.ADD
        p.color = withA(0xFF6A2A, 0.10f * night)
        cv.drawCircle(cx, base - h * 0.55f, w * 0.85f, p)
        p.xfermode = null
    }
    // Gambe curve e traliccio.
    tokyoLine(cv, cx - w * 0.48f, base, cx - w * 0.08f, topY + h * 0.10f, col, alpha, 4f)
    tokyoLine(cv, cx + w * 0.48f, base, cx + w * 0.08f, topY + h * 0.10f, col, alpha, 4f)
    tokyoLine(cv, cx - w * 0.30f, base, cx - w * 0.04f, topY + h * 0.12f, shade(col, 0.82f), alpha * 0.8f, 2.4f)
    tokyoLine(cv, cx + w * 0.30f, base, cx + w * 0.04f, topY + h * 0.12f, shade(col, 0.82f), alpha * 0.8f, 2.4f)
    for (i in 0 until 9) {
        val t0 = i / 9f
        val t1 = (i + 1) / 9f
        val y0 = base - h * (0.08f + t0 * 0.78f)
        val y1 = base - h * (0.08f + t1 * 0.78f)
        val half0 = w * (0.46f - t0 * 0.34f)
        val half1 = w * (0.46f - t1 * 0.34f)
        tokyoLine(cv, cx - half0, y0, cx + half0, y0, col, alpha * 0.85f, 2f)
        tokyoLine(cv, cx - half0, y0, cx + half1, y1, col, alpha * 0.62f, 1.5f)
        tokyoLine(cv, cx + half0, y0, cx - half1, y1, col, alpha * 0.62f, 1.5f)
    }
    // Doppia piattaforma e antenna.
    tokyoRoundRect(cv, cx - w * 0.34f, base - h * 0.62f, w * 0.68f, h * 0.055f, 4f * dens, shade(col, 0.88f), alpha)
    tokyoRoundRect(cv, cx - w * 0.22f, base - h * 0.86f, w * 0.44f, h * 0.045f, 4f * dens, shade(col, 0.92f), alpha)
    for (i in 0 until 7) {
        tokyoRect(cv, cx - w * 0.27f + i * w * 0.09f, base - h * 0.605f, w * 0.045f, h * 0.026f, 0xFFE2A3, 0.25f + 0.75f * lightsOn)
    }
    tokyoLine(cv, cx, base - h * 0.86f, cx, topY, col, alpha, 3f)
    p.color = withA(0xFF3B30, 0.35f + 0.65f * night * (0.55f + 0.45f * sin(lastT * 2.4f)))
    cv.drawCircle(cx, topY, 3f * dens, p)
}

private fun SceneRenderer.tokyoDrawSkytree(cv: Canvas) {
    val period = W * 3.15f
    val cx = fmod(W * 1.72f - scroll * 0.022f, period) - W * 0.72f
    val h = H * 0.54f
    val w = W * 0.105f
    if (cx < -w || cx > W + w) return
    val base = baseY + H * 0.01f
    val topY = base - h
    val phase = fmod(lastT * 0.035f, 3f)
    val lightCol = when {
        phase < 1f -> lerpC(0x59D4FF, 0x9B6BFF, phase)
        phase < 2f -> lerpC(0x9B6BFF, 0xFFC857, phase - 1f)
        else -> lerpC(0xFFC857, 0x59D4FF, phase - 2f)
    }
    val body = lerpC(0xB9C4D6, shade(lightCol, 0.72f), night * 0.75f)
    val alpha = 0.68f + 0.32f * night

    if (night > 0.08f) {
        p.xfermode = Gfx.ADD
        p.color = withA(lightCol, 0.09f * night)
        cv.drawCircle(cx, base - h * 0.58f, w * 1.15f, p)
        p.xfermode = null
    }
    tokyoLine(cv, cx - w * 0.48f, base, cx - w * 0.07f, topY + h * 0.10f, body, alpha, 3.2f)
    tokyoLine(cv, cx + w * 0.48f, base, cx + w * 0.07f, topY + h * 0.10f, body, alpha, 3.2f)
    tokyoLine(cv, cx, base, cx, topY + h * 0.08f, body, alpha * 0.55f, 1.8f)
    for (i in 0 until 11) {
        val t0 = i / 11f
        val t1 = (i + 1) / 11f
        val y0 = base - h * (0.05f + t0 * 0.82f)
        val y1 = base - h * (0.05f + t1 * 0.82f)
        val half0 = w * (0.47f - t0 * 0.36f)
        val half1 = w * (0.47f - t1 * 0.36f)
        tokyoLine(cv, cx - half0, y0, cx + half0, y0, body, alpha * 0.72f, 1.6f)
        tokyoLine(cv, cx - half0, y0, cx + half1, y1, body, alpha * 0.48f, 1.2f)
        tokyoLine(cv, cx + half0, y0, cx - half1, y1, body, alpha * 0.48f, 1.2f)
    }
    tokyoRoundRect(cv, cx - w * 0.34f, base - h * 0.66f, w * 0.68f, h * 0.040f, 5f * dens, body, alpha)
    tokyoRoundRect(cv, cx - w * 0.25f, base - h * 0.84f, w * 0.50f, h * 0.034f, 5f * dens, body, alpha)
    tokyoLine(cv, cx, base - h * 0.84f, cx, topY, lightCol, alpha, 2.6f)
    p.color = withA(lightCol, 0.45f + 0.55f * night)
    cv.drawCircle(cx, topY, 3f * dens, p)
}

private fun SceneRenderer.tokyoDrawRainbowBridge(cv: Canvas) {
    val period = W * 3.45f
    val x = fmod(W * 1.35f - scroll * 0.018f, period) - W * 0.95f
    val w = W * 0.78f
    if (x > W || x + w < 0f) return
    val deckY = baseY - H * 0.075f
    val towerH = H * 0.155f
    val col = lerpC(0xD8DEE8, 0x8FA8D8, night)
    val alpha = 0.55f + 0.45f * night

    tokyoRect(cv, x, deckY, w, H * 0.008f, col, alpha)
    for (i in 0 until 2) {
        val tx = x + w * if (i == 0) 0.28f else 0.72f
        tokyoRect(cv, tx - W * 0.008f, deckY - towerH, W * 0.016f, towerH, col, alpha)
        tokyoRect(cv, tx - W * 0.020f, deckY - towerH * 0.72f, W * 0.040f, H * 0.006f, col, alpha)
        tokyoRect(cv, tx - W * 0.020f, deckY - towerH * 0.38f, W * 0.040f, H * 0.006f, col, alpha)
    }
    // Cavi principali e tiranti.
    p.style = Paint.Style.STROKE
    p.strokeWidth = max(1.2f, 2f * dens)
    p.color = withA(col, alpha * 0.9f)
    path.reset()
    path.moveTo(x, deckY)
    path.quadTo(x + w * 0.28f, deckY - towerH * 1.02f, x + w * 0.28f, deckY - towerH)
    path.quadTo(x + w * 0.50f, deckY - towerH * 0.42f, x + w * 0.72f, deckY - towerH)
    path.quadTo(x + w * 0.72f, deckY - towerH * 1.02f, x + w, deckY)
    cv.drawPath(path, p)
    p.style = Paint.Style.FILL
    for (i in 0 until 13) {
        val t = i / 12f
        val lx = x + w * t
        val cableY = deckY - towerH * (0.18f + 0.62f * sin(t * 3.14159f))
        tokyoLine(cv, lx, cableY, lx, deckY, col, alpha * 0.42f, 1f)
        if (night > 0.08f) {
            val c = TOKYO_SIGN_COLORS[i % TOKYO_SIGN_COLORS.size]
            p.color = withA(c, night * 0.9f)
            cv.drawCircle(lx, deckY - H * 0.004f, 2.1f * dens, p)
        }
    }
}

private fun SceneRenderer.tokyoDrawSensoji(cv: Canvas, state: TokyoSeasonalState) {
    val period = W * 3.35f
    val x = fmod(W * 2.05f - scroll * 0.11f, period) - W * 0.72f
    val w = W * 0.54f
    if (x > W || x + w < 0f) return
    val base = baseY + H * 0.012f
    val gateH = H * 0.205f
    val gateY = base - gateH
    val red = lerpC(0xC63A2E, 0xE64A32, night * 0.55f)
    val roof = lerpC(0x4A4F5C, 0x232636, night)

    if (state.hatsumode && night > 0.08f) {
        p.xfermode = Gfx.ADD
        p.color = withA(0xFFC857, 0.13f * night)
        cv.drawCircle(x + w * 0.5f, gateY + gateH * 0.48f, w * 0.52f, p)
        p.xfermode = null
    }

    // Pagoda a cinque piani dietro il portale.
    val pagX = x + w * 0.08f
    val pagW = w * 0.24f
    val pagBase = base
    val pagH = H * 0.30f
    tokyoRect(cv, pagX + pagW * 0.38f, pagBase - pagH, pagW * 0.24f, pagH, shade(red, 0.82f), 0.96f)
    for (i in 0 until 5) {
        val t = i / 5f
        val rw = pagW * (1.05f - t * 0.42f)
        val ry = pagBase - pagH * (0.18f + t * 0.76f)
        path.reset()
        path.moveTo(pagX + pagW * 0.5f - rw * 0.5f, ry)
        path.lineTo(pagX + pagW * 0.5f, ry - H * 0.020f)
        path.lineTo(pagX + pagW * 0.5f + rw * 0.5f, ry)
        path.lineTo(pagX + pagW * 0.5f + rw * 0.36f, ry + H * 0.008f)
        path.lineTo(pagX + pagW * 0.5f - rw * 0.36f, ry + H * 0.008f)
        path.close()
        p.color = op(roof)
        cv.drawPath(path, p)
        if (night > 0.1f) {
            tokyoRect(cv, pagX + pagW * 0.43f, ry + H * 0.010f, pagW * 0.14f, H * 0.014f, 0xFFE2A3, night * 0.9f)
        }
    }
    tokyoLine(cv, pagX + pagW * 0.5f, pagBase - pagH, pagX + pagW * 0.5f, pagBase - pagH - H * 0.035f, 0xD8A84A, 0.95f, 2.4f)

    // Kaminarimon: tetto, pilastri e grande lanterna centrale.
    val gx = x + w * 0.30f
    val gw = w * 0.62f
    path.reset()
    path.moveTo(gx - gw * 0.08f, gateY + gateH * 0.20f)
    path.lineTo(gx + gw * 0.5f, gateY)
    path.lineTo(gx + gw * 1.08f, gateY + gateH * 0.20f)
    path.lineTo(gx + gw * 0.92f, gateY + gateH * 0.30f)
    path.lineTo(gx + gw * 0.08f, gateY + gateH * 0.30f)
    path.close()
    p.color = op(roof)
    cv.drawPath(path, p)
    tokyoRect(cv, gx, gateY + gateH * 0.28f, gw, gateH * 0.10f, red)
    tokyoRect(cv, gx + gw * 0.05f, gateY + gateH * 0.34f, gw * 0.11f, gateH * 0.66f, red)
    tokyoRect(cv, gx + gw * 0.84f, gateY + gateH * 0.34f, gw * 0.11f, gateH * 0.66f, red)
    tokyoRect(cv, gx + gw * 0.05f, base - gateH * 0.10f, gw * 0.90f, gateH * 0.035f, shade(red, 0.82f))
    val lanternCx = gx + gw * 0.5f
    val lanternCy = gateY + gateH * 0.55f
    if (night > 0.08f) {
        p.xfermode = Gfx.ADD
        p.color = withA(0xFF5A3C, 0.20f * night)
        cv.drawCircle(lanternCx, lanternCy, gw * 0.24f, p)
        p.xfermode = null
    }
    p.color = withA(0xD9362B, 0.72f + 0.28f * lightsOn)
    rf.set(lanternCx - gw * 0.16f, lanternCy - gateH * 0.17f, lanternCx + gw * 0.16f, lanternCy + gateH * 0.17f)
    cv.drawOval(rf, p)
    p.style = Paint.Style.STROKE
    p.strokeWidth = max(1f, 1.6f * dens)
    p.color = withA(0x7A1E18, 0.65f)
    for (i in -2..2) {
        val lx = lanternCx + i * gw * 0.055f
        cv.drawLine(lx, lanternCy - gateH * 0.16f, lx, lanternCy + gateH * 0.16f, p)
    }
    p.style = Paint.Style.FILL
    p.textAlign = Paint.Align.CENTER
    p.isFakeBoldText = true
    p.textSize = gw * 0.13f
    p.color = withA(0x1A0E0E, 0.88f)
    cv.drawText("雷", lanternCx, lanternCy + p.textSize * 0.36f, p)
    p.isFakeBoldText = false
    p.textAlign = Paint.Align.LEFT

    if (state.hatsumode) {
        for (i in 0 until 5) {
            val lx = gx + gw * (0.08f + i * 0.21f)
            val ly = gateY + gateH * 0.36f
            p.color = withA(0xFFB84A, 0.55f + 0.45f * lightsOn)
            rf.set(lx - W * 0.012f, ly - H * 0.010f, lx + W * 0.012f, ly + H * 0.010f)
            cv.drawOval(rf, p)
        }
    }
}

private fun SceneRenderer.tokyoDrawHarbor(cv: Canvas) {
    val period = W * 3.85f
    val x = fmod(W * 2.85f - scroll * 0.16f, period) - W * 1.02f
    val w = W * 0.82f
    if (x > W || x + w < 0f) return
    val base = baseY + H * 0.012f
    val waterY = base - H * 0.082f

    // Apertura della baia tra i palazzi vicini.
    path.reset()
    path.moveTo(x, base)
    path.lineTo(x + w * 0.04f, base - H * 0.24f)
    path.lineTo(x + w * 0.96f, base - H * 0.24f)
    path.lineTo(x + w, base)
    path.close()
    p.color = withA(lerpC(0x9FC4DE, 0x101A3E, night), 0.88f)
    cv.drawPath(path, p)

    // Vulcano roccioso con fumo.
    val vx = x + w * 0.30f
    val vBase = waterY + H * 0.012f
    val vPeak = base - H * 0.255f
    val rock = lerpC(0x6E5A52, 0x2A2448, night)
    path.reset()
    path.moveTo(vx - w * 0.30f, vBase)
    path.lineTo(vx - w * 0.13f, base - H * 0.17f)
    path.lineTo(vx - w * 0.055f, vPeak)
    path.lineTo(vx + w * 0.055f, vPeak)
    path.lineTo(vx + w * 0.14f, base - H * 0.165f)
    path.lineTo(vx + w * 0.31f, vBase)
    path.close()
    p.color = op(rock)
    cv.drawPath(path, p)
    p.color = withA(0x000000, 0.20f)
    path.reset()
    path.moveTo(vx, vPeak)
    path.lineTo(vx + w * 0.055f, vPeak)
    path.lineTo(vx + w * 0.14f, base - H * 0.165f)
    path.lineTo(vx + w * 0.31f, vBase)
    path.lineTo(vx, vBase)
    path.close()
    cv.drawPath(path, p)
    if (night > 0.1f) {
        p.xfermode = Gfx.ADD
        p.color = withA(0x7C4DFF, 0.12f * night)
        cv.drawCircle(vx, vPeak + H * 0.045f, w * 0.20f, p)
        p.xfermode = null
    }
    for (i in 0 until 5) {
        val t = fmod(lastT * 0.055f + i * 0.2f, 1f)
        val sx = vx + sin(lastT * 0.5f + i) * W * 0.012f + wind.screenXNorm * W * 0.035f * t
        val sy = vPeak - H * (0.012f + t * 0.075f)
        val r = W * (0.018f + t * 0.035f)
        p.color = withA(lerpC(0xFFFFFF, 0x9AA8C8, night), (1f - t) * 0.34f * (1f - cover * 0.5f))
        cv.drawCircle(sx, sy, r, p)
    }

    // Acqua, molo e riflessi.
    tokyoRect(cv, x, waterY, w, base - waterY, lerpC(0x2E7FA8, 0x0A1E42, night), 0.96f)
    for (i in 0 until 18) {
        val h = hash(i, 91, 7)
        val lx = x + ((h % 1000) / 1000f) * w
        val ly = waterY + H * (0.010f + ((h shr 10) % 60) / 1000f)
        val len = W * (0.012f + ((h shr 5) % 10) * 0.002f)
        val col = if (night > 0.35f) TOKYO_SIGN_COLORS[i % TOKYO_SIGN_COLORS.size] else 0xFFFFFF
        tokyoRect(cv, lx, ly, len, max(1f, 1.4f * dens), col, 0.18f + 0.42f * night)
    }
    tokyoRect(cv, x + w * 0.48f, base - H * 0.018f, w * 0.52f, H * 0.018f, lerpC(0x8A6A52, 0x2E2438, night))
    for (i in 0 until 6) {
        val lx = x + w * (0.52f + i * 0.085f)
        tokyoLine(cv, lx, base - H * 0.018f, lx, base - H * 0.052f, 0x3A2E2A, 0.9f, 2f)
        p.color = withA(0xFFD890, 0.30f + 0.70f * lightsOn)
        cv.drawCircle(lx, base - H * 0.055f, 2.6f * dens, p)
        if (night > 0.1f) {
            tokyoRect(cv, lx - 1.2f * dens, waterY + H * 0.018f, 2.4f * dens, H * 0.045f, 0xFFD890, 0.28f * night)
        }
    }

    // Galeone generico con vele raccolte.
    val shipX = x + w * 0.50f
    val shipY = waterY + H * 0.018f
    val shipW = w * 0.34f
    val wood = lerpC(0x7A4A2E, 0x3A2430, night)
    path.reset()
    path.moveTo(shipX, shipY)
    path.lineTo(shipX + shipW, shipY)
    path.lineTo(shipX + shipW * 0.88f, shipY + H * 0.030f)
    path.lineTo(shipX + shipW * 0.14f, shipY + H * 0.030f)
    path.close()
    p.color = op(wood)
    cv.drawPath(path, p)
    tokyoRect(cv, shipX + shipW * 0.08f, shipY - H * 0.018f, shipW * 0.84f, H * 0.018f, shade(wood, 1.15f))
    for (i in 0 until 3) {
        val mx = shipX + shipW * (0.28f + i * 0.24f)
        val mh = H * (0.105f - abs(i - 1) * 0.018f)
        tokyoLine(cv, mx, shipY - H * 0.012f, mx, shipY - mh, 0x4A3226, 0.95f, 2.6f)
        tokyoLine(cv, mx - shipW * 0.11f, shipY - mh * 0.78f, mx + shipW * 0.11f, shipY - mh * 0.78f, 0x4A3226, 0.9f, 2f)
        tokyoLine(cv, mx - shipW * 0.09f, shipY - mh * 0.55f, mx + shipW * 0.09f, shipY - mh * 0.55f, 0x4A3226, 0.9f, 2f)
        // Vele raccolte sotto i pennoni.
        path.reset()
        path.moveTo(mx - shipW * 0.10f, shipY - mh * 0.76f)
        path.quadTo(mx, shipY - mh * 0.66f, mx + shipW * 0.10f, shipY - mh * 0.76f)
        path.lineTo(mx + shipW * 0.08f, shipY - mh * 0.70f)
        path.quadTo(mx, shipY - mh * 0.61f, mx - shipW * 0.08f, shipY - mh * 0.70f)
        path.close()
        p.color = withA(lerpC(0xF2E6D0, 0xC8B8D8, night), 0.96f)
        cv.drawPath(path, p)
    }
    for (i in 0 until 6) {
        tokyoRect(cv, shipX + shipW * (0.16f + i * 0.12f), shipY + H * 0.008f, shipW * 0.045f, H * 0.008f, 0xFFE2A3, 0.25f + 0.75f * lightsOn)
    }

    // Faro e piccolo castello/arco mediterraneo generico.
    val lightX = x + w * 0.88f
    tokyoRect(cv, lightX, base - H * 0.105f, W * 0.026f, H * 0.105f, lerpC(0xF2EEE4, 0xC8C4D8, night))
    tokyoRect(cv, lightX, base - H * 0.082f, W * 0.026f, H * 0.016f, 0xD9362B)
    tokyoRect(cv, lightX, base - H * 0.048f, W * 0.026f, H * 0.016f, 0xD9362B)
    tokyoRect(cv, lightX - W * 0.004f, base - H * 0.122f, W * 0.034f, H * 0.018f, 0x2E3448)
    p.color = withA(0xFFF1C8, 0.35f + 0.65f * lightsOn)
    cv.drawCircle(lightX + W * 0.013f, base - H * 0.113f, 3.2f * dens, p)
    if (night > 0.15f) {
        p.xfermode = Gfx.ADD
        p.color = withA(0xFFF1C8, 0.10f * night)
        path.reset()
        path.moveTo(lightX + W * 0.013f, base - H * 0.113f)
        path.lineTo(lightX - W * 0.20f, base - H * 0.075f)
        path.lineTo(lightX - W * 0.20f, base - H * 0.035f)
        path.close()
        cv.drawPath(path, p)
        p.xfermode = null
    }
    val castleX = x + w * 0.76f
    tokyoRect(cv, castleX, base - H * 0.075f, w * 0.10f, H * 0.075f, lerpC(0xE8D8B8, 0x6E5A72, night))
    tokyoRect(cv, castleX + w * 0.018f, base - H * 0.105f, w * 0.035f, H * 0.105f, lerpC(0xE8D8B8, 0x6E5A72, night))
    path.reset()
    path.moveTo(castleX + w * 0.008f, base - H * 0.105f)
    path.lineTo(castleX + w * 0.035f, base - H * 0.132f)
    path.lineTo(castleX + w * 0.062f, base - H * 0.105f)
    path.close()
    p.color = op(lerpC(0xB85A42, 0x5E3448, night))
    cv.drawPath(path, p)
    p.color = withA(0x1E2438, 0.92f)
    rf.set(castleX + w * 0.034f, base - H * 0.040f, castleX + w * 0.066f, base)
    cv.drawArc(rf, 180f, 180f, true, p)
    cv.drawRect(castleX + w * 0.034f, base - H * 0.020f, castleX + w * 0.066f, base, p)
}

private fun SceneRenderer.tokyoDrawRail(cv: Canvas) {
    val railTop = roadY - H * 0.0205f
    val beamH = H * 0.0065f
    val sp = W * 0.39f
    val x0 = fmod(-scroll * 0.35f + W * 0.2f, sp)
    p.style = Paint.Style.FILL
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
    val js = W * 0.09f
    var jx = fmod(-scroll * 0.35f, js)
    while (jx < W) {
        cv.drawRect(jx, railTop, jx + 1.5f * dens, railTop + beamH, p)
        jx += js
    }
}

private fun SceneRenderer.tokyoDrawTrain(cv: Canvas) {
    val railTop = roadY - H * 0.0205f
    val cycle = 42f
    val duration = 13f
    val phase = fmod(lastT + 9f, cycle)
    if (phase >= duration) return
    val carW = W * 0.195f
    val gap = W * 0.008f
    val segs = 5
    val len = segs * carW + (segs - 1) * gap
    val x = -len + (phase / duration) * (W + len)
    val th = H * 0.0197f
    val ty = railTop - th

    for (i in 0 until segs) {
        val sx = x + i * (carW + gap)
        if (sx > W || sx + carW < 0f) continue
        p.color = 0xFF0C0C14.toInt()
        cv.drawRect(sx - gap, ty + th * 0.2f, sx + 1f, railTop, p)
        tokyoRoundRect(cv, sx, ty, carW, th, th * 0.32f, lerpC(0xDDE3EA, 0x8E99B2, night))
        // Banda verde tipo linea urbana e fascia chiara.
        tokyoRect(cv, sx + carW * 0.02f, ty + th * 0.62f, carW * 0.96f, th * 0.18f, 0x2E9E4F, 0.92f)
        tokyoRect(cv, sx + carW * 0.02f, ty + th * 0.80f, carW * 0.96f, th * 0.08f, 0xF2F6F2, 0.88f)
        val winW = W * 0.028f
        val winStep = W * 0.0315f
        val winX = sx + (carW - (5 * winStep - (winStep - winW))) * 0.5f
        for (j in 0 until 5) {
            tokyoRoundRect(
                cv, winX + j * winStep, ty + th * 0.18f, winW, th * 0.34f,
                3f * dens, lerpC(0xBFE4F2, 0xFFE7B0, night), 0.92f
            )
        }
        tokyoRect(cv, sx + carW * 0.02f, ty + th * 0.88f, carW * 0.96f, th * 0.12f, lerpC(0x5A607C, 0x2C3048, night))
    }
    val frontX = x + len
    val lightY = ty + th * 0.70f
    if (night > 0.05f) {
        p.xfermode = Gfx.ADD
        p.color = withA(0xFFF1C8, 0.28f * max(night, 0.25f))
        cv.drawCircle(frontX, lightY, W * 0.035f, p)
        p.color = withA(0xFF3B30, 0.28f * max(night, 0.25f))
        cv.drawCircle(x, lightY, W * 0.028f, p)
        p.xfermode = null
    }
    p.color = 0xFFF4F8FF.toInt()
    cv.drawCircle(frontX - 2f * dens, lightY, 2.5f * dens, p)
    p.color = 0xFFFF4A4A.toInt()
    cv.drawCircle(x + 2f * dens, lightY, 2.5f * dens, p)
}

private fun SceneRenderer.tokyoDrawStreetFurniture(cv: Canvas, cfg: Config, state: TokyoSeasonalState) {
    // Pali elettrici, fili, semafori e cartelli blu.
    val poleSpacing = W * 0.62f
    val pole0 = fmod(-scroll * 0.30f + W * 0.12f, poleSpacing)
    val poleTop = roadY - H * 0.185f
    var k = -1
    while (k * poleSpacing + pole0 < W + poleSpacing) {
        val x = pole0 + k * poleSpacing
        val nextX = x + poleSpacing
        tokyoLine(cv, x, roadY, x, poleTop, lerpC(0x4A4038, 0x171722, night), 0.96f, 4f)
        tokyoLine(cv, x - W * 0.055f, poleTop + H * 0.018f, x + W * 0.055f, poleTop + H * 0.018f, 0x2E2A32, 0.92f, 3f)
        tokyoLine(cv, x - W * 0.042f, poleTop + H * 0.045f, x + W * 0.042f, poleTop + H * 0.045f, 0x2E2A32, 0.88f, 2.4f)
        if (cfg.quality < 2) {
            for (j in 0 until 3) {
                val y = poleTop + H * (0.018f + j * 0.027f)
                p.style = Paint.Style.STROKE
                p.strokeWidth = max(1f, 1.4f * dens)
                p.color = withA(0x11131F, 0.62f)
                path.reset()
                path.moveTo(x, y)
                path.quadTo((x + nextX) * 0.5f, y + H * 0.030f, nextX, y)
                cv.drawPath(path, p)
                p.style = Paint.Style.FILL
            }
        }
        if ((k and 1) == 0) {
            // Semaforo orizzontale.
            val sx = x + W * 0.035f
            val sy = roadY - H * 0.118f
            tokyoLine(cv, x, sy, sx + W * 0.055f, sy, 0x2E3448, 0.95f, 3f)
            tokyoRoundRect(cv, sx, sy - H * 0.011f, W * 0.062f, H * 0.022f, 4f * dens, 0x151824, 0.97f)
            val phase = ((lastT / 4f).toInt() + k) % 3
            val cols = TOKYO_TRAFFIC_COLORS
            for (j in 0 until 3) {
                val on = phase == j
                p.color = withA(cols[j], if (on) 0.95f else 0.22f)
                cv.drawCircle(sx + W * (0.014f + j * 0.018f), sy, 3.4f * dens, p)
                if (on && night > 0.1f) {
                    p.xfermode = Gfx.ADD
                    p.color = withA(cols[j], 0.20f * night)
                    cv.drawCircle(sx + W * (0.014f + j * 0.018f), sy, W * 0.018f, p)
                    p.xfermode = null
                }
            }
        } else {
            // Cartello stradale blu con ideogramma generico.
            val sx = x + W * 0.018f
            val sy = roadY - H * 0.132f
            tokyoRoundRect(cv, sx, sy, W * 0.052f, H * 0.034f, 3f * dens, 0x1450A0, 0.96f)
            p.textAlign = Paint.Align.CENTER
            p.isFakeBoldText = true
            p.textSize = H * 0.018f
            p.color = withA(0xFFFFFF, 0.92f)
            cv.drawText(if ((k and 2) == 0) "駅" else "出口", sx + W * 0.026f, sy + H * 0.024f, p)
            p.isFakeBoldText = false
            p.textAlign = Paint.Align.LEFT
        }
        k++
    }

    // Alberi lungo la strada: ciliegi, foglie rosse, illuminazioni o rami spogli.
    val treeSpacing = W * 0.47f
    val tree0 = fmod(-scroll * 0.27f + W * 0.30f, treeSpacing)
    k = -1
    while (k * treeSpacing + tree0 < W + treeSpacing) {
        val x = tree0 + k * treeSpacing
        tokyoDrawTree(cv, x, state, k)
        k++
    }
}

private fun SceneRenderer.tokyoDrawTree(cv: Canvas, x: Float, state: TokyoSeasonalState, seed: Int) {
    val base = roadY + H * 0.004f
    val trunkH = H * 0.105f
    val topY = base - trunkH
    tokyoLine(cv, x, base, x + W * 0.008f, topY, 0x3A2A24, 0.96f, 5f)
    tokyoLine(cv, x + W * 0.006f, topY + trunkH * 0.35f, x - W * 0.055f, topY + trunkH * 0.08f, 0x3A2A24, 0.92f, 3f)
    tokyoLine(cv, x + W * 0.007f, topY + trunkH * 0.28f, x + W * 0.062f, topY + trunkH * 0.02f, 0x3A2A24, 0.92f, 3f)
    tokyoLine(cv, x + W * 0.008f, topY + trunkH * 0.18f, x - W * 0.030f, topY - trunkH * 0.12f, 0x3A2A24, 0.88f, 2.4f)
    tokyoLine(cv, x + W * 0.008f, topY + trunkH * 0.15f, x + W * 0.038f, topY - trunkH * 0.14f, 0x3A2A24, 0.88f, 2.4f)

    val bareWinter = calMonth == 12 || calMonth == 1 || calMonth == 2
    if (state.sakura || state.autumnLeaves || !bareWinter) {
        val leafCol = when {
            state.sakura -> 0xFFB7D9
            state.autumnLeaves -> 0xD94F30
            else -> lerpC(0x2E7D4F, 0x173D32, night)
        }
        for (i in 0 until 9) {
            val h = hash(seed, i, 41)
            val cx = x + ((h % 100) / 100f - 0.5f) * W * 0.13f
            val cy = topY + ((h shr 8) % 100) / 100f * H * 0.055f - H * 0.018f
            val r = W * (0.020f + ((h shr 16) % 10) * 0.0022f)
            p.color = withA(leafCol, 0.62f + 0.30f * light)
            cv.drawCircle(cx, cy, r, p)
        }
    }
    if (state.illumination && night > 0.08f) {
        p.xfermode = Gfx.ADD
        for (i in 0 until 18) {
            val h = hash(seed, i, 53)
            val cx = x + ((h % 100) / 100f - 0.5f) * W * 0.14f
            val cy = topY + ((h shr 8) % 100) / 100f * H * 0.075f - H * 0.020f
            val col = if (i % 3 == 0) 0xFFFFFF else 0x8FD8FF
            p.color = withA(col, night * (0.45f + 0.45f * sin(lastT * 2.2f + i)))
            cv.drawCircle(cx, cy, 2.0f * dens, p)
        }
        p.xfermode = null
    }
}

private fun SceneRenderer.tokyoDrawSakuraBranches(cv: Canvas) {
    // Rami fioriti negli angoli alti, come cornice leggera della scena.
    for (side in 0..1) {
        val dir = if (side == 0) 1f else -1f
        val startX = if (side == 0) -W * 0.04f else W * 1.04f
        val startY = H * 0.018f
        tokyoLine(cv, startX, startY, startX + dir * W * 0.34f, H * 0.085f, 0x2E1E24, 0.92f, 5f)
        tokyoLine(cv, startX + dir * W * 0.13f, H * 0.045f, startX + dir * W * 0.30f, H * 0.025f, 0x2E1E24, 0.88f, 3f)
        tokyoLine(cv, startX + dir * W * 0.20f, H * 0.062f, startX + dir * W * 0.38f, H * 0.120f, 0x2E1E24, 0.84f, 2.6f)
        for (i in 0 until 34) {
            val h = hash(side, i, 67)
            val t = (h % 100) / 100f
            val cx = startX + dir * W * (0.03f + t * 0.36f)
            val cy = H * (0.015f + ((h shr 8) % 100) / 100f * 0.105f)
            val r = W * (0.008f + ((h shr 16) % 10) * 0.0018f)
            p.color = withA(if (i % 4 == 0) 0xFFE0EE else 0xFFB7D9, 0.72f + 0.24f * light)
            cv.drawCircle(cx, cy, r, p)
        }
    }
}

private fun SceneRenderer.tokyoDrawFallingLeaves(
    cv: Canvas,
    cfg: Config,
    sakura: Boolean,
    foreground: Boolean
) {
    val baseCount = when (cfg.quality) {
        0 -> 72
        1 -> 48
        else -> 26
    }
    val count = if (foreground) baseCount / 3 else baseCount
    val fallSpeed = if (sakura) H * 0.030f else H * 0.040f
    val windDrift = wind.screenXKmh * W * 0.0016f
    for (i in 0 until count) {
        val idx = if (foreground) i + 180 else i
        val seed = hash(idx, 73, 19)
        val startX = pxs[idx % pxs.size] * W * 1.25f
        val y = fmod(pys[idx % pys.size] * H + lastT * fallSpeed * (0.65f + prs[idx % prs.size] * 0.7f), H * 0.78f)
        val x = fmod(
            startX + lastT * windDrift + sin(lastT * 1.4f + seed) * W * 0.018f - scroll * 0.05f,
            W * 1.20f
        ) - W * 0.10f
        if (y > roadY + H * 0.03f) continue
        val size = W * (0.006f + prs[idx % prs.size] * 0.006f)
        val col = if (sakura) {
            if (i % 4 == 0) 0xFFE0EE else 0xFFB7D9
        } else {
            if (i % 3 == 0) 0xFF7A2A else 0xD94F30
        }
        cv.save()
        cv.translate(x, y)
        cv.rotate((lastT * 55f + seed % 180) % 360f)
        p.color = withA(col, (0.52f + 0.40f * light) * (1f - cover * 0.35f))
        rf.set(-size, -size * 0.42f, size, size * 0.42f)
        cv.drawOval(rf, p)
        cv.restore()
    }
}

private fun SceneRenderer.tokyoDrawCrosswalkAndTenji(cv: Canvas) {
    // Strisce pedonali larghe che scorrono con la strada.
    val period = W * 1.35f
    val x0 = fmod(-scroll + W * 0.72f, period) - W * 0.25f
    var k = -1
    while (k * period + x0 < W + period) {
        val cx = x0 + k * period
        for (i in 0 until 5) {
            val sx = cx + i * W * 0.045f
            path.reset()
            path.moveTo(sx, asphY + rh * 0.08f)
            path.lineTo(sx + W * 0.026f, asphY + rh * 0.08f)
            path.lineTo(sx + W * 0.040f, edgeY - rh * 0.08f)
            path.lineTo(sx + W * 0.014f, edgeY - rh * 0.08f)
            path.close()
            val tint = TOKYO_SIGN_COLORS[(i + k + 20) % TOKYO_SIGN_COLORS.size]
            p.color = withA(lerpC(0xFFFFFF, tint, night * wetness * 0.45f), 0.20f + 0.34f * wetness + 0.12f * night)
            cv.drawPath(path, p)
        }
        k++
    }

    // Tenji gialli sul bordo del marciapiede/barriera.
    val stripY = roadY + barH * 0.58f
    tokyoRect(cv, 0f, stripY, W, H * 0.004f, 0xFFD400, 0.55f + 0.25f * light)
    val dotSpacing = W * 0.045f
    var dx = fmod(-scroll, dotSpacing) - dotSpacing
    while (dx < W) {
        p.color = withA(0xFFE45C, 0.72f)
        cv.drawCircle(dx, stripY + H * 0.002f, 2.0f * dens, p)
        dx += dotSpacing
    }
}

private fun SceneRenderer.tokyoDrawNeonReflections(cv: Canvas, cfg: Config) {
    if (wetness <= 0.03f || lightsOn <= 0.08f) return
    val count = when (cfg.quality) {
        0 -> 18
        1 -> 13
        else -> 8
    }
    cv.save()
    cv.clipRect(0f, asphY, W, edgeY)
    p.style = Paint.Style.FILL
    p.xfermode = Gfx.ADD
    for (i in 0 until count) {
        val h = hash(i, 83, 29)
        val period = W * 1.45f
        val x = fmod((h % 1000) / 1000f * period - scroll * 0.92f, period) - W * 0.22f
        val col = TOKYO_SIGN_COLORS[i % TOKYO_SIGN_COLORS.size]
        val w = W * (0.010f + ((h shr 10) % 10) * 0.0022f)
        val flicker = 0.72f + 0.28f * sin(lastT * 2.4f + i * 1.9f)
        val alpha = wetness * lightsOn * flicker * 0.34f
        // Riflesso verticale sfumato a segmenti, come insegna sull'asfalto bagnato.
        for (j in 0 until 5) {
            val yy = asphY + rh * (0.06f + j * 0.18f)
            val segW = w * (1f - j * 0.10f) * (0.82f + 0.18f * sin(lastT * 3.1f + i + j))
            p.color = withA(col, alpha * (1f - j * 0.16f))
            rf.set(x - segW, yy, x + segW, yy + rh * 0.11f)
            cv.drawRoundRect(rf, rh * 0.05f, rh * 0.05f, p)
        }
    }
    p.xfermode = null
    cv.restore()
    p.style = Paint.Style.FILL
}

private fun SceneRenderer.tokyoDrawTraffic(cv: Canvas, cfg: Config) {
    // Corsia lontana: veicoli più piccoli dell'auto principale, verso sinistra.
    val bottom = asphY + rh * 0.34f
    val taxiPeriod = W * 2.35f
    val taxiX = fmod(W * 1.25f - lastT * W * 0.105f - scroll * 0.10f, taxiPeriod) - W * 0.42f
    tokyoDrawTaxi(cv, taxiX, bottom, yellow = true)
    val taxi2X = fmod(W * 2.05f - lastT * W * 0.088f - scroll * 0.10f, taxiPeriod) - W * 0.42f
    if (cfg.quality < 2) tokyoDrawTaxi(cv, taxi2X, bottom, yellow = false)

    val busPeriod = W * 3.30f
    val busX = fmod(W * 2.65f - lastT * W * 0.072f - scroll * 0.08f, busPeriod) - W * 0.72f
    tokyoDrawBus(cv, busX, bottom + rh * 0.04f)
}

private fun SceneRenderer.tokyoDrawTaxi(cv: Canvas, x: Float, bottom: Float, yellow: Boolean) {
    // 4,4 m in corsia lontana: circa 0,21 larghezze schermo.
    val w = W * 0.210f
    val h = H * 0.034f
    if (x > W || x + w < 0f) return
    val body = if (yellow) lerpC(0xFFC400, 0xD99A00, night * 0.35f) else lerpC(0x20242E, 0x10131E, night)
    val y = bottom - h

    // Ombra e riflesso bagnato.
    p.color = withA(0x000000, 0.30f)
    rf.set(x + w * 0.04f, bottom - h * 0.08f, x + w * 0.96f, bottom + h * 0.10f)
    cv.drawOval(rf, p)
    if (wetness > 0.05f && night > 0.1f) {
        tokyoGlowRect(cv, x + w * 0.08f, bottom, w * 0.84f, rh * 0.22f, body, 0.10f * wetness * night)
    }

    // Carrozzeria rivolta a sinistra.
    path.reset()
    path.moveTo(x + w * 0.03f, bottom - h * 0.18f)
    path.lineTo(x + w * 0.08f, y + h * 0.42f)
    path.lineTo(x + w * 0.25f, y + h * 0.36f)
    path.lineTo(x + w * 0.36f, y + h * 0.08f)
    path.lineTo(x + w * 0.68f, y + h * 0.08f)
    path.lineTo(x + w * 0.82f, y + h * 0.38f)
    path.lineTo(x + w * 0.97f, y + h * 0.48f)
    path.lineTo(x + w * 0.98f, bottom - h * 0.18f)
    path.close()
    p.color = op(body)
    cv.drawPath(path, p)
    // Vetri.
    path.reset()
    path.moveTo(x + w * 0.38f, y + h * 0.16f)
    path.lineTo(x + w * 0.52f, y + h * 0.16f)
    path.lineTo(x + w * 0.52f, y + h * 0.40f)
    path.lineTo(x + w * 0.30f, y + h * 0.40f)
    path.close()
    p.color = withA(lerpC(0x9FD8F2, 0xFFE2A3, night * 0.65f), 0.92f)
    cv.drawPath(path, p)
    path.reset()
    path.moveTo(x + w * 0.55f, y + h * 0.16f)
    path.lineTo(x + w * 0.66f, y + h * 0.16f)
    path.lineTo(x + w * 0.78f, y + h * 0.40f)
    path.lineTo(x + w * 0.55f, y + h * 0.40f)
    path.close()
    cv.drawPath(path, p)
    // Insegna taxi sul tetto e striscia laterale.
    tokyoRoundRect(cv, x + w * 0.45f, y - h * 0.10f, w * 0.14f, h * 0.16f, 3f * dens, 0xFFF3C4, 0.65f + 0.35f * lightsOn)
    tokyoRect(cv, x + w * 0.08f, y + h * 0.58f, w * 0.84f, h * 0.10f, if (yellow) 0x20242E else 0xFFC400, 0.88f)
    // Ruote.
    for (i in 0 until 2) {
        val cx = x + w * if (i == 0) 0.22f else 0.78f
        p.color = 0xFF0B0D14.toInt()
        cv.drawCircle(cx, bottom - h * 0.14f, h * 0.20f, p)
        p.color = withA(0xC8D2E0, 0.92f)
        cv.drawCircle(cx, bottom - h * 0.14f, h * 0.085f, p)
    }
    // Fari verso sinistra e luce posteriore.
    p.color = withA(0xFFF6D8, 0.45f + 0.55f * lightsOn)
    cv.drawCircle(x + w * 0.055f, y + h * 0.50f, 2.6f * dens, p)
    p.color = withA(0xFF3B30, 0.45f + 0.55f * lightsOn)
    cv.drawCircle(x + w * 0.965f, y + h * 0.52f, 2.4f * dens, p)
    if (night > 0.1f) {
        p.xfermode = Gfx.ADD
        p.color = withA(0xFFF1C8, 0.16f * night)
        path.reset()
        path.moveTo(x + w * 0.05f, y + h * 0.50f)
        path.lineTo(x - W * 0.075f, bottom - h * 0.05f)
        path.lineTo(x - W * 0.075f, bottom + h * 0.22f)
        path.close()
        cv.drawPath(path, p)
        p.xfermode = null
    }
}

private fun SceneRenderer.tokyoDrawBus(cv: Canvas, x: Float, bottom: Float) {
    // 10,5 m in corsia lontana: circa 0,50 larghezze schermo.
    val w = W * 0.500f
    val h = H * 0.058f
    if (x > W || x + w < 0f) return
    val y = bottom - h
    val body = lerpC(0xE8EEF2, 0x9AA8C0, night * 0.55f)

    p.color = withA(0x000000, 0.30f)
    rf.set(x + w * 0.03f, bottom - h * 0.07f, x + w * 0.97f, bottom + h * 0.09f)
    cv.drawOval(rf, p)
    if (wetness > 0.05f && night > 0.1f) {
        tokyoGlowRect(cv, x + w * 0.06f, bottom, w * 0.88f, rh * 0.24f, 0x9FE8FF, 0.08f * wetness * night)
    }
    tokyoRoundRect(cv, x, y, w, h * 0.88f, h * 0.14f, body, 0.98f)
    tokyoRect(cv, x, y + h * 0.62f, w, h * 0.16f, 0x2E9E4F, 0.92f)
    tokyoRect(cv, x, y + h * 0.78f, w, h * 0.06f, 0xFFD400, 0.88f)
    // Parabrezza a sinistra e finestrini.
    tokyoRoundRect(cv, x + w * 0.025f, y + h * 0.14f, w * 0.085f, h * 0.38f, 4f * dens, lerpC(0x9FD8F2, 0xFFE2A3, night * 0.6f), 0.94f)
    for (i in 0 until 7) {
        tokyoRoundRect(
            cv, x + w * (0.145f + i * 0.112f), y + h * 0.16f, w * 0.082f, h * 0.34f,
            3f * dens, lerpC(0x9FD8F2, 0xFFE2A3, night * 0.65f), 0.92f
        )
    }
    // Display destinazione generico.
    tokyoRoundRect(cv, x + w * 0.025f, y + h * 0.035f, w * 0.16f, h * 0.10f, 3f * dens, 0x11131F, 0.96f)
    p.textAlign = Paint.Align.CENTER
    p.isFakeBoldText = true
    p.textSize = h * 0.085f
    p.color = withA(0xFFD400, 0.65f + 0.35f * lightsOn)
    cv.drawText("駅", x + w * 0.105f, y + h * 0.115f, p)
    p.isFakeBoldText = false
    p.textAlign = Paint.Align.LEFT
    for (i in 0 until 2) {
        val cx = x + w * if (i == 0) 0.18f else 0.82f
        p.color = 0xFF0B0D14.toInt()
        cv.drawCircle(cx, bottom - h * 0.10f, h * 0.16f, p)
        p.color = withA(0xC8D2E0, 0.92f)
        cv.drawCircle(cx, bottom - h * 0.10f, h * 0.07f, p)
    }
    p.color = withA(0xFFF6D8, 0.45f + 0.55f * lightsOn)
    cv.drawCircle(x + w * 0.018f, y + h * 0.68f, 2.8f * dens, p)
    p.color = withA(0xFF3B30, 0.45f + 0.55f * lightsOn)
    cv.drawCircle(x + w * 0.982f, y + h * 0.68f, 2.6f * dens, p)
}

private fun SceneRenderer.tokyoDrawLightTrails(cv: Canvas, cfg: Config) {
    if (night <= 0.12f) return
    val count = when (cfg.quality) {
        0 -> 14
        1 -> 10
        else -> 6
    }
    cv.save()
    cv.clipRect(0f, asphY, W, edgeY)
    p.style = Paint.Style.STROKE
    p.strokeCap = Paint.Cap.ROUND
    p.xfermode = Gfx.ADD
    for (i in 0 until count) {
        val white = i % 2 == 0
        val y = asphY + rh * if (white) 0.30f else 0.72f
        val speed = W * if (white) 0.34f else 0.27f
        val period = W * 1.55f
        val x = if (white) {
            fmod(i * W * 0.31f - lastT * speed - scroll * 0.20f, period) - W * 0.35f
        } else {
            fmod(i * W * 0.29f + lastT * speed * 0.72f - scroll * 0.65f, period) - W * 0.35f
        }
        val len = W * (0.16f + (i % 4) * 0.045f)
        val col = if (white) 0xFFF6D8 else 0xFF2E2E
        val alpha = night * (0.16f + 0.20f * wetness)
        p.strokeWidth = max(1.4f, (2.6f + wetness * 2.2f) * dens)
        p.color = withA(col, alpha)
        cv.drawLine(x, y, x + len, y, p)
        p.strokeWidth = max(3f, 7f * dens)
        p.color = withA(col, alpha * 0.28f)
        cv.drawLine(x, y, x + len, y, p)
    }
    p.xfermode = null
    p.style = Paint.Style.FILL
    cv.restore()
}
