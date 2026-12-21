package app.cityweather.city

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import app.cityweather.Config
import app.cityweather.Gfx
import app.cityweather.Gfx.fmod
import app.cityweather.Gfx.gray
import app.cityweather.Gfx.lerpC
import app.cityweather.Gfx.op
import app.cityweather.Gfx.shade
import app.cityweather.Gfx.withA
import app.cityweather.SceneRenderer
import app.cityweather.weather.Weather
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Scena di Tokyo: Fuji, skyline neon a tre livelli, vicoli con lanterne,
 * ferrovia sopraelevata e Senso-ji.
 *
 * Il giro è in coordinate del mondo, come Salerno (vedi [TokyoPhases]):
 * Shinjuku, Akihabara, quartiere vecchio, costa con edifici che scendono,
 * mare aperto con isola, costa di rientro e di nuovo città. Gli edifici
 * esistono solo dove sono stati generati e non cambiano mai forma, altezza
 * o opacità in base alla posizione sullo schermo; nel mare non ce n'è
 * nessuno, in nessun livello. Sulla strada resta solo l'auto dell'utente:
 * niente taxi, bus o scie stradali.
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
private val TOKYO_VENDING_COLORS = intArrayOf(0xD9362B, 0x1450A0, 0x0E8A7B, 0xF2EEE4)
private val TOKYO_CONTAINER_COLORS = intArrayOf(0x2E7FB8, 0xD95D39, 0x2E9E6B, 0xC9A227, 0x7A4FA3, 0x8A94A6)

// Stato del passaggio del treno: parte solo in piena città, così finisce
// sempre prima della costa. Nessuna allocazione nel disegno.
private var tokyoTrainStartT = -100f
private var tokyoTrainNextT = 6f

// Lo stato stagionale cambia al massimo una volta al minuto: lo si ricalcola
// solo allora, senza allocare un oggetto nuovo a ogni frame.
private var tokyoStateKey = Int.MIN_VALUE
private var tokyoStateCache = TokyoSeasonalState()

private fun SceneRenderer.tokyoState(): TokyoSeasonalState {
    val key = ((calMonth * 32 + calDay) * 8 + calDayOfWeek) * 1500 + (hourOfDay * 60f).toInt()
    if (key != tokyoStateKey) {
        tokyoStateKey = key
        tokyoStateCache = TokyoEvents.resolve(calMonth, calDay, calDayOfWeek, hourOfDay)
    }
    return tokyoStateCache
}

// Larghezza del testo di ogni cartellone per 1 px di corpo, calcolata una volta.
private val tokyoBillboardEms = FloatArray(TOKYO_BILLBOARDS.size) { -1f }

/**
 * Arrotonda per difetto la dimensione del testo a gradini di 2 px: le
 * insegne hanno così poche dimensioni diverse e la cache dei glifi
 * (kanji in grassetto) si riempie una volta sola, invece di rasterizzare
 * di nuovo ogni volta che entra una insegna nuova.
 */
private fun SceneRenderer.tokyoQSize(v: Float): Float {
    val q = 2f * dens
    return max(q, kotlin.math.floor(v / q) * q)
}

private fun SceneRenderer.tokyoBillboardEm(idx: Int): Float {
    var em = tokyoBillboardEms[idx]
    if (em < 0f) {
        p.isFakeBoldText = true
        p.textSize = 100f
        em = max(0.01f, p.measureText(TOKYO_BILLBOARDS[idx]) / 100f)
        p.isFakeBoldText = false
        tokyoBillboardEms[idx] = em
    }
    return em
}

/** Larghezze di strada percorse nel giro, offset iniziale incluso. */
private fun SceneRenderer.tokyoWorldWidths(): Float = scroll / W + TokyoPhases.START_WIDTHS

/** Frazione del giro in cui si trova ora la strada. */
private fun SceneRenderer.tokyoRoadPh(): Float =
    TokyoPhases.phaseAtRoadWidths(scroll / W)

/**
 * Posizione sullo schermo del centro di un oggetto ancorato al mondo alla
 * frazione di giro [centerPh], con fattore di parallasse [f]. Il giro del
 * livello è lungo `TOKYO_LOOP × f` larghezze, come a Salerno: l'oggetto
 * entra ed esce intero, senza ritagli.
 */
internal fun SceneRenderer.tokyoScreenX(centerPh: Float, f: Float): Float {
    val loop = TokyoPhases.TOKYO_LOOP * f
    val margin = 1.3f
    return (fmod((centerPh * TokyoPhases.TOKYO_LOOP - tokyoWorldWidths()) * f + margin, loop) - margin) * W
}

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

/**
 * Alone morbido: gradiente radiale additivo che sfuma a zero sul bordo,
 * così non si vede mai un cerchio con il contorno netto.
 */
internal fun SceneRenderer.tokyoSoftGlow(cv: Canvas, cx: Float, cy: Float, r: Float, col: Int, alpha: Float) {
    if (alpha <= 0.01f || r <= 1f) return
    // Tinta quantizzata a 4 bit per canale: poche varianti, cache limitata.
    val key = col and 0xF0F0F0
    var cf = glowFilters[key]
    if (cf == null) {
        if (glowFilters.size > 48) glowFilters.clear()
        cf = android.graphics.LightingColorFilter(0x000000, key or 0x080808)
        glowFilters[key] = cf
    }
    glowMatrix.setScale(r, r)
    glowMatrix.postTranslate(cx, cy)
    glowShader.setLocalMatrix(glowMatrix)
    p.style = Paint.Style.FILL
    p.color = 0xFFFFFFFF.toInt()
    p.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
    p.shader = glowShader
    p.colorFilter = cf
    p.xfermode = Gfx.ADD
    cv.drawCircle(cx, cy, r, p)
    p.xfermode = null
    p.colorFilter = null
    p.shader = null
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

/** Disegna l'intera scena di Tokyo dietro la strada. */
internal fun SceneRenderer.drawTokyo(cv: Canvas, cfg: Config) {
    val state = tokyoState()
    p.shader = null
    p.xfermode = null
    p.style = Paint.Style.FILL

    tokyoDrawFuji(cv)
    // Mare sempre dietro i livelli, a schermo intero e senza ritagli:
    // si vede solo dove nel mondo non ci sono edifici.
    tokyoDrawSea(cv)
    // Ponte e isola stanno nel vuoto del mare e usano la stessa parallasse
    // della costa lontana (FAR_F): il ponte copre tutto il vuoto e atterra
    // sui promontori, l'isola non esce mai dal vuoto, quindi non può
    // sovrapporsi ai palazzi. Il ponte va prima del livello lontano, così
    // le coste lo coprono; l'isola dopo, davanti al ponte e dietro ai livelli
    // medio e vicino, che la nascondono se ci passano davanti.
    val seaX = tokyoScreenX(TokyoPhases.ISLAND_PH, TokyoPhases.FAR_F)
    tokyoDrawRainbowBridge(cv, seaX, baseY - H * 0.117f)
    tokyoDrawLayer(cv, cfg, 0, layerCol(0x8E9BB8, 0x2B3468, 0.30f))
    tokyoDrawTokyoTower(cv)
    tokyoDrawSkytree(cv)
    drawHaze(cv)
    tokyoDrawIsland(cv, seaX, baseY - H * 0.175f, baseY + H * 0.012f)
    tokyoDrawLayer(cv, cfg, 1, layerCol(0x69739B, 0x252C5C, 0.18f))
    tokyoDrawLayer(cv, cfg, 2, layerCol(0x4B527A, 0x1D2450, 0.08f))

    // Ferrovia e treno solo in città: finiscono alla costa e ricominciano
    // al rientro, decisi in coordinate del mondo.
    tokyoDrawRail(cv)
    tokyoDrawTrain(cv)
    tokyoDrawSensoji(cv, state)
    tokyoDrawCherryRow(cv)
    tokyoDrawStreetFurniture(cv, cfg, state)
    tokyoDrawWaterfront(cv)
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
 * strisce, tenji e riflessi neon, solo nel tratto urbano.
 * Nessun altro veicolo stradale.
 */
internal fun SceneRenderer.drawTokyoForeground(cv: Canvas, cfg: Config) {
    val state = tokyoState()
    tokyoDrawCrosswalkAndTenji(cv)
    tokyoDrawNeonReflections(cv, cfg)
    if (state.sakura || state.autumnLeaves) {
        tokyoDrawFallingLeaves(cv, cfg, sakura = state.sakura, foreground = true)
    }
    p.shader = null
    p.xfermode = null
    p.style = Paint.Style.FILL
    p.textAlign = Paint.Align.LEFT
}

private const val TOKYO_FUJI_STEPS = 24

// Profondità dei denti del bordo inferiore della neve (frazioni di H), uno
// ogni 0.05 W da -0.40 W a +0.40 W rispetto all'asse del monte.
private val TOKYO_FUJI_TEETH = floatArrayOf(
    0.010f, -0.006f, 0.014f, -0.004f, 0.012f, -0.008f, 0.016f, -0.003f, 0.013f,
    -0.005f, 0.015f, -0.007f, 0.011f, -0.004f, 0.014f, -0.006f, 0.010f
)

private fun SceneRenderer.tokyoDrawFuji(cv: Canvas) {
    // Fuji come sagoma unica: pendio concavo continuo (niente spalla),
    // cima appena troncata. La neve è ritagliata dentro la sagoma, quindi
    // non esce mai dal monte, e termina con una punta sul pendio.
    var visibility = 1f - cover * 0.55f
    visibility *= when (wx) {
        Weather.FOG -> 0.42f
        Weather.RAIN, Weather.THUNDERSTORM, Weather.HAIL -> 0.55f
        Weather.DRIZZLE, Weather.SNOW -> 0.68f
        else -> 1f
    }
    visibility = visibility.coerceIn(0.24f, 1f)

    // Parallasse lentissima e continua: niente modulo, quindi niente salti.
    val cx = W * 0.46f + sin(scroll / W * 0.03f) * W * 0.025f
    val peakY = baseY - H * 0.405f
    val footY = baseY + H * 0.012f
    val halfW = W * 1.00f
    val topHalf = W * 0.10f
    val rise = footY - peakY
    val twilight = (1f - abs(night - 0.48f) * 2f).coerceIn(0f, 1f)
    var body = lerpC(0x7E93B4, 0x2E3B68, night)
    body = lerpC(body, 0x6E5A8E, twilight * 0.24f)
    body = lerpC(body, gray(body), cover * 0.30f)
    var snow = lerpC(0xFFFFFF, 0xC4D2EE, night * 0.62f)
    snow = lerpC(snow, 0xFFB7C9, twilight * 0.45f)

    p.style = Paint.Style.FILL
    p.shader = null
    p.xfermode = null
    path.reset()
    path.moveTo(cx - halfW, footY)
    for (i in 1..TOKYO_FUJI_STEPS) {
        val s = 1f - i / TOKYO_FUJI_STEPS.toFloat()
        path.lineTo(cx - topHalf - (halfW - topHalf) * s, footY - rise * (1f - s).pow(1.3f))
    }
    path.lineTo(cx + topHalf, peakY)
    for (i in 1..TOKYO_FUJI_STEPS) {
        val s = i / TOKYO_FUJI_STEPS.toFloat()
        path.lineTo(cx + topHalf + (halfW - topHalf) * s, footY - rise * (1f - s).pow(1.3f))
    }
    path.close()
    // Opaco sempre: se fosse trasparente il sole e la luna dietro al monte
    // si vedrebbero attraverso. La foschia lo schiarisce verso il colore
    // del cielo invece di renderlo trasparente.
    val skyAtFuji = lerpC(top, bot, 0.72f)
    val fujiBody = op(lerpC(skyAtFuji, body, 0.82f * visibility))
    p.color = fujiBody
    cv.drawPath(path, p)

    // Tutto il resto vive dentro la sagoma.
    cv.save()
    cv.clipPath(path)
    // Neve: bordo inferiore a denti, più basso verso i fianchi.
    path.reset()
    path.moveTo(cx - W * 0.40f, peakY - H * 0.02f)
    path.lineTo(cx + W * 0.40f, peakY - H * 0.02f)
    for (i in TOKYO_FUJI_TEETH.size - 1 downTo 0) {
        val fx = -0.40f + i * 0.05f
        path.lineTo(cx + W * fx, peakY + H * (0.060f + 0.22f * abs(fx) + TOKYO_FUJI_TEETH[i]))
    }
    path.close()
    p.color = op(lerpC(fujiBody, snow, 0.94f * visibility))
    cv.drawPath(path, p)
    // Versante destro appena più scuro, senza spigolo centrale duro.
    path.reset()
    path.moveTo(cx + W * 0.02f, peakY - H * 0.01f)
    path.lineTo(cx + halfW + W * 0.10f, peakY - H * 0.01f)
    path.lineTo(cx + halfW + W * 0.10f, footY + H * 0.01f)
    path.lineTo(cx + W * 0.16f, footY + H * 0.01f)
    path.close()
    p.color = withA(0x000000, 0.13f * visibility)
    cv.drawPath(path, p)
    cv.restore()
}

/**
 * Disegna un livello di edifici generati nel mondo (vedi [TokyoPhases]).
 * Ogni edificio ha posizione, larghezza e altezza fisse: qui si calcola
 * solo dove cade sullo schermo con la parallasse del livello.
 */
private fun SceneRenderer.tokyoDrawLayer(
    cv: Canvas,
    cfg: Config,
    level: Int,
    col: Int
) {
    val f = TokyoPhases.factorFor(level)
    val list = TokyoPhases.buildingsFor(level)
    val bottom = baseY + H * 0.02f
    val darkSide = shade(col, 0.78f)
    val roofCol = shade(col, 1.12f)
    val windowAlpha = (0.10f + 0.88f * night + 0.18f * cover).coerceAtMost(1f)
    val dayWindowAlpha = (1f - night * 1.5f).coerceIn(0f, 1f) * 0.42f

    for (i in list.indices) {
        val b = list[i]
        if (level == 2 && abs(b.centerPh - 0.39f) * 8.8f < 0.40f + b.width * 0.5f) continue
        val bw = b.width * W
        val px = tokyoScreenX(b.centerPh, f) - bw * 0.5f
        if (px > W || px + bw < 0f) continue
        val bh = b.height * H
        val y0 = baseY - bh
        val seed = b.seed

        // In costa l'edificio poggia su una banchina: un bordo di cemento
        // più largo, così non sembra uscire direttamente dall'acqua.
        if (b.zone.isCoast) {
            val quayTop = baseY - H * 0.014f
            tokyoRect(cv, px - W * 0.020f, quayTop, bw + W * 0.040f, bottom - quayTop, shade(col, 0.66f))
        }

        // Corpo dell'edificio e lato in ombra: opacità piena, sempre.
        tokyoRect(cv, px, y0, bw, bottom - y0, col)
        tokyoRect(cv, px + bw * 0.76f, y0, bw * 0.24f, bottom - y0, darkSide)
        tokyoRect(cv, px, y0, bw, max(1.5f, 2f * dens), roofCol, 0.75f)

        // Tetti, antenne, serbatoi; in costa magazzini e gru del porto.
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
            3 -> {
                tokyoRect(cv, px + bw * 0.34f, y0 - H * 0.030f, bw * 0.32f, H * 0.030f, col)
                tokyoLine(cv, px + bw * 0.5f, y0 - H * 0.030f, px + bw * 0.5f, y0 - H * 0.052f, col, 0.85f, 1.6f)
            }
            4 -> {
                // Magazzino portuale: tetto a shed basso e portone grande.
                path.reset()
                path.moveTo(px, y0)
                path.lineTo(px + bw * 0.55f, y0 - H * 0.016f)
                path.lineTo(px + bw, y0)
                path.close()
                p.color = op(shade(col, 0.88f))
                cv.drawPath(path, p)
                tokyoRect(cv, px + bw * 0.30f, bottom - bh * 0.55f, bw * 0.40f, bh * 0.55f, shade(col, 0.62f), 0.95f)
                tokyoRect(cv, px + bw * 0.30f, bottom - bh * 0.55f, bw * 0.40f, max(1f, 2f * dens), 0xFFD890, 0.25f + 0.65f * lightsOn)
            }
            6 -> {
                // Container colorati impilati, con coste verticali semplici.
                val rows = if (bh > H * 0.085f) 3 else 2
                val rowH = bh / rows
                for (r in 0 until rows) {
                    val cCol = TOKYO_CONTAINER_COLORS[(seed + r * 2) % TOKYO_CONTAINER_COLORS.size]
                    val inset = if (r == rows - 1 && seed % 3 == 0) bw * 0.18f else 0f
                    tokyoRect(cv, px + inset, bottom - rowH * (r + 1), bw - inset, rowH * 0.92f, lerpC(cCol, shade(cCol, 0.55f), night * 0.55f), 0.96f)
                    if (level == 2) {
                        for (rib in 1..3) {
                            tokyoRect(cv, px + inset + (bw - inset) * rib * 0.25f, bottom - rowH * (r + 1), max(1f, 1.4f * dens), rowH * 0.92f, 0x000000, 0.16f)
                        }
                    }
                }
            }
            7 -> {
                // Silos cilindrici con cupola bassa e una scala appena accennata.
                val siloCol = lerpC(0xB8C2CC, 0x5E6E8C, night)
                for (j in 0 until 2) {
                    val sx = px + bw * (0.08f + j * 0.46f)
                    val sw = bw * 0.38f
                    tokyoRect(cv, sx, y0, sw, bottom - y0, shade(siloCol, if (j == 0) 1f else 0.82f), 0.97f)
                    rf.set(sx, y0 - H * 0.018f, sx + sw, y0 + H * 0.014f)
                    p.color = withA(shade(siloCol, 1.12f), 0.97f)
                    cv.drawArc(rf, 180f, 180f, true, p)
                    tokyoRect(cv, sx + sw * 0.16f, y0 + bh * 0.18f, max(1f, 2f * dens), bh * 0.66f, 0xFFFFFF, 0.18f + 0.20f * night)
                }
            }
            8 -> {
                // Capannone con tetto curvo, senza punta.
                path.reset()
                path.moveTo(px, y0 + H * 0.018f)
                path.quadTo(px + bw * 0.5f, y0 - H * 0.030f, px + bw, y0 + H * 0.018f)
                path.lineTo(px + bw, y0 + H * 0.026f)
                path.quadTo(px + bw * 0.5f, y0 - H * 0.018f, px, y0 + H * 0.026f)
                path.close()
                p.color = op(shade(col, 1.08f))
                cv.drawPath(path, p)
                tokyoRect(cv, px + bw * 0.34f, bottom - bh * 0.48f, bw * 0.32f, bh * 0.48f, shade(col, 0.60f), 0.92f)
            }
            9 -> {
                // Ufficio portuale basso, tetto piano e fascia di finestre.
                tokyoRect(cv, px - bw * 0.03f, y0 - H * 0.008f, bw * 1.06f, H * 0.008f, shade(col, 1.14f), 0.95f)
                tokyoRect(cv, px + bw * 0.10f, y0 + bh * 0.22f, bw * 0.80f, bh * 0.24f, 0xFFE2A3, 0.22f + 0.58f * lightsOn)
                tokyoRect(cv, px + bw * 0.42f, bottom - bh * 0.42f, bw * 0.16f, bh * 0.42f, shade(col, 0.58f), 0.94f)
            }
            else -> {
                // Gru del porto: montante, braccio e cavo con carico.
                val mastX = px + bw * 0.30f
                val topY = y0 - H * 0.085f
                val craneCol = lerpC(0x8A4A3A, 0x5E3A44, night)
                tokyoLine(cv, mastX, bottom, mastX, topY, craneCol, 0.97f, 4f)
                tokyoLine(cv, mastX, topY, px + bw * 0.95f, topY + H * 0.012f, craneCol, 0.97f, 3.4f)
                tokyoLine(cv, mastX, topY, px + bw * 0.05f, topY + H * 0.020f, craneCol, 0.90f, 2.6f)
                tokyoLine(cv, mastX, topY + H * 0.030f, px + bw * 0.80f, topY + H * 0.010f, craneCol, 0.70f, 1.6f)
                val hookX = px + bw * 0.78f
                tokyoLine(cv, hookX, topY + H * 0.010f, hookX, y0 - H * 0.018f, craneCol, 0.85f, 1.6f)
                tokyoRect(cv, hookX - bw * 0.10f, y0 - H * 0.018f, bw * 0.20f, H * 0.018f, shade(craneCol, 1.15f), 0.95f)
                if (night > 0.1f) {
                    p.color = withA(0xFF3B30, night * (0.55f + 0.45f * sin(lastT * 2.2f + i)))
                    cv.drawCircle(mastX, topY - H * 0.006f, 2.6f * dens, p)
                }
            }
        }
        if (wx == Weather.SNOW) {
            tokyoRect(cv, px, y0 - H * 0.002f, bw, H * 0.004f, 0xFFFFFF, 0.55f * wi)
        }

        // Finestre alleggerite: niente griglia fitta nel livello lontano,
        // passo più largo negli altri e una sola passata giorno/notte.
        // In costa le finestre le danno già uffici e magazzini.
        if (b.zone.isCity && level > 0) {
            val cols = max(2, (bw / (W * if (level == 1) 0.030f else 0.026f)).toInt())
            val rowH = H * if (level == 1) 0.021f else 0.019f
            val rows = max(1, (bh / rowH).toInt() - 1)
            val colW = bw / cols
            val step = when {
                cfg.quality == 2 -> 3
                cfg.quality == 1 && level == 1 -> 2
                else -> 1
            }
            val rowStep = when {
                cfg.quality == 2 -> 3
                cfg.quality == 1 -> 2
                else -> 1
            }
            var row = 1
            while (row <= rows) {
                var c = (seed + row) % step
                while (c < cols) {
                    val h = hash(seed, row, c)
                    val lit = h % 100 < if (level == 1) 26 else 34
                    if (lit || dayWindowAlpha > 0.05f) {
                        val wx0 = px + c * colW + colW * 0.30f
                        val wy0 = y0 + row * rowH + rowH * 0.28f
                        if (lit && night > 0.04f) {
                            val wc = when ((h shr 8) % 7) {
                                0 -> 0x9FE8FF
                                1 -> 0xFFB7D9
                                2 -> 0xB8FFD8
                                else -> 0xFFE0A3
                            }
                            tokyoRect(cv, wx0, wy0, colW * 0.36f, rowH * 0.30f, wc, windowAlpha * 0.92f)
                        } else if (dayWindowAlpha > 0.05f && h % 100 < 42) {
                            tokyoRect(cv, wx0, wy0, colW * 0.36f, rowH * 0.30f, shade(col, 0.55f), dayWindowAlpha)
                        }
                    }
                    c += step
                }
                row += rowStep
            }
        } else if (b.zone.isCity && night > 0.08f && cfg.quality < 2) {
            // Livello lontano: solo pochi punti luce, nessuna griglia.
            for (j in 0 until 4) {
                val h = hash(seed, j, 31)
                if (h % 100 < 55) {
                    tokyoRect(
                        cv, px + bw * (0.16f + (h % 70) / 100f * 0.68f),
                        y0 + bh * (0.14f + ((h shr 8) % 70) / 100f * 0.72f),
                        max(1.4f, 2.2f * dens), max(1.4f, 2.2f * dens),
                        0xFFE0A3, windowAlpha * 0.62f
                    )
                }
            }
        }

        // Insegne e negozi solo in città: in costa niente vetrine urbane.
        if (level > 0 && b.zone.isCity) {
            tokyoDrawBuildingSigns(cv, cfg, px, y0, bw, bh, seed, level, b.zone)
        }
        if (level == 2 && b.zone.isCity) {
            tokyoDrawStorefront(cv, cfg, px, bw, seed)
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
    level: Int,
    zone: TokyoPhases.Zone
) {
    val signChance = when {
        cfg.quality == 2 -> 22
        cfg.quality == 1 -> 38
        else -> 52
    }
    if (seed % 100 >= signChance) return

    val neon = TOKYO_SIGN_COLORS[(seed shr 4) % TOKYO_SIGN_COLORS.size]
    val flicker = tokyoFlicker(seed)
    val glowAlpha = if (cfg.quality == 2) 0f else night * flicker * (0.18f + 0.10f * wetness)
    // Di sera il pannello diventa scuro e tinto dal neon, non bianco slavato.
    val evening = min(1f, night * 1.7f)
    val panelCol = lerpC(0xE8E4DA, lerpC(0x10142E, neon, 0.20f), evening)
    val textCol = lerpC(shade(neon, 0.72f), neon, evening)

    // Insegna verticale, tipica dei palazzi stretti.
    val signW = min(W * 0.043f, bw * 0.38f)
    val signH = min(bh * 0.50f, H * 0.145f)
    val signX = px + bw * if ((seed shr 7) % 2 == 0) 0.08f else 0.58f
    val signY = y0 + bh * 0.10f
    if (signH > H * 0.055f) {
        tokyoGlowRect(cv, signX - 7f * dens, signY - 7f * dens, signW + 14f * dens, signH + 14f * dens, neon, glowAlpha)
        tokyoRoundRect(cv, signX, signY, signW, signH, 5f * dens, panelCol, 0.96f)
        p.style = Paint.Style.STROKE
        p.strokeWidth = max(1.2f, 2.2f * dens)
        p.color = withA(neon, (0.28f + 0.72f * evening * flicker))
        rf.set(signX, signY, signX + signW, signY + signH)
        cv.drawRoundRect(rf, 5f * dens, 5f * dens, p)
        p.style = Paint.Style.FILL

        val chars = TOKYO_VERTICAL_SIGNS[(seed shr 9) % TOKYO_VERTICAL_SIGNS.size]
        p.textAlign = Paint.Align.CENTER
        p.isFakeBoldText = true
        p.isSubpixelText = true
        p.textSize = tokyoQSize(min(signW * 0.68f, signH / (chars.size + 0.45f)))
        p.color = withA(textCol, (0.72f + 0.28f * evening * flicker))
        val startY = signY + signH * 0.5f - (chars.size - 1) * p.textSize * 0.58f + p.textSize * 0.36f
        for (j in chars.indices) {
            cv.drawText(chars[j], signX + signW * 0.5f, startY + j * p.textSize * 1.16f, p)
        }
        p.isSubpixelText = false
        p.isFakeBoldText = false
        p.textAlign = Paint.Align.LEFT
    }

    // Cartellone orizzontale: ad Akihabara è la regola e più grande,
    // altrove compare solo su alcuni edifici del livello medio.
    val boardChance = if (zone == TokyoPhases.Zone.AKIHABARA) 2 else 3
    if (cfg.quality < 2 && level == 1 && (seed shr 11) % boardChance == 0 && bw > W * 0.055f) {
        val boardW = bw * 0.86f
        // Il cartellone resta sempre orizzontale: l'altezza segue la larghezza.
        val boardH = min(if (zone == TokyoPhases.Zone.AKIHABARA) H * 0.048f else H * 0.034f, boardW * 0.42f)
        val boardX = px + bw * 0.07f
        val boardY = y0 + bh * 0.16f
        val boardNeon = TOKYO_SIGN_COLORS[(seed shr 13) % TOKYO_SIGN_COLORS.size]
        tokyoGlowRect(cv, boardX - 6f * dens, boardY - 6f * dens, boardW + 12f * dens, boardH + 12f * dens, boardNeon, glowAlpha * 0.8f)
        tokyoRoundRect(cv, boardX, boardY, boardW, boardH, 4f * dens, panelCol, 0.96f)
        p.style = Paint.Style.STROKE
        p.strokeWidth = max(1f, 1.8f * dens)
        p.color = withA(boardNeon, (0.30f + 0.70f * evening * flicker))
        rf.set(boardX, boardY, boardX + boardW, boardY + boardH)
        cv.drawRoundRect(rf, 4f * dens, 4f * dens, p)
        p.style = Paint.Style.FILL
        // Il testo si adatta alla larghezza del cartellone: mai fuori dai bordi.
        val label = (seed shr 15) % TOKYO_BILLBOARDS.size
        val fit = min(boardH * 0.58f, boardW * 0.90f / tokyoBillboardEm(label))
        if (fit >= 4f * dens) {
            p.textAlign = Paint.Align.CENTER
            p.isFakeBoldText = true
            p.isSubpixelText = true
            p.textSize = tokyoQSize(fit)
            p.color = withA(lerpC(shade(boardNeon, 0.70f), boardNeon, evening), (0.72f + 0.28f * evening * flicker))
            cv.drawText(
                TOKYO_BILLBOARDS[label],
                boardX + boardW * 0.5f,
                boardY + boardH * 0.5f + fit * 0.36f,
                p
            )
            p.isSubpixelText = false
            p.isFakeBoldText = false
            p.textAlign = Paint.Align.LEFT
        }
    }
}

private fun SceneRenderer.tokyoDrawStorefront(cv: Canvas, cfg: Config, px: Float, bw: Float, seed: Int) {
    val shopH = H * 0.052f
    val shopY = baseY - shopH
    val warm = lerpC(0xFFE2B0, 0xFFB85C, night)
    val cool = lerpC(0xDFF4FF, 0x9FE8FF, night)

    // Vetrine calde e tende.
    tokyoRect(cv, px + bw * 0.06f, shopY, bw * 0.88f, shopH, lerpC(0x4A4038, 0x1B1220, night), 0.96f)
    tokyoRect(cv, px + bw * 0.10f, shopY + shopH * 0.24f, bw * 0.34f, shopH * 0.58f, warm, (0.28f + 0.62f * lightsOn))
    tokyoRect(cv, px + bw * 0.52f, shopY + shopH * 0.24f, bw * 0.34f, shopH * 0.58f, cool, (0.22f + 0.58f * lightsOn))
    val awning = TOKYO_SIGN_COLORS[(seed shr 5) % TOKYO_SIGN_COLORS.size]
    path.reset()
    path.moveTo(px + bw * 0.04f, shopY + shopH * 0.18f)
    path.lineTo(px + bw * 0.96f, shopY + shopH * 0.18f)
    path.lineTo(px + bw * 0.90f, shopY + shopH * 0.34f)
    path.lineTo(px + bw * 0.10f, shopY + shopH * 0.34f)
    path.close()
    p.color = withA(lerpC(shade(awning, 0.72f), awning, night * 0.55f), 0.96f)
    cv.drawPath(path, p)

    when (seed % 6) {
        0 -> {
            // Lanterne rosse da izakaya e tendina noren.
            for (j in 0 until 3) {
                val lx = px + bw * (0.22f + j * 0.28f)
                val ly = shopY - H * 0.012f
                tokyoLine(cv, lx, shopY - H * 0.026f, lx, ly - H * 0.010f, 0x2A1A1A, 0.8f, 1.4f)
                p.color = withA(0xE5392E, (0.55f + 0.45f * lightsOn))
                rf.set(lx - W * 0.014f, ly - H * 0.011f, lx + W * 0.014f, ly + H * 0.011f)
                cv.drawOval(rf, p)
                p.color = withA(0xFFE8C8, 0.75f * lightsOn)
                cv.drawCircle(lx, ly, 2.2f * dens, p)
                if (cfg.quality < 2 && night > 0.1f) {
                    tokyoSoftGlow(cv, lx, ly, W * 0.034f, 0xFF5A3C, 0.18f * night)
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
            // Un solo distributore, basso e largo: vetrina con bevande,
            // pannello comandi e sportello di ritiro ben leggibili.
            val vw = min(W * 0.054f, bw * 0.48f)
            val vh = shopH * 0.66f
            val vx = px + bw * if ((seed shr 6) % 2 == 0) 0.08f else 0.44f
            val vy = baseY - vh
            val body = TOKYO_VENDING_COLORS[(seed shr 8) % TOKYO_VENDING_COLORS.size]
            if (cfg.quality < 2) tokyoGlowRect(cv, vx - 5f * dens, vy - 5f * dens, vw + 10f * dens, vh + 10f * dens, 0x9FE8FF, 0.14f * night)
            tokyoRoundRect(cv, vx, vy, vw, vh, 4f * dens, lerpC(body, shade(body, 1.18f), night * 0.45f), 0.98f)
            // Striscia luminosa superiore e vetrina.
            tokyoRect(cv, vx + vw * 0.08f, vy + vh * 0.06f, vw * 0.84f, vh * 0.10f, 0xFFF6D8, (0.45f + 0.55f * lightsOn))
            tokyoRect(cv, vx + vw * 0.08f, vy + vh * 0.20f, vw * 0.62f, vh * 0.46f, 0x18324A, 0.95f)
            for (r in 0 until 3) {
                for (c in 0 until 4) {
                    val col = TOKYO_SIGN_COLORS[(seed + r * 4 + c) % TOKYO_SIGN_COLORS.size]
                    tokyoRect(
                        cv, vx + vw * (0.12f + c * 0.145f), vy + vh * (0.24f + r * 0.14f),
                        vw * 0.095f, vh * 0.10f, col,
                        (0.60f + 0.40f * lightsOn)
                    )
                }
            }
            // Comandi, gettoniera e sportello.
            tokyoRect(cv, vx + vw * 0.76f, vy + vh * 0.20f, vw * 0.16f, vh * 0.34f, 0x1E2438, 0.92f)
            p.color = withA(0xFFD400, (0.55f + 0.45f * lightsOn))
            cv.drawCircle(vx + vw * 0.84f, vy + vh * 0.30f, 2.2f * dens, p)
            tokyoRect(cv, vx + vw * 0.10f, vy + vh * 0.74f, vw * 0.58f, vh * 0.16f, 0x1E2438, 0.94f)
            tokyoRect(cv, vx + vw * 0.16f, vy + vh * 0.79f, vw * 0.46f, vh * 0.045f, 0x9FE8FF, (0.35f + 0.45f * lightsOn))
        }
        2 -> {
            // Insegna bassa e menu illuminato.
            val neon = TOKYO_SIGN_COLORS[(seed shr 8) % TOKYO_SIGN_COLORS.size]
            if (cfg.quality < 2) tokyoGlowRect(cv, px + bw * 0.12f, shopY - H * 0.020f, bw * 0.76f, H * 0.018f, neon, 0.14f * night)
            tokyoRoundRect(cv, px + bw * 0.14f, shopY - H * 0.018f, bw * 0.72f, H * 0.016f, 3f * dens, lerpC(0xF2EEE4, 0x0A0C22, min(1f, night * 1.7f)), 0.97f)
            p.textAlign = Paint.Align.CENTER
            val shopLabel = (seed shr 10) % TOKYO_BILLBOARDS.size
            val shopFit = min(H * 0.011f, bw * 0.72f * 0.90f / tokyoBillboardEm(shopLabel))
            if (shopFit >= 4f * dens) {
                p.isFakeBoldText = true
                p.isSubpixelText = true
                p.textSize = tokyoQSize(shopFit)
                p.color = withA(
                    lerpC(shade(neon, 0.7f), neon, min(1f, night * 1.7f)),
                    (0.72f + 0.28f * min(1f, night * 1.7f))
                )
                cv.drawText(TOKYO_BILLBOARDS[shopLabel], px + bw * 0.5f, shopY - H * 0.006f, p)
                p.isSubpixelText = false
                p.isFakeBoldText = false
            }
            p.textAlign = Paint.Align.LEFT
        }
        3 -> {
            // Porta scorrevole e piccola lanterna singola.
            tokyoRect(cv, px + bw * 0.38f, shopY + shopH * 0.28f, bw * 0.24f, shopH * 0.72f, 0x2B2118, 0.96f)
            p.color = withA(0xE5392E, (0.55f + 0.45f * lightsOn))
            rf.set(px + bw * 0.78f, shopY - H * 0.018f, px + bw * 0.94f, shopY + H * 0.004f)
            cv.drawOval(rf, p)
        }
        4 -> {
            // Vetrine ampie da negozio aperto fino a tardi.
            for (j in 0 until 3) {
                tokyoRect(
                    cv, px + bw * (0.12f + j * 0.27f), shopY + shopH * 0.30f,
                    bw * 0.21f, shopH * 0.52f,
                    if (j == 1) cool else warm, (0.35f + 0.55f * lightsOn)
                )
            }
        }
        else -> {
            // Tendina noren e menu illuminato accanto alla porta.
            for (j in 0 until 3) {
                tokyoRect(
                    cv, px + bw * (0.16f + j * 0.18f), shopY + shopH * 0.30f,
                    bw * 0.14f, shopH * 0.36f, 0x243B6B, 0.92f
                )
            }
            tokyoRoundRect(
                cv, px + bw * 0.72f, shopY + shopH * 0.28f, bw * 0.16f, shopH * 0.48f,
                3f * dens, 0xFFF3C4, (0.45f + 0.50f * lightsOn)
            )
        }
    }
}

private fun SceneRenderer.tokyoDrawTokyoTower(cv: Canvas) {
    // Ancorata al mondo a Shinjuku (ph 0.07), parallasse del livello mid.
    val cx = tokyoScreenX(0.07f, TokyoPhases.MID_F)
    val h = H * 0.43f
    val w = W * 0.17f
    if (cx < -w || cx > W + w) return
    val base = baseY + H * 0.01f
    val topY = base - h
    val col = lerpC(0xD94F30, 0xFF6A2A, night)
    val alpha = 0.72f + 0.28f * night

    if (night > 0.08f) {
        tokyoSoftGlow(cv, cx, base - h * 0.55f, w * 0.95f, 0xFF6A2A, 0.12f * night * alpha)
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
    // Ancorata al mondo a Shinjuku (ph 0.155), parallasse del livello far.
    val cx = tokyoScreenX(0.155f, TokyoPhases.FAR_F)
    val h = H * 0.54f
    val w = W * 0.105f
    if (cx < -w || cx > W + w) return
    val base = baseY + H * 0.01f
    val topY = base - h
    val lightPhase = fmod(lastT * 0.035f, 3f)
    val lightCol = when {
        lightPhase < 1f -> lerpC(0x59D4FF, 0x9B6BFF, lightPhase)
        lightPhase < 2f -> lerpC(0x9B6BFF, 0xFFC857, lightPhase - 1f)
        else -> lerpC(0xFFC857, 0x59D4FF, lightPhase - 2f)
    }
    val body = lerpC(0xB9C4D6, shade(lightCol, 0.72f), night * 0.75f)
    val alpha = 0.68f + 0.32f * night

    if (night > 0.08f) {
        tokyoSoftGlow(cv, cx, base - h * 0.58f, w * 1.25f, lightCol, 0.11f * night * alpha)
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

private val TOKYO_HOZO_PILLARS = floatArrayOf(0.02f, 0.20f, 0.35f, 0.60f, 0.75f, 0.93f)

/** Tetto a falde con gronde rialzate e travetti chiari sotto il bordo. */
private fun SceneRenderer.tokyoHozoRoof(cv: Canvas, l: Float, r: Float, top: Float, bot: Float, col: Int) {
    val w = r - l
    val h = bot - top
    path.reset()
    path.moveTo(l, bot - h * 0.45f)
    path.quadTo(l + w * 0.12f, bot - h * 0.35f, l + w * 0.18f, top)
    path.lineTo(r - w * 0.18f, top)
    path.quadTo(r - w * 0.12f, bot - h * 0.35f, r, bot - h * 0.45f)
    path.lineTo(r - w * 0.04f, bot)
    path.lineTo(l + w * 0.04f, bot)
    path.close()
    p.shader = null
    p.style = Paint.Style.FILL
    p.color = op(col)
    cv.drawPath(path, p)
    tokyoRect(cv, l + w * 0.18f, top, w * 0.64f, h * 0.14f, shade(col, 0.72f))
    tokyoRect(cv, l + w * 0.04f, bot, w * 0.92f, h * 0.16f, 0x8E1F1A)
    for (i in 0 until 22) {
        tokyoRect(cv, l + w * (0.06f + i * 0.041f), bot + h * 0.03f, w * 0.014f, h * 0.10f, 0xF2E4C8, 0.9f)
    }
}

/** Hozomon del Senso-ji con pagoda a cinque piani. */
private fun SceneRenderer.tokyoDrawSensoji(cv: Canvas, state: TokyoSeasonalState) {
    val w = W * 0.54f
    // Ancorato al mondo nel quartiere vecchio (ph 0.39), livello near.
    val x = tokyoScreenX(0.39f, TokyoPhases.NEAR_F) - w * 0.5f
    if (x > W + W * 0.18f || x + w < -W * 0.18f) return
    val base = baseY + H * 0.012f
    val gh = H * 0.215f
    val gy = base - gh
    val gx = x + w * 0.31f
    val gw = w * 0.67f
    val red = lerpC(0xC4281E, 0xE8432A, night * 0.6f)
    val roof = lerpC(0x756A5E, 0x332D34, night)

    if (state.hatsumode && night > 0.08f) {
        tokyoSoftGlow(cv, x + w * 0.5f, gy + gh * 0.5f, w * 0.68f, 0xFFC857, 0.30f * night)
    }

    // Recinto del tempio: muro chiaro con tegole e selciato.
    val wl = x - W * 0.16f
    val ww = w + W * 0.32f
    tokyoRect(cv, wl, base - H * 0.048f, ww, H * 0.048f, lerpC(0xE6DCC6, 0x6E6470, night))
    tokyoRect(cv, wl, base - H * 0.056f, ww, H * 0.010f, roof)
    tokyoRect(cv, wl, base - H * 0.012f, ww, H * 0.020f, lerpC(0xA8A095, 0x454052, night))

    // Pagoda.
    val pc = x + w * 0.14f
    val pw = w * 0.29f
    val ph = H * 0.30f
    tokyoRect(cv, pc - pw * 0.26f, base - ph * 0.90f, pw * 0.52f, ph * 0.90f, shade(red, 0.85f))
    for (i in 0 until 5) {
        val rw = pw * (1.0f - i * 0.085f)
        val ry = base - ph * (0.30f + i * 0.155f)
        tokyoHozoRoof(cv, pc - rw * 0.5f, pc + rw * 0.5f, ry - ph * 0.045f, ry, roof)
        if (night > 0.1f) {
            tokyoRect(cv, pc - pw * 0.08f, ry + ph * 0.022f, pw * 0.16f, ph * 0.048f, 0xFFD88A, night)
        }
    }
    // Guglia dorata con anelli.
    val tip = base - ph * 1.14f
    tokyoLine(cv, pc, base - ph * 0.96f, pc, tip, 0xE0AE3C, 1f, 3f)
    for (i in 0 until 6) {
        tokyoRect(cv, pc - pw * 0.05f, tip + ph * (0.025f + i * 0.022f), pw * 0.10f, ph * 0.010f, 0xF2C44E)
    }

    // Piano superiore.
    tokyoRect(cv, gx + gw * 0.08f, gy + gh * 0.14f, gw * 0.84f, gh * 0.24f, red)
    for (i in 0 until 8) {
        val wx = gx + gw * (0.11f + i * 0.102f)
        tokyoRect(cv, wx, gy + gh * 0.21f, gw * 0.065f, gh * 0.08f, lerpC(0xF4EBDD, 0xFFD27A, night))
    }
    tokyoRect(cv, gx + gw * 0.05f, gy + gh * 0.31f, gw * 0.90f, gh * 0.018f, shade(red, 1.15f))
    tokyoHozoRoof(cv, gx - gw * 0.07f, gx + gw * 1.07f, gy, gy + gh * 0.16f, roof)

    // Piano terra: vano scuro, pannelli verdi e pilastri.
    tokyoRect(cv, gx + gw * 0.04f, gy + gh * 0.49f, gw * 0.92f, gh * 0.51f, lerpC(0x3A1612, 0x5A2A18, night))
    tokyoRect(cv, gx + gw * 0.04f, gy + gh * 0.49f, gw * 0.92f, gh * 0.07f, red)
    for (side in 0 until 2) {
        val l = gx + gw * (if (side == 0) 0.07f else 0.80f)
        tokyoRect(cv, l, gy + gh * 0.83f, gw * 0.13f, gh * 0.13f, lerpC(0x4FA377, 0x2F6A55, night))
        for (i in 1 until 5) {
            tokyoRect(cv, l + gw * 0.026f * i, gy + gh * 0.83f, gw * 0.006f, gh * 0.13f, 0x23503C, 0.8f)
        }
    }
    for (i in TOKYO_HOZO_PILLARS.indices) {
        val px = gx + gw * TOKYO_HOZO_PILLARS[i]
        tokyoRect(cv, px, gy + gh * 0.49f, gw * 0.05f, gh * 0.51f, red)
        tokyoRect(cv, px - gw * 0.005f, base - gh * 0.045f, gw * 0.06f, gh * 0.045f, 0x1E1A1C)
    }
    tokyoHozoRoof(cv, gx - gw * 0.10f, gx + gw * 1.10f, gy + gh * 0.36f, gy + gh * 0.50f, roof)

    // Targa dorata.
    val cx = gx + gw * 0.5f
    tokyoRect(cv, cx - gw * 0.058f, gy + gh * 0.145f, gw * 0.116f, gh * 0.225f, 0xD9A93A)
    tokyoRect(cv, cx - gw * 0.044f, gy + gh * 0.157f, gw * 0.088f, gh * 0.201f, 0x1F4A38)
    p.style = Paint.Style.FILL
    p.textAlign = Paint.Align.CENTER
    p.isFakeBoldText = true
    p.textSize = min(gh * 0.060f, gw * 0.075f)
    p.color = withA(0xFFD866, 1f)
    cv.drawText("浅", cx, gy + gh * 0.215f, p)
    cv.drawText("草", cx, gy + gh * 0.280f, p)
    cv.drawText("寺", cx, gy + gh * 0.345f, p)

    // Lanterne laterali nere e oro.
    val ly = gy + gh * 0.70f
    for (side in 0 until 2) {
        val lx = gx + gw * (if (side == 0) 0.30f else 0.70f)
        if (night > 0.08f) tokyoSoftGlow(cv, lx, ly, gw * 0.13f, 0xFFC060, 0.55f * night)
        rf.set(lx - gw * 0.045f, ly - gh * 0.10f, lx + gw * 0.045f, ly + gh * 0.10f)
        p.color = op(0x241A16)
        cv.drawOval(rf, p)
        rf.inset(gw * 0.015f, gh * 0.035f)
        p.color = withA(0xE8B84A, 0.75f + 0.25f * lightsOn)
        cv.drawOval(rf, p)
    }

    // Grande lanterna rossa.
    if (night > 0.08f) tokyoSoftGlow(cv, cx, ly, gw * 0.30f, 0xFF6A3C, 0.60f * night)
    p.color = withA(lerpC(0xD12A20, 0xFF4A2C, night), 1f)
    rf.set(cx - gw * 0.095f, ly - gh * 0.17f, cx + gw * 0.095f, ly + gh * 0.17f)
    cv.drawRoundRect(rf, gw * 0.07f, gh * 0.07f, p)
    tokyoRect(cv, cx - gw * 0.065f, ly - gh * 0.19f, gw * 0.13f, gh * 0.03f, 0x1E1614)
    tokyoRect(cv, cx - gw * 0.065f, ly + gh * 0.16f, gw * 0.13f, gh * 0.03f, 0x1E1614)
    p.textSize = min(gh * 0.092f, gw * 0.13f)
    p.color = withA(0x140A0A, 0.95f)
    cv.drawText("小", cx, ly - gh * 0.065f, p)
    cv.drawText("舟", cx, ly + gh * 0.035f, p)
    cv.drawText("町", cx, ly + gh * 0.135f, p)
    p.isFakeBoldText = false
    p.textAlign = Paint.Align.LEFT

    if (state.hatsumode) {
        for (i in 0 until 5) {
            val hx = gx + gw * (0.08f + i * 0.21f)
            val hy = gy + gh * 0.55f
            p.color = withA(0xFFB84A, 0.55f + 0.45f * lightsOn)
            rf.set(hx - W * 0.010f, hy - H * 0.008f, hx + W * 0.010f, hy + H * 0.008f)
            cv.drawOval(rf, p)
        }
    }
}


/**
 * Mare sempre disegnato dietro i livelli, a schermo intero e senza
 * ritagli: orizzonte, colline lontane, acqua e riflessi. In città lo
 * coprono gli edifici; in costa e sul mare si apre l'acqua vera.
 */
private fun SceneRenderer.tokyoDrawSea(cv: Canvas) {
    val horizon = baseY - H * 0.175f
    val base = baseY + H * 0.012f

    // Colline lontane sull'orizzonte: basse e morbide, nessuna skyline.
    val hillCol = lerpC(0x7FA3B8, 0x2C4470, night)
    p.style = Paint.Style.FILL
    p.shader = null
    p.xfermode = null
    p.color = withA(hillCol, 0.55f)
    path.reset()
    path.moveTo(0f, horizon + 2f)
    var hx = 0f
    while (hx <= W) {
        val t = hx / W
        val y = horizon - H * (0.018f + 0.020f * (0.5f + 0.5f * sin(t * 9.0f + 1.7f)))
        path.lineTo(hx, y)
        hx += W * 0.05f
    }
    path.lineTo(W, horizon + 2f)
    path.close()
    cv.drawPath(path, p)

    // Acqua aperta dal livello dell'orizzonte fino al lungomare.
    var waterTop = lerpC(0x4A9CC4, 0x1E548C, night)
    var waterBot = lerpC(0x1E6C96, 0x0E3264, night)
    waterTop = lerpC(waterTop, gray(waterTop), cover * 0.35f)
    waterBot = lerpC(waterBot, gray(waterBot), cover * 0.35f)
    p.color = op(0xFFFFFF)
    p.shader = LinearGradient(0f, horizon, 0f, base, op(waterTop), op(waterBot), Shader.TileMode.CLAMP)
    cv.drawRect(0f, horizon, W, base, p)
    p.shader = null
    tokyoRect(cv, 0f, horizon, W, max(1f, 1.6f * dens), 0xDFF4FF, 0.35f + 0.30f * night)

    // Luccichii e riflessi colorati sulla superficie.
    for (i in 0 until 24) {
        val h = hash(i, 91, 7)
        val period = W * 1.35f
        val lx = fmod((h % 1000) / 1000f * period - scroll * 0.045f, period) - W * 0.18f
        val row = ((h shr 10) % 100) / 100f
        val ly = horizon + (base - horizon) * (0.08f + row * 0.86f)
        val len = W * (0.014f + row * 0.035f)
        val col = if (night > 0.25f) TOKYO_SIGN_COLORS[i % TOKYO_SIGN_COLORS.size] else 0xFFFFFF
        val twinkle = 0.65f + 0.35f * sin(lastT * 1.7f + i * 1.31f)
        tokyoRect(cv, lx, ly, len, max(1f, 1.7f * dens), col, (0.16f + 0.48f * night) * twinkle)
    }

}

private fun SceneRenderer.tokyoDrawRainbowBridge(cv: Canvas, centerX: Float, deckY: Float) {
    // Ponte sospeso ancorato: copre tutto il vuoto del mare alla parallasse
    // della costa lontana (FAR_F) e atterra su due promontori, uno per lato.
    // Impalcato, cavi e piloni stanno sempre fermi rispetto alle coste.
    val halfGap = TokyoPhases.SEA_WIDTHS * TokyoPhases.FAR_F * 0.5f * W
    val xL = centerX - halfGap
    val xR = centerX + halfGap
    if (xL - W * 0.10f > W || xR + W * 0.10f < 0f) return
    val waterY = baseY - H * 0.055f
    val towerH = H * 0.118f
    val col = lerpC(0xD8DEE8, 0xAFC8EE, night)
    val pierCol = lerpC(0x8A97A8, 0x4E6088, night)
    val landCol = lerpC(0x6E7F72, 0x36536E, night)
    val alpha = 0.58f + 0.40f * night
    val landAlpha = 0.80f + 0.18f * night

    // Promontori d'approdo: la sommità arriva alla quota dell'impalcato e
    // la parte esterna sta dietro ai magazzini della costa lontana.
    p.style = Paint.Style.FILL
    p.shader = null
    p.xfermode = null
    p.color = withA(landCol, landAlpha)
    path.reset()
    path.moveTo(xL - W * 0.24f, waterY + H * 0.014f)
    path.quadTo(xL - W * 0.15f, deckY + H * 0.004f, xL - W * 0.04f, deckY + H * 0.003f)
    path.lineTo(xL + W * 0.05f, deckY + H * 0.003f)
    path.quadTo(xL + W * 0.11f, deckY + H * 0.010f, xL + W * 0.16f, waterY + H * 0.014f)
    path.close()
    cv.drawPath(path, p)
    path.reset()
    path.moveTo(xR + W * 0.24f, waterY + H * 0.014f)
    path.quadTo(xR + W * 0.15f, deckY + H * 0.004f, xR + W * 0.04f, deckY + H * 0.003f)
    path.lineTo(xR - W * 0.05f, deckY + H * 0.003f)
    path.quadTo(xR - W * 0.11f, deckY + H * 0.010f, xR - W * 0.16f, waterY + H * 0.014f)
    path.close()
    cv.drawPath(path, p)

    // Impalcato continuo da un promontorio all'altro e suo riflesso.
    tokyoRect(cv, xL - W * 0.02f, deckY, (xR - xL) + W * 0.04f, H * 0.008f, col, alpha)
    tokyoRect(cv, xL + W * 0.16f, waterY + H * 0.010f, (xR - xL) - W * 0.32f, max(1f, 2f * dens), col, 0.16f + 0.20f * night)

    // Due piloni con torre, fondati in acqua.
    val tx1 = centerX - W * 0.40f
    val tx2 = centerX + W * 0.40f
    for (i in 0 until 2) {
        val tx = if (i == 0) tx1 else tx2
        tokyoRect(cv, tx - W * 0.010f, deckY, W * 0.020f, waterY - deckY + H * 0.014f, pierCol, alpha)
        tokyoRect(cv, tx - W * 0.026f, waterY + H * 0.002f, W * 0.052f, H * 0.010f, pierCol, alpha * 0.9f)
        tokyoRect(cv, tx - W * 0.034f, waterY + H * 0.014f, W * 0.068f, max(1f, 1.6f * dens), 0xEAF6FF, 0.22f + 0.25f * night)
        tokyoRect(cv, tx - W * 0.009f, deckY - towerH, W * 0.018f, towerH, col, alpha)
        tokyoRect(cv, tx - W * 0.023f, deckY - towerH * 0.72f, W * 0.046f, H * 0.007f, col, alpha)
        tokyoRect(cv, tx - W * 0.023f, deckY - towerH * 0.38f, W * 0.046f, H * 0.007f, col, alpha)
        if (night > 0.08f) {
            p.color = withA(0x9FE8FF, night * 0.85f)
            cv.drawCircle(tx, deckY - towerH, 2.6f * dens, p)
        }
    }

    // Cavo principale: ancorato ai due promontori, passa sopra le torri.
    val ax1 = xL + W * 0.02f
    val ax2 = xR - W * 0.02f
    val aY = deckY - H * 0.004f
    val topY = deckY - towerH
    val sideCtrlY = (aY + topY) * 0.5f + H * 0.012f
    val midCtrlY = deckY + towerH * 0.64f // minimo del cavo a 0.18 della torre sopra l'impalcato
    p.style = Paint.Style.STROKE
    p.strokeWidth = max(1.2f, 2.2f * dens)
    p.color = withA(col, alpha * 0.92f)
    path.reset()
    path.moveTo(ax1, aY)
    path.quadTo((ax1 + tx1) * 0.5f, sideCtrlY, tx1, topY)
    path.quadTo(centerX, midCtrlY, tx2, topY)
    path.quadTo((tx2 + ax2) * 0.5f, sideCtrlY, ax2, aY)
    cv.drawPath(path, p)
    p.style = Paint.Style.FILL

    // Pendini verticali dal cavo all'impalcato e luci notturne.
    for (i in 0..20) {
        val lx = ax1 + (ax2 - ax1) * (i / 20f)
        val cableY = when {
            lx <= tx1 -> tokyoQuadY(aY, sideCtrlY, topY, (lx - ax1) / (tx1 - ax1))
            lx <= tx2 -> tokyoQuadY(topY, midCtrlY, topY, (lx - tx1) / (tx2 - tx1))
            else -> tokyoQuadY(topY, sideCtrlY, aY, (lx - tx2) / (ax2 - tx2))
        }
        if (cableY < deckY - H * 0.006f) {
            tokyoLine(cv, lx, cableY, lx, deckY, col, alpha * 0.40f, 1f)
        }
        if (night > 0.08f) {
            val c = TOKYO_SIGN_COLORS[i % TOKYO_SIGN_COLORS.size]
            p.color = withA(c, night * 0.95f)
            cv.drawCircle(lx, deckY - H * 0.005f, 2.3f * dens, p)
            tokyoRect(cv, lx - 1.2f * dens, waterY + H * 0.016f, 2.4f * dens, H * 0.026f, c, 0.26f * night)
        }
    }
}

/** Quota di una curva quadratica [y0, yc, y1] al parametro [u] (0..1). */
private fun tokyoQuadY(y0: Float, yc: Float, y1: Float, u: Float): Float {
    val v = 1f - u
    return v * v * y0 + 2f * v * u * yc + u * u * y1
}

private const val TOKYO_VOLCANO_STEPS = 18

/**
 * Vulcano conico con pendio concavo, piede nascosto sotto la collina
 * dell'isola (va disegnato prima della terra). [vx] è l'asse, [waterY] la
 * linea d'acqua dell'isola, [w] la larghezza dell'isola.
 */
private fun SceneRenderer.tokyoDrawIslandVolcano(cv: Canvas, vx: Float, waterY: Float, w: Float) {
    val vBase = waterY - H * 0.006f
    val vPeak = waterY - H * 0.185f
    val rise = vBase - vPeak
    val halfBase = w * 0.30f
    val topHalf = w * 0.040f
    val rock = lerpC(0x7A5F52, 0x4B3D63, night)

    p.style = Paint.Style.FILL
    p.shader = null
    p.xfermode = null
    path.reset()
    path.moveTo(vx - halfBase, vBase)
    for (i in 1..TOKYO_VOLCANO_STEPS) {
        val s = 1f - i / TOKYO_VOLCANO_STEPS.toFloat()
        path.lineTo(vx - topHalf - (halfBase - topHalf) * s, vBase - rise * (1f - s).pow(1.35f))
    }
    path.lineTo(vx + topHalf, vPeak)
    for (i in 1..TOKYO_VOLCANO_STEPS) {
        val s = i / TOKYO_VOLCANO_STEPS.toFloat()
        path.lineTo(vx + topHalf + (halfBase - topHalf) * s, vBase - rise * (1f - s).pow(1.35f))
    }
    path.close()
    p.color = op(rock)
    cv.drawPath(path, p)

    // Versante destro in ombra, dentro la stessa sagoma.
    path.reset()
    path.moveTo(vx, vPeak)
    path.lineTo(vx + topHalf, vPeak)
    for (i in 1..TOKYO_VOLCANO_STEPS) {
        val s = i / TOKYO_VOLCANO_STEPS.toFloat()
        path.lineTo(vx + topHalf + (halfBase - topHalf) * s, vBase - rise * (1f - s).pow(1.35f))
    }
    path.lineTo(vx + w * 0.03f, vBase)
    path.close()
    p.color = withA(0x000000, 0.16f)
    cv.drawPath(path, p)

    // Colata chiara dal cratere, sul versante illuminato.
    path.reset()
    path.moveTo(vx - w * 0.012f, vPeak + H * 0.010f)
    path.quadTo(vx - w * 0.034f, vPeak + rise * 0.30f, vx - w * 0.070f, vPeak + rise * 0.60f)
    path.lineTo(vx - w * 0.040f, vPeak + rise * 0.60f)
    path.quadTo(vx - w * 0.010f, vPeak + rise * 0.30f, vx + w * 0.012f, vPeak + H * 0.010f)
    path.close()
    p.color = withA(lerpC(0x9A7A62, 0xFF8A3C, night), 0.30f + 0.45f * night)
    cv.drawPath(path, p)

    if (night > 0.06f) {
        tokyoSoftGlow(cv, vx, vPeak + H * 0.018f, w * 0.13f, 0xFF7A3C, 0.22f * night)
    }
    rf.set(vx - topHalf, vPeak - H * 0.008f, vx + topHalf, vPeak + H * 0.010f)
    p.color = withA(lerpC(0x8A6A52, 0xFF8A3C, night), 0.75f + 0.25f * night)
    cv.drawOval(rf, p)
    for (i in 0 until 4) {
        val t = fmod(lastT * 0.05f + i / 4f, 1f)
        val sx = vx + sin(lastT * 0.5f + i) * W * 0.012f + wind.screenXNorm * W * 0.040f * t
        val sy = vPeak - H * (0.014f + t * 0.080f)
        val r = W * (0.018f + t * 0.036f)
        p.color = withA(lerpC(0xFFFFFF, 0xB9C8E8, night), (1f - t) * 0.34f * (1f - cover * 0.5f))
        cv.drawCircle(sx, sy, r, p)
    }
}

private fun SceneRenderer.tokyoDrawIsland(cv: Canvas, cx: Float, horizon: Float, base: Float) {
    // L'isola usa la parallasse della costa lontana (FAR_F), come il ponte:
    // è larga meno del vuoto del mare, quindi non tocca mai i palazzi.
    val w = W * 0.98f
    if (cx + w * 0.66f < 0f || cx - w * 0.66f > W) return
    // Linea d'acqua davanti all'isola: la terra ci entra con coste
    // inclinate, senza base squadrata sotto il livello del mare.
    val waterY = baseY - H * 0.038f
    val shoreY = waterY

    // Il vulcano nasce dietro la collina: la terra copre il suo piede, così
    // poggia sull'isola e non può partire dall'acqua.
    tokyoDrawIslandVolcano(cv, cx - w * 0.22f, waterY, w)

    // Massa unica dell'isola: promontori che si assottigliano in acqua,
    // colline di raccordo e altopiano basso per castello e faro.
    val land = lerpC(0x5E7A5A, 0x36536E, night)
    val landDark = shade(land, 0.70f)
    path.reset()
    path.moveTo(cx - w * 0.62f, waterY + H * 0.006f)
    path.quadTo(cx - w * 0.54f, waterY - H * 0.020f, cx - w * 0.44f, waterY - H * 0.038f)
    path.quadTo(cx - w * 0.34f, waterY - H * 0.058f, cx - w * 0.18f, waterY - H * 0.066f)
    path.quadTo(cx + w * 0.02f, waterY - H * 0.082f, cx + w * 0.22f, waterY - H * 0.064f)
    path.quadTo(cx + w * 0.40f, waterY - H * 0.052f, cx + w * 0.50f, waterY - H * 0.034f)
    path.quadTo(cx + w * 0.58f, waterY - H * 0.016f, cx + w * 0.62f, waterY + H * 0.006f)
    path.quadTo(cx + w * 0.30f, waterY + H * 0.020f, cx, waterY + H * 0.018f)
    path.quadTo(cx - w * 0.32f, waterY + H * 0.020f, cx - w * 0.62f, waterY + H * 0.006f)
    path.close()
    p.color = op(land)
    cv.drawPath(path, p)
    // Fascia rocciosa lungo la costa, segue la stessa curva.
    path.reset()
    path.moveTo(cx - w * 0.62f, waterY + H * 0.006f)
    path.quadTo(cx - w * 0.44f, waterY - H * 0.030f, cx - w * 0.18f, waterY - H * 0.040f)
    path.quadTo(cx + w * 0.10f, waterY - H * 0.052f, cx + w * 0.34f, waterY - H * 0.038f)
    path.quadTo(cx + w * 0.54f, waterY - H * 0.022f, cx + w * 0.62f, waterY + H * 0.006f)
    path.quadTo(cx + w * 0.30f, waterY + H * 0.020f, cx, waterY + H * 0.018f)
    path.quadTo(cx - w * 0.32f, waterY + H * 0.020f, cx - w * 0.62f, waterY + H * 0.006f)
    path.close()
    p.color = withA(landDark, 0.62f)
    cv.drawPath(path, p)
    // Schiuma e frangiflutti ai due promontori.
    p.style = Paint.Style.STROKE
    p.strokeWidth = max(1f, 2f * dens)
    p.color = withA(0xEAF6FF, 0.34f + 0.34f * night)
    path.reset()
    path.moveTo(cx - w * 0.64f, waterY + H * 0.010f)
    path.quadTo(cx - w * 0.30f, waterY - H * 0.006f, cx, waterY - H * 0.002f)
    path.quadTo(cx + w * 0.32f, waterY - H * 0.006f, cx + w * 0.64f, waterY + H * 0.010f)
    cv.drawPath(path, p)
    p.style = Paint.Style.FILL
    for (i in 0 until 7) {
        val side = if (i < 4) -1f else 1f
        val rx = cx + side * w * (0.52f + (i % 4) * 0.035f)
        val ry = waterY + H * (0.008f + (i % 2) * 0.006f)
        rf.set(rx - W * 0.016f, ry - H * 0.007f, rx + W * 0.016f, ry + H * 0.007f)
        p.color = withA(lerpC(0x6E7A72, 0x3E4E66, night), 0.92f)
        cv.drawOval(rf, p)
    }

    // Luci calde sulle pendici basse e riflesso in acqua.
    for (i in 0 until 20) {
        val h = hash(i, 97, 13)
        val lx = cx + ((h % 1000) / 1000f - 0.5f) * w * 0.86f
        val ly = shoreY - H * (0.014f + ((h shr 10) % 52) / 1000f)
        val col = if (i % 5 == 0) TOKYO_SIGN_COLORS[i % TOKYO_SIGN_COLORS.size] else 0xFFD890
        p.color = withA(col, 0.25f + 0.75f * lightsOn)
        cv.drawCircle(lx, ly, (1.6f + (h shr 16) % 3) * dens, p)
        if (night > 0.15f && i % 3 == 0) {
            tokyoRect(cv, lx - 1.1f * dens, waterY + H * 0.014f, 2.2f * dens, H * 0.026f, col, 0.26f * night)
        }
    }

    // Castello sull'altopiano, faro sul promontorio destro con base
    // rocciosa, galeone in acqua davanti all'isola con molo basso.
    tokyoDrawIslandCastle(cv, cx + w * 0.20f, waterY - H * 0.052f, w)
    path.reset()
    path.moveTo(cx + w * 0.43f, waterY + H * 0.008f)
    path.quadTo(cx + w * 0.50f, waterY - H * 0.034f, cx + w * 0.56f, waterY - H * 0.030f)
    path.quadTo(cx + w * 0.62f, waterY - H * 0.012f, cx + w * 0.64f, waterY + H * 0.008f)
    path.close()
    p.color = op(landDark)
    cv.drawPath(path, p)
    tokyoDrawLighthouse(cv, cx + w * 0.52f, waterY - H * 0.020f)
    // Molo in acqua e galeone ormeggiato davanti, non sul prato.
    tokyoRect(cv, cx - w * 0.02f, waterY + H * 0.010f, w * 0.34f, H * 0.008f, lerpC(0x8A6A52, 0x4E3A44, night), 0.95f)
    for (i in 0 until 4) {
        val px = cx + w * (0.02f + i * 0.09f)
        tokyoRect(cv, px, waterY + H * 0.016f, max(1.4f, 2.4f * dens), H * 0.018f, lerpC(0x6E5240, 0x3A2E3A, night), 0.9f)
    }
    tokyoDrawGalleon(cv, cx + w * 0.05f, waterY + H * 0.020f, w * 0.42f)
}

private fun SceneRenderer.tokyoDrawIslandCastle(cv: Canvas, cx: Float, base: Float, islandW: Float) {
    val w = islandW * 0.17f
    val wall = lerpC(0xEED9B8, 0xB98A72, night)
    val roof = lerpC(0x2E7D8C, 0x1E5E74, night)
    // Corpo principale, torre laterale e tetti.
    tokyoRect(cv, cx - w * 0.50f, base - H * 0.095f, w, H * 0.095f, wall)
    tokyoRect(cv, cx - w * 0.18f, base - H * 0.145f, w * 0.38f, H * 0.145f, shade(wall, 1.05f))
    path.reset()
    path.moveTo(cx - w * 0.58f, base - H * 0.095f)
    path.lineTo(cx, base - H * 0.132f)
    path.lineTo(cx + w * 0.58f, base - H * 0.095f)
    path.close()
    p.color = op(roof)
    cv.drawPath(path, p)
    path.reset()
    path.moveTo(cx - w * 0.26f, base - H * 0.145f)
    path.lineTo(cx + w * 0.01f, base - H * 0.185f)
    path.lineTo(cx + w * 0.28f, base - H * 0.145f)
    path.close()
    cv.drawPath(path, p)
    // Finestre calde, arco e filo di luci.
    for (r in 0 until 3) {
        for (c in 0 until 4) {
            tokyoRoundRect(
                cv, cx - w * 0.40f + c * w * 0.22f, base - H * (0.078f - r * 0.026f),
                w * 0.10f, H * 0.014f, 3f * dens, 0xFFE2A3,
                0.30f + 0.70f * lightsOn
            )
        }
    }
    p.color = withA(0x2A1E2E, 0.94f)
    rf.set(cx - w * 0.13f, base - H * 0.045f, cx + w * 0.13f, base + H * 0.010f)
    cv.drawArc(rf, 180f, 180f, true, p)
    cv.drawRect(cx - w * 0.13f, base - H * 0.022f, cx + w * 0.13f, base, p)
    if (night > 0.08f) {
        tokyoSoftGlow(cv, cx, base - H * 0.08f, w * 0.70f, 0xFFC857, 0.14f * night)
        for (i in 0 until 9) {
            val lx = cx - w * 0.52f + i * w * 0.13f
            val ly = base - H * 0.098f + sin(i * 1.1f) * H * 0.004f
            p.color = withA(TOKYO_SIGN_COLORS[i % TOKYO_SIGN_COLORS.size], night * 0.95f)
            cv.drawCircle(lx, ly, 2.2f * dens, p)
        }
    }
}

private fun SceneRenderer.tokyoDrawTaperBand(
    cv: Canvas, cx: Float, base: Float, h: Float, bw: Float, tw: Float,
    t0: Float, t1: Float, col: Int
) {
    val w0 = bw + (tw - bw) * t0
    val w1 = bw + (tw - bw) * t1
    path.reset()
    path.moveTo(cx - w0 * 0.5f, base - h * t0)
    path.lineTo(cx + w0 * 0.5f, base - h * t0)
    path.lineTo(cx + w1 * 0.5f, base - h * t1)
    path.lineTo(cx - w1 * 0.5f, base - h * t1)
    path.close()
    p.color = withA(col, 1f)
    cv.drawPath(path, p)
}

private fun SceneRenderer.tokyoDrawLighthouse(cv: Canvas, x: Float, base: Float) {
    // [x] è l'asse del faro. Torre a tronco di cono, bassa e tozza, più
    // bassa della torre del castello; galleria, lanterna e cupola in cima.
    p.style = Paint.Style.FILL
    p.shader = null
    p.xfermode = null
    val bw = W * 0.044f
    val tw = bw * 0.70f
    val h = H * 0.100f
    val tower = lerpC(0xF2EEE4, 0xD8D2E8, night)
    tokyoRect(cv, x - bw * 0.62f, base - H * 0.008f, bw * 1.24f, H * 0.016f, lerpC(0x6E6A64, 0x3E4056, night))
    tokyoDrawTaperBand(cv, x, base, h, bw, tw, 0f, 1f, tower)
    tokyoDrawTaperBand(cv, x, base, h, bw, tw, 0.26f, 0.44f, 0xD9362B)
    tokyoDrawTaperBand(cv, x, base, h, bw, tw, 0.64f, 0.80f, 0xD9362B)

    val topY = base - h
    tokyoRect(cv, x - tw * 0.78f, topY - H * 0.006f, tw * 1.56f, H * 0.006f, 0x2E3448)
    val lw = tw * 0.60f
    val lh = H * 0.020f
    val lanternTop = topY - H * 0.006f - lh
    tokyoRect(cv, x - lw * 0.5f, lanternTop, lw, lh, lerpC(0xFFF1C8, 0xFFE9A8, night), 0.35f + 0.65f * lightsOn)
    path.reset()
    path.moveTo(x - lw * 0.62f, lanternTop)
    path.lineTo(x, lanternTop - H * 0.014f)
    path.lineTo(x + lw * 0.62f, lanternTop)
    path.close()
    p.color = withA(0x2E3448, 1f)
    cv.drawPath(path, p)

    val lampX = x
    val lampY = lanternTop + lh * 0.5f
    if (night > 0.08f) {
        p.xfermode = Gfx.ADD
        p.color = withA(0xFFF1C8, 0.13f * night)
        path.reset()
        path.moveTo(lampX, lampY)
        path.lineTo(lampX - W * 0.30f, lampY + H * 0.035f)
        path.lineTo(lampX - W * 0.30f, lampY + H * 0.105f)
        path.close()
        cv.drawPath(path, p)
        p.xfermode = null
        tokyoSoftGlow(cv, lampX, lampY, W * 0.055f, 0xFFF1C8, 0.30f * night)
        tokyoRect(cv, lampX - 1.4f * dens, base + H * 0.010f, 2.8f * dens, H * 0.045f, 0xFFF1C8, 0.32f * night)
    }
    p.color = withA(0xFFF1C8, 0.45f + 0.55f * lightsOn)
    cv.drawCircle(lampX, lampY, 3.6f * dens, p)
}

private fun SceneRenderer.tokyoDrawGalleon(cv: Canvas, cx: Float, waterY: Float, shipW: Float) {
    val x = cx - shipW * 0.5f
    val hullTop = waterY - H * 0.032f
    val wood = lerpC(0x8A5636, 0x5E3A44, night)
    // Scafo e ponte.
    path.reset()
    path.moveTo(x, hullTop)
    path.lineTo(x + shipW, hullTop)
    path.lineTo(x + shipW * 0.88f, waterY + H * 0.012f)
    path.lineTo(x + shipW * 0.14f, waterY + H * 0.012f)
    path.close()
    p.color = op(wood)
    cv.drawPath(path, p)
    tokyoRect(cv, x + shipW * 0.07f, hullTop - H * 0.020f, shipW * 0.86f, H * 0.020f, shade(wood, 1.18f))
    tokyoRect(cv, x + shipW * 0.04f, hullTop + H * 0.006f, shipW * 0.92f, H * 0.006f, 0xD8A84A, 0.55f + 0.45f * lightsOn)
    // Alberi, pennoni e vele raccolte.
    for (i in 0 until 3) {
        val mx = x + shipW * (0.28f + i * 0.24f)
        val mh = H * (0.175f - abs(i - 1) * 0.028f)
        tokyoLine(cv, mx, hullTop - H * 0.012f, mx, hullTop - mh, 0x4A3226, 0.96f, 3f)
        tokyoLine(cv, mx - shipW * 0.12f, hullTop - mh * 0.80f, mx + shipW * 0.12f, hullTop - mh * 0.80f, 0x4A3226, 0.92f, 2.2f)
        tokyoLine(cv, mx - shipW * 0.10f, hullTop - mh * 0.56f, mx + shipW * 0.10f, hullTop - mh * 0.56f, 0x4A3226, 0.92f, 2.2f)
        path.reset()
        path.moveTo(mx - shipW * 0.11f, hullTop - mh * 0.78f)
        path.quadTo(mx, hullTop - mh * 0.66f, mx + shipW * 0.11f, hullTop - mh * 0.78f)
        path.lineTo(mx + shipW * 0.09f, hullTop - mh * 0.71f)
        path.quadTo(mx, hullTop - mh * 0.60f, mx - shipW * 0.09f, hullTop - mh * 0.71f)
        path.close()
        p.color = withA(lerpC(0xF2E6D0, 0xE4D2EE, night), 0.97f)
        cv.drawPath(path, p)
    }
    // Fili di luci tra gli alberi e oblò caldi.
    if (night > 0.06f) {
        for (seg in 0 until 2) {
            val x0 = x + shipW * (0.28f + seg * 0.24f)
            val x1 = x + shipW * (0.52f + seg * 0.24f)
            val top0 = hullTop - H * (0.175f - abs(seg - 1) * 0.028f)
            val top1 = hullTop - H * (0.175f - abs(seg) * 0.028f)
            for (i in 0..8) {
                val t = i / 8f
                val lx = x0 + (x1 - x0) * t
                val ly = top0 + (top1 - top0) * t +
                    sin(t * 3.14159f) * H * 0.018f
                p.color = withA(TOKYO_SIGN_COLORS[(i + seg * 3) % TOKYO_SIGN_COLORS.size], night * 0.95f)
                cv.drawCircle(lx, ly, 2.1f * dens, p)
            }
        }
        tokyoSoftGlow(cv, cx, hullTop - H * 0.07f, shipW * 0.50f, 0xFFC857, 0.12f * night)
    }
    for (i in 0 until 7) {
        val lx = x + shipW * (0.14f + i * 0.12f)
        tokyoRoundRect(cv, lx, hullTop + H * 0.014f, shipW * 0.045f, H * 0.010f, 3f * dens, 0xFFE2A3, 0.35f + 0.65f * lightsOn)
        if (night > 0.15f) {
            tokyoRect(cv, lx, waterY + H * 0.016f, shipW * 0.045f, H * 0.028f, 0xFFD890, 0.24f * night)
        }
    }
}

/**
 * Lungomare in costa e sul mare: ringhiera e lampioni caldi ancorati al
 * mondo (f = 0.30). In città non c'è; niente negozi o pali urbani qui.
 */
private fun SceneRenderer.tokyoDrawWaterfront(cv: Canvas) {
    val f = 0.30f
    val railY = baseY - H * 0.016f
    val railCol = lerpC(0x8F8CA0, 0xB9C8E8, night)
    // Ringhiera a segmenti in coordinate del mondo: ogni segmento esiste
    // solo se il suo ph è in costa o sul mare.
    val segWidths = 0.04f / f // larghezza mondo di un segmento da 0.04 W
    val world = tokyoWorldWidths()
    var n = ((world - 4f) / segWidths).toInt() - 1
    val nEnd = ((world + 4f) / segWidths).toInt() + 1
    while (n <= nEnd) {
        val segWorld = n * segWidths
        val ph = TokyoPhases.normalize(segWorld / TokyoPhases.TOKYO_LOOP)
        if (TokyoPhases.zoneAt(ph).isWaterfront) {
            val sx = tokyoScreenX(ph, f)
            if (sx > -W * 0.05f && sx < W) {
                tokyoRect(cv, sx, railY, W * 0.04f, max(1f, 2f * dens), railCol, 0.85f)
                tokyoRect(cv, sx, railY + H * 0.008f, W * 0.04f, max(1f, 1.4f * dens), railCol, 0.55f)
            }
        }
        n++
    }
    // Lampioni caldi ogni 1.53 larghezze di strada, solo sul lungomare.
    val lampStepPh = 1.53f / TokyoPhases.TOKYO_LOOP
    var k = 0
    while (k * lampStepPh < 1f) {
        val ph = 0.012f + k * lampStepPh
        if (TokyoPhases.zoneAt(ph).isWaterfront) {
            val x = tokyoScreenX(ph, f)
            if (x > -W * 0.08f && x < W + W * 0.08f) {
                val top = baseY - H * 0.082f
                tokyoLine(cv, x, baseY, x, top, lerpC(0x4A4038, 0x2A2E44, night), 0.95f, 3.4f)
                tokyoLine(cv, x, top, x + W * 0.035f, top, lerpC(0x4A4038, 0x2A2E44, night), 0.95f, 3f)
                if (night > 0.06f) {
                    tokyoSoftGlow(cv, x + W * 0.038f, top + H * 0.004f, W * 0.050f, 0xFFD890, 0.24f * night)
                }
                p.color = withA(0xFFE2A3, 0.40f + 0.60f * lightsOn)
                cv.drawCircle(x + W * 0.038f, top + H * 0.004f, 3.2f * dens, p)
            }
        }
        k++
    }
}

/**
 * Ferrovia sopraelevata solo in città: finisce con un terminale alla fine
 * del quartiere vecchio (ph 0.44) e ricomincia all'inizio della Città B
 * (ph 0.80). In costa e sul mare niente binari. Trave e pilastri sono
 * ancorati al mondo (f = 0.35) e passano sopra negozi e distributori
 * senza tagliarli.
 */
private fun SceneRenderer.tokyoDrawRail(cv: Canvas) {
    val f = 0.35f
    val railTop = roadY - H * 0.082f
    val beamH = H * 0.0075f
    // Trave a segmenti mondo: esiste solo dove il ph è città.
    val segPh = 0.010f
    val segScreenW = segPh * TokyoPhases.TOKYO_LOOP * f * W
    var ph = 0f
    while (ph < 1f) {
        if (TokyoPhases.zoneAt(ph + segPh * 0.5f).isCity) {
            val sx = tokyoScreenX(ph, f)
            if (sx > -segScreenW && sx < W) {
                p.style = Paint.Style.FILL
                p.color = op(lerpC(0x8F8CA0, 0x3E3E52, night))
                cv.drawRect(sx, railTop, sx + segScreenW + 1f, railTop + beamH, p)
                p.color = withA(0x000000, 0.25f)
                cv.drawRect(sx, railTop + beamH, sx + segScreenW + 1f, railTop + beamH + H * 0.003f, p)
            }
        }
        ph += segPh
    }
    // Pilastri ogni 1.49 larghezze di strada, solo in città.
    val pillarStepPh = 1.49f / TokyoPhases.TOKYO_LOOP
    var k = 0
    while (k * pillarStepPh < 1f) {
        val pPh = 0.008f + k * pillarStepPh
        if (TokyoPhases.zoneAt(pPh).isCity) {
            val x = tokyoScreenX(pPh, f)
            if (x > -W * 0.04f && x < W + W * 0.04f) {
                p.style = Paint.Style.FILL
                p.color = op(lerpC(0x55546A, 0x1C1C2C, night))
                cv.drawRect(x - W * 0.022f, railTop + beamH, x + W * 0.022f, railTop + beamH + H * 0.004f, p)
                cv.drawRect(x - W * 0.007f, railTop + beamH, x + W * 0.007f, roadY, p)
            }
        }
        k++
    }
    // Terminali: piccola stazione/viadotto chiuso ai due capi della linea.
    tokyoDrawRailTerminal(cv, TokyoPhases.OLD_TOWN_END, f, railTop, beamH, endOfLine = true)
    tokyoDrawRailTerminal(cv, TokyoPhases.COAST_IN_END, f, railTop, beamH, endOfLine = false)
}

private fun SceneRenderer.tokyoDrawRailTerminal(
    cv: Canvas,
    ph: Float,
    f: Float,
    railTop: Float,
    beamH: Float,
    endOfLine: Boolean
) {
    val x = tokyoScreenX(ph, f)
    val w = W * 0.16f
    val left = if (endOfLine) x - w else x
    if (left > W || left + w < 0f) return
    // Pensilina, pilastri e segnale rosso di fine linea.
    tokyoRect(cv, left, railTop - H * 0.030f, w, H * 0.008f, lerpC(0x6E6A82, 0x2E3048, night), 0.97f)
    tokyoRect(cv, left + w * 0.06f, railTop - H * 0.022f, W * 0.012f, H * 0.022f + beamH, lerpC(0x55546A, 0x1C1C2C, night), 0.97f)
    tokyoRect(cv, left + w * 0.88f, railTop - H * 0.022f, W * 0.012f, H * 0.022f + beamH, lerpC(0x55546A, 0x1C1C2C, night), 0.97f)
    tokyoRect(cv, left + w * 0.18f, railTop - H * 0.020f, w * 0.64f, H * 0.014f, 0xFFE2A3, 0.30f + 0.55f * lightsOn)
    val signalX = if (endOfLine) x - W * 0.012f else x + W * 0.012f
    tokyoLine(cv, signalX, railTop, signalX, railTop - H * 0.026f, 0x2E3448, 0.95f, 2.6f)
    p.color = withA(0xFF3B30, 0.45f + 0.55f * lightsOn)
    cv.drawCircle(signalX, railTop - H * 0.030f, 3.4f * dens, p)
}

/**
 * Treno urbano: parte solo in piena città e il passaggio dura 10 secondi,
 * così anche alla velocità massima finisce prima della costa. In costa e
 * sul mare non passa nessun treno.
 */
private fun SceneRenderer.tokyoDrawTrain(cv: Canvas) {
    val railTop = roadY - H * 0.082f
    val duration = 10f
    val roadPh = tokyoRoadPh()
    val elapsed = lastT - tokyoTrainStartT
    if (elapsed >= duration && lastT >= tokyoTrainNextT) {
        // Finestre sicure: da qui, in 10 s, la strada non raggiunge la costa.
        val safeStart = (roadPh in 0.04f..0.30f) || (roadPh in 0.82f..0.90f)
        if (safeStart) {
            tokyoTrainStartT = lastT
            tokyoTrainNextT = lastT + 30f
        }
    }
    val phase = lastT - tokyoTrainStartT
    if (phase < 0f || phase >= duration) return
    val carW = W * 0.195f
    val gap = W * 0.008f
    val segs = 5
    val len = segs * carW + (segs - 1) * gap
    val x = -len + (phase / duration) * (W + len)
    val th = H * 0.027f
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
        tokyoSoftGlow(cv, frontX, lightY, W * 0.040f, 0xFFF1C8, 0.32f * max(night, 0.25f))
        tokyoSoftGlow(cv, x, lightY, W * 0.032f, 0xFF3B30, 0.30f * max(night, 0.25f))
    }
    p.color = 0xFFF4F8FF.toInt()
    cv.drawCircle(frontX - 2f * dens, lightY, 2.5f * dens, p)
    p.color = 0xFFFF4A4A.toInt()
    cv.drawCircle(x + 2f * dens, lightY, 2.5f * dens, p)
}

/**
 * Arredo stradale ancorato al mondo, solo in città: pali elettrici senza
 * cartelli, semafori con supporto proprio agli incroci, ingressi stazione
 * bassi e alberi. In costa e sul mare niente pali urbani né alberi.
 */
private fun SceneRenderer.tokyoDrawStreetFurniture(
    cv: Canvas,
    cfg: Config,
    state: TokyoSeasonalState
) {
    val f = 0.30f
    // Pali elettrici e fili: nessun cartello e nessun semaforo appeso qui.
    val poleStepPh = 2.60f / TokyoPhases.TOKYO_LOOP
    val poleTop = roadY - H * 0.185f
    var k = 0
    while (k * poleStepPh < 1f) {
        val ph = 0.015f + k * poleStepPh
        val nextPh = ph + poleStepPh
        if (TokyoPhases.zoneAt(ph).isCity && abs(ph - 0.39f) > 0.045f) {
            val x = tokyoScreenX(ph, f)
            if (x > -W * 0.10f && x < W + W * 0.10f) {
                tokyoLine(cv, x, roadY, x, poleTop, lerpC(0x4A4038, 0x232336, night), 0.96f, 4f)
                tokyoLine(cv, x - W * 0.055f, poleTop + H * 0.018f, x + W * 0.055f, poleTop + H * 0.018f, 0x2E2A32, 0.92f, 3f)
                tokyoLine(cv, x - W * 0.042f, poleTop + H * 0.045f, x + W * 0.042f, poleTop + H * 0.045f, 0x2E2A32, 0.88f, 2.4f)
                // Fili solo verso il palo successivo se anche lui è in città.
                if (cfg.quality < 2 && TokyoPhases.zoneAt(nextPh).isCity && abs(nextPh - 0.39f) > 0.045f) {
                    val nextX = tokyoScreenX(nextPh, f)
                    if (nextX > x && nextX < W + W * 0.85f) {
                        for (j in 0 until 3) {
                            val y = poleTop + H * (0.018f + j * 0.027f)
                            p.style = Paint.Style.STROKE
                            p.strokeWidth = max(1f, 1.4f * dens)
                            p.color = withA(0x11131F, 0.55f)
                            path.reset()
                            path.moveTo(x, y)
                            path.quadTo((x + nextX) * 0.5f, y + H * 0.030f, nextX, y)
                            cv.drawPath(path, p)
                            p.style = Paint.Style.FILL
                        }
                    }
                }
            }
        }
        k++
    }

    // Semafori: supporti propri, rari, solo agli incroci del tratto urbano.
    val signalStepPh = 5.50f / TokyoPhases.TOKYO_LOOP
    k = 0
    while (k * signalStepPh < 1f) {
        val ph = 0.045f + k * signalStepPh
        if (TokyoPhases.zoneAt(ph).isCity && abs(ph - 0.39f) > 0.045f) {
            val x = tokyoScreenX(ph, f)
            if (x > -W * 0.14f && x < W + W * 0.05f) {
                val headY = roadY - H * 0.148f
                val headX = x + W * 0.018f
                val headW = W * 0.088f
                val headH = H * 0.030f
                tokyoLine(cv, x, roadY, x, headY, lerpC(0x3A3F52, 0x1E2236, night), 0.97f, 4.5f)
                tokyoLine(cv, x, headY, headX + headW, headY, lerpC(0x3A3F52, 0x1E2236, night), 0.97f, 3.5f)
                tokyoRoundRect(cv, headX, headY - headH * 0.5f, headW, headH, 5f * dens, 0x11131F, 0.98f)
                val signalPhase = ((lastT / 4f).toInt() + k) % 3
                for (j in 0 until 3) {
                    val on = signalPhase == j
                    val cx = headX + headW * (0.20f + j * 0.30f)
                    // Visiera sopra ogni luce, così si legge come semaforo.
                    tokyoRect(cv, cx - W * 0.011f, headY - headH * 0.52f, W * 0.022f, H * 0.006f, 0x05070D, 0.95f)
                    if (on && night > 0.08f) {
                        tokyoSoftGlow(cv, cx, headY, W * 0.030f, TOKYO_TRAFFIC_COLORS[j], 0.26f * night)
                    }
                    p.color = withA(TOKYO_TRAFFIC_COLORS[j], if (on) 0.98f else 0.20f)
                    cv.drawCircle(cx, headY, 4.6f * dens, p)
                }
            }
        }
        k++
    }

    // Ingressi stazione: bassi, vicino ai negozi, lontani dai semafori.
    val stationStepPh = 7.00f / TokyoPhases.TOKYO_LOOP
    k = 0
    while (k * stationStepPh < 1f) {
        val ph = 0.10f + k * stationStepPh
        val w = W * 0.150f
        if (TokyoPhases.zoneAt(ph).isCity && abs(ph - 0.39f) > 0.045f) {
            val x = tokyoScreenX(ph, f) - w * 0.5f
            if (x > -w && x < W) {
                val signY = roadY - H * 0.064f
                // Pensilina, pilastri e bocca d'ingresso illuminata.
                tokyoRect(cv, x, signY + H * 0.026f, w, H * 0.038f, lerpC(0x2A3048, 0x171B30, night), 0.97f)
                tokyoRect(cv, x + w * 0.10f, signY + H * 0.032f, w * 0.80f, H * 0.026f, 0xFFE2A3, 0.30f + 0.55f * lightsOn)
                tokyoRect(cv, x + w * 0.04f, signY + H * 0.026f, w * 0.07f, H * 0.038f, 0x11131F, 0.95f)
                tokyoRect(cv, x + w * 0.89f, signY + H * 0.026f, w * 0.07f, H * 0.038f, 0x11131F, 0.95f)
                tokyoRoundRect(cv, x + w * 0.06f, signY, w * 0.88f, H * 0.026f, 4f * dens, 0x1450A0, 0.98f)
                if (night > 0.08f) {
                    tokyoGlowRect(cv, x + w * 0.06f, signY - 4f * dens, w * 0.88f, H * 0.026f + 8f * dens, 0x2E7FE8, 0.14f * night)
                }
                p.textAlign = Paint.Align.CENTER
                p.isFakeBoldText = true
                p.textSize = H * 0.016f
                p.color = withA(0xFFFFFF, 0.96f)
                cv.drawText(if ((k and 1) == 0) "駅 入口" else "駅 出口", x + w * 0.5f, signY + H * 0.019f, p)
                p.isFakeBoldText = false
                p.textAlign = Paint.Align.LEFT
            }
        }
        k++
    }

    // Alberi lungo la strada: solo nel tratto urbano.
    val treeF = 0.27f
    val treeStepPh = 1.96f / TokyoPhases.TOKYO_LOOP
    k = 0
    while (k * treeStepPh < 1f) {
        val ph = 0.028f + k * treeStepPh
        if (TokyoPhases.zoneAt(ph).isCity && TokyoPhases.zoneAt(ph) != TokyoPhases.Zone.OLD_TOWN) {
            val x = tokyoScreenX(ph, treeF)
            if (x > -W * 0.10f && x < W + W * 0.10f) {
                tokyoDrawTree(cv, x, state, k)
            }
        }
        k++
    }
}

private fun SceneRenderer.tokyoDrawTree(cv: Canvas, x: Float, state: TokyoSeasonalState, seed: Int) {
    // D'inverno sarebbero spogli: non si disegnano.
    if (!state.sakura && !state.autumnLeaves && (calMonth == 12 || calMonth <= 2)) return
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
        for (i in 0 until 6) {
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
        for (i in 0 until 10) {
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

/**
 * Rami fioriti ancorati al mondo in città (quartiere vecchio e rientro):
 * attraversano lo schermo interi, mai sopra il mare.
 */
private fun SceneRenderer.tokyoDrawSakuraBranches(cv: Canvas) {
    var cluster = 0
    while (cluster < 3) {
        val ph = when (cluster) {
            0 -> 0.360f
            1 -> 0.405f
            else -> 0.870f
        }
        val cx = tokyoScreenX(ph, TokyoPhases.NEAR_F)
        if (cx > -W * 0.45f && cx < W + W * 0.45f) {
            val dir = if (cluster == 1) -1f else 1f
            val startX = cx - dir * W * 0.20f
            val startY = H * 0.018f
            tokyoLine(cv, startX, startY, startX + dir * W * 0.34f, H * 0.085f, 0x2E1E24, 0.92f, 5f)
            tokyoLine(cv, startX + dir * W * 0.13f, H * 0.045f, startX + dir * W * 0.30f, H * 0.025f, 0x2E1E24, 0.88f, 3f)
            tokyoLine(cv, startX + dir * W * 0.20f, H * 0.062f, startX + dir * W * 0.38f, H * 0.120f, 0x2E1E24, 0.84f, 2.6f)
            for (i in 0 until 20) {
                val h = hash(cluster, i, 67)
                val t = (h % 100) / 100f
                val fx = startX + dir * W * (0.03f + t * 0.36f)
                val fy = H * (0.015f + ((h shr 8) % 100) / 100f * 0.105f)
                val r = W * (0.008f + ((h shr 16) % 10) * 0.0018f)
                p.color = withA(if (i % 4 == 0) 0xFFE0EE else 0xFFB7D9, 0.72f + 0.24f * light)
                cv.drawCircle(fx, fy, r, p)
            }
        }
        cluster++
    }
}

private fun SceneRenderer.tokyoDrawFallingLeaves(
    cv: Canvas,
    cfg: Config,
    sakura: Boolean,
    foreground: Boolean
) {
    // Petali e foglie solo nel tratto urbano: sul mare non cadono.
    if (!TokyoPhases.zoneAt(tokyoRoadPh()).isCity) return
    val baseCount = when (cfg.quality) {
        0 -> 44
        1 -> 30
        else -> 16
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

/**
 * Strisce pedonali e tenji ancorati alla strada (f = 1), solo in città:
 * in costa e sul mare la strada è lungomare, senza attraversamenti urbani.
 */
private fun SceneRenderer.tokyoDrawCrosswalkAndTenji(cv: Canvas) {
    // Strisce pedonali larghe ogni 1.35 larghezze di strada.
    val stepPh = 1.35f / TokyoPhases.TOKYO_LOOP
    var k = 0
    while (k * stepPh < 1f) {
        val ph = 0.020f + k * stepPh
        if (TokyoPhases.zoneAt(ph).isCity) {
            val cx = tokyoScreenX(ph, 1f)
            if (cx > -W * 0.30f && cx < W + W * 0.05f) {
                for (i in 0 until 5) {
                    val sx = cx + i * W * 0.045f
                    path.reset()
                    path.moveTo(sx, asphY + rh * 0.08f)
                    path.lineTo(sx + W * 0.026f, asphY + rh * 0.08f)
                    path.lineTo(sx + W * 0.040f, edgeY - rh * 0.08f)
                    path.lineTo(sx + W * 0.014f, edgeY - rh * 0.08f)
                    path.close()
                    val tint = TOKYO_SIGN_COLORS[(i + k) % TOKYO_SIGN_COLORS.size]
                    p.color = withA(
                        lerpC(0xFFFFFF, tint, night * wetness * 0.45f),
                        0.20f + 0.34f * wetness + 0.12f * night
                    )
                    cv.drawPath(path, p)
                }
            }
        }
        k++
    }

    // Tenji gialli sul bordo del marciapiede, a segmenti mondo.
    val stripY = roadY + barH * 0.58f
    val segWidths = 0.04f
    val world = tokyoWorldWidths()
    var n = ((world - 1.2f) / segWidths).toInt() - 1
    val nEnd = ((world + 1.2f) / segWidths).toInt() + 1
    while (n <= nEnd) {
        val ph = TokyoPhases.normalize(n * segWidths / TokyoPhases.TOKYO_LOOP)
        if (TokyoPhases.zoneAt(ph).isCity) {
            val sx = tokyoScreenX(ph, 1f)
            if (sx > -W * 0.05f && sx < W) {
                tokyoRect(cv, sx, stripY, W * 0.04f, H * 0.004f, 0xFFD400, 0.55f + 0.25f * light)
                p.color = withA(0xFFE45C, 0.72f)
                cv.drawCircle(sx + W * 0.02f, stripY + H * 0.002f, 2.0f * dens, p)
            }
        }
        n++
    }
}

/**
 * Riflessi neon sull'asfalto bagnato, ancorati al mondo in città.
 * Il ritaglio qui è solo la fascia dell'asfalto, non la baia.
 */
private fun SceneRenderer.tokyoDrawNeonReflections(cv: Canvas, cfg: Config) {
    if (wetness <= 0.03f || lightsOn <= 0.08f) return
    val count = when (cfg.quality) {
        0 -> 12
        1 -> 9
        else -> 5
    }
    cv.save()
    cv.clipRect(0f, asphY, W, edgeY)
    p.style = Paint.Style.FILL
    p.xfermode = Gfx.ADD
    val stepPh = 1.45f / TokyoPhases.TOKYO_LOOP
    var drawn = 0
    var k = 0
    while (k * stepPh < 1f && drawn < count) {
        val ph = 0.030f + k * stepPh
        if (TokyoPhases.zoneAt(ph).isCity) {
            val x = tokyoScreenX(ph, 0.92f)
            if (x > -W * 0.05f && x < W + W * 0.05f) {
                val h = hash(k, 83, 29)
                val col = TOKYO_SIGN_COLORS[k % TOKYO_SIGN_COLORS.size]
                val w = W * (0.010f + ((h shr 10) % 10) * 0.0022f)
                val flicker = 0.72f + 0.28f * sin(lastT * 2.4f + k * 1.9f)
                val alpha = wetness * lightsOn * flicker * 0.34f
                // Riflesso verticale sfumato a segmenti, come insegna
                // sull'asfalto bagnato.
                for (j in 0 until 3) {
                    val yy = asphY + rh * (0.08f + j * 0.28f)
                    val segW = w * (1f - j * 0.10f) * (0.82f + 0.18f * sin(lastT * 3.1f + k + j))
                    p.color = withA(col, alpha * (1f - j * 0.24f))
                    rf.set(x - segW, yy, x + segW, yy + rh * 0.11f)
                    cv.drawRoundRect(rf, rh * 0.05f, rh * 0.05f, p)
                }
                drawn++
            }
        }
        k++
    }
    p.xfermode = null
    cv.restore()
    p.style = Paint.Style.FILL
}
