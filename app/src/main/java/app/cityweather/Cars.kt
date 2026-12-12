package app.cityweather

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import app.cityweather.Gfx.OPAQUE
import app.cityweather.Gfx.fmod
import app.cityweather.Gfx.lerpC
import app.cityweather.Gfx.shade
import app.cityweather.Gfx.withA
import kotlin.math.cos
import kotlin.math.sin

/**
 * Veicoli disegnati a mano nel codice (vettoriali). Origine = centro, a terra; fronte verso +x.
 * Misure in frazioni di u (lunghezza del veicolo), y negativa = verso l'alto.
 */
object Cars {
    val NAMES = arrayOf("SUV del deserto", "Supercar", "Utilitaria", "GT2", "Cavallino", "Beast", "Y Rally")
    val COLOR_NAMES = arrayOf("Bianco", "Nero", "Argento", "Rosso", "Arancio", "Giallo", "Verde", "Blu", "Viola")
    val COLORS = intArrayOf(
        0xF2F2F2, 0x1C1C22, 0xB0B6BF, 0xD32F2F, 0xF57C00,
        0xFBC02D, 0x2E9E4F, 0x2962FF, 0x8E44AD
    )

    // Palette dedicate (stesso ordine di COLORS): Beast = colori pieni e brillanti da Lotus Exige
    // (bianco, Starlight Black, argento, Ardent Red, Chrome Orange, Hethel Yellow, verde, Laser Blue, viola);
    // Cavallino = colori Ferrari (Rosso Corsa, Nero, Giallo Modena, Grigio Silverstone).
    val BEAST_COLORS = intArrayOf(
        0xF6F6F2, 0x121216, 0xCDD2DA, 0xE5101C, 0xFF6A00,
        0xFFD200, 0x12A845, 0x0A5CE0, 0x7B2CBF
    )
    val CAV_COLORS = intArrayOf(
        0xF2F2F2, 0x17171B, 0x8C9094, 0xCD1E1A, 0xF57C00,
        0xFFCF00, 0x2E9E4F, 0x2962FF, 0x8E44AD
    )

    /** Colori mostrati e usati per un'auto (stessi indici di COLORS). */
    fun paletteFor(type: Int): IntArray = when (type) {
        CAVALLINO -> CAV_COLORS
        BEAST -> BEAST_COLORS
        else -> COLORS
    }

    /** Colore scelto (uno di COLORS) -> colore effettivo nella palette dell'auto. */
    private fun paletteColor(type: Int, color: Int): Int {
        val i = COLORS.indexOf(color and 0xFFFFFF)
        return if (i < 0) color else paletteFor(type)[i]
    }
    private val SUV_BODY = floatArrayOf(
        -0.472f, -0.115f, -0.476f, -0.285f, -0.468f, -0.372f, -0.452f, -0.380f, 0.115f, -0.380f,
        0.18f, -0.275f, 0.445f, -0.250f, 0.472f, -0.235f, 0.472f, -0.115f
    )
    private val SUV_GLASS = floatArrayOf(-0.419f, -0.358f, 0.108f, -0.358f, 0.165f, -0.272f, -0.419f, -0.272f)

    private val rf = RectF()

    // ---------- scala reale delle auto ----------
    // Ogni sagoma è disegnata in un suo sistema di unità (la lunghezza disegnata non è la stessa per tutte), quindi ogni auto
    // ha un fattore K che la riporta alla lunghezza reale: lunghezza finale in u = metri reali * U_PER_M.
    // Per cambiare la taglia di un'auto basta toccare i metri qui sotto.
    private const val U_PER_M = 0.25f   // 1 metro reale = 0.25 u (quindi 4 m = 1 u, come l'utilitaria)

    /** Fattore di scala: `realM` = lunghezza reale (m), `drawnU` = lunghezza della sagoma così com'è disegnata (u). */
    private fun fit(realM: Float, drawnU: Float): Float = realM * U_PER_M / drawnU

    private val K_SUV = fit(4.70f, 1.003f)         // SUV del deserto (~4,7 m, stima: tipo fuoristrada medio-grande)
    private val K_HYPER = fit(4.947f, 1.000f)     // Supercar: Lamborghini Revuelto, 4.947 mm
    private val K_HATCH = fit(3.840f, 0.9503f)    // Utilitaria: Lancia Ypsilon (2017), 3.840 mm
    private val K_GT2 = fit(5.050f, 1.1358f)      // GT2: Suzuki Escudo Pikes Peak '98, 5.050 mm (ala compresa)
    private val K_CAVALLINO = fit(4.358f, 1.0f)       // Cavallino: Ferrari F40 (dalla foto, CavallinoPhoto), 4.358 mm
    private val K_YRALLY = fit(3.900f, 1.0f)      // Y Rally: Lancia Ypsilon (3.840 mm) con parafanghi allargati da rally, ~3.90 m
    private val K_BEAST = fit(3.810f, 1.0f)       // Beast: Lotus Exige S2 (dalla foto, BeastPhoto), 3.810 mm (S1 3.785 / S3 4.084)

    // stato luci dei lampioni per il frame corrente (posizioni in unità u, relative al centro dell'auto)
    private var lampRel = FloatArray(4)
    private var lampN = 0
    private var lampOnV = 0f
    private var headMul = 1f   // moltiplicatore luminosità fari anteriori (impostazione utente, solo di notte)
    private var wetV = 0f      // 0..1 asfalto bagnato (pioggia): riflessi più marcati

    private fun unitPath(a: FloatArray): Path {
        val pa = Path()
        pa.moveTo(a[0], a[1])
        var i = 2
        while (i + 1 < a.size) {
            pa.lineTo(a[i], a[i + 1])
            i += 2
        }
        pa.close()
        return pa
    }

    private val SUV_PATH: Path by lazy { unitPath(SUV_BODY) }

    /**
     * type: 0 = SUV, 1 = Supercar, 2 = Utilitaria, 3 = GT2 (sempre rossa), 4 = Cavallino (rosso, nero, giallo, grigio), 5 = Beast (tutti i colori).
     * dist = distanza percorsa in pixel (fa girare le ruote), nt = quanto è buio, lt = intensità luci.
     * lamps/lampN/lampOn: posizione (in u, relativa al centro dell'auto) dei lampioni vicini e quanto sono accesi:
     * quando un lampione passa sopra l'auto, la carrozzeria viene illuminata.
     */
    fun draw(
        cv: Canvas, p: Paint, path: Path, type: Int, u: Float, color: Int,
        nt: Float, lt: Float, t: Float, dist: Float,
        lamps: FloatArray, lampCount: Int, lampOn: Float,
        headlight: Float = 0.5f, wet: Float = 0f
    ) {
        // headlight 0..1 -> moltiplicatore 0.4..1.6 (0.5 = look standard); di giorno resta sempre 1 (luce leggera)
        val m = 0.4f + 1.2f * headlight.coerceIn(0f, 1f)
        headMul = 1f + (m - 1f) * nt.coerceIn(0f, 1f)
        wetV = wet.coerceIn(0f, 1f)
        lampRel = lamps
        lampN = lampCount.coerceAtMost(lamps.size)
        lampOnV = lampOn
        val col = paletteColor(type, color)
        val body = lerpC(shade(col, 1f - 0.40f * nt), 0x33406A, 0.12f * nt) or OPAQUE
        litBase = col
        when (type) {
            0 -> suv(cv, p, path, u, K_SUV, body, nt, lt, dist)
            1 -> hyper(cv, p, path, u, K_HYPER, body, nt, lt, dist)
            2 -> hatch(cv, p, path, u, K_HATCH, body, nt, lt, dist)
            3 -> gt2(cv, p, path, u, K_GT2, nt, lt, dist) // sempre rossa: ignora il colore scelto
            4 -> cavPhoto(cv, p, path, u, K_CAVALLINO, col, nt, lt, dist, 0.64f)
            5 -> tracedPhoto(cv, p, path, u, K_BEAST, col, nt, lt, dist, 0.59f)
            6 -> yRally(cv, p, path, u, K_YRALLY, col, nt, lt, dist, 0.60f)
            else -> suv(cv, p, path, u, K_SUV, body, nt, lt, dist) // fallback sicuro
        }
        p.style = Paint.Style.FILL
        p.shader = null
        p.xfermode = null
    }

    private val lampM = Matrix()
    private val lampB = RectF()
    private var lampBFor: Path? = null
    private val lampStops = floatArrayOf(0f, 0.5f, 1f)

    /** Gradiente ellittico morbido (centro cx,cy; semiassi rx,ry) con tre stop: pieno, metà, zero. */
    private fun softPatch(cx: Float, cy: Float, rx: Float, ry: Float, c: Int, a: Float): RadialGradient {
        val g = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(withA(c, a), withA(c, a * 0.35f), withA(c, 0f)), lampStops, Shader.TileMode.CLAMP
        )
        lampM.setScale(rx, ry)
        lampM.postTranslate(cx, cy)
        g.setLocalMatrix(lampM)
        return g
    }

    /** Colore base della carrozzeria (di giorno): serve alla luce dei lampioni per schiarire la vernice invece di coprirla. */
    private var litBase = 0xCCCCCC

    private fun lum(c: Int): Float = ((c shr 16) and 255) * 0.30f + ((c shr 8) and 255) * 0.59f + (c and 255) * 0.11f

    /**
     * Luce dei lampioni sulla carrozzeria (effetto della reference): non illumina l'auto tutta insieme.
     * Per ogni lampione vicino, in coordinate locali dell'auto (d = distanza orizzontale dal centro):
     *  - finestra morbida: intensità = cos(d / R * PI/2) dentro il raggio R, zero fuori, moltiplicata per lo stato di accensione;
     *  - luce diffusa: macchia ellittica a tre stop (pieno, circa un terzo, zero) in cui la vernice si schiarisce verso il
     *    proprio colore illuminato di caldo, forte in alto e debole in basso; il centro si sposta di 0.62·d (limitato),
     *    quindi la macchia resta sempre sul corpo e scivola più lenta del lampione;
     *  - riflesso: linea quasi bianco/azzurra sul profilo superiore (parabrezza, tetto e coda), con un
     *    alone morbido sotto il tratto principale; quando il lampione è sopra l'auto arriva fino al posteriore.
     * Le intensità di più lampioni si sommano (la finestra ne lascia al massimo due) e l'alpha finale è limitato.
     * `shape` = sagoma in unità u.
     */
    private fun lampLight(cv: Canvas, p: Paint, u: Float, shape: Path, k: Float = 1f) {
        if (lampN == 0 || lampOnV <= 0.05f) return
        if (lampBFor !== shape) {
            shape.computeBounds(lampB, true)
            lampBFor = shape
        }
        val top = lampB.top
        val h = lampB.height()
        val w = lampB.width()
        val mid = (lampB.left + lampB.right) * 0.5f
        val radius = w * 0.55f
        // colore della vernice illuminata: tinta calda; le carrozzerie scure prendono comunque un minimo di bagliore
        val lumB = lum(litBase) / 255f
        val lit = lerpC(lerpC(litBase, 0xFFE2B8, 0.35f), 0x7A7466, (1f - lumB) * 0.5f) or OPAQUE
        p.style = Paint.Style.FILL
        cv.save()
        cv.scale(u, u)
        for (i in 0 until lampN) {
            val d = lampRel[i] / k - mid
            if (d <= -radius || d >= radius) continue
            val inten = cos(d / radius * 1.5707964f) * lampOnV
            if (inten <= 0.02f) continue
            val cxp = mid + (d * 0.62f).coerceIn(-w * 0.20f, w * 0.20f)
            // luce diffusa
            p.xfermode = null
            p.style = Paint.Style.FILL
            p.color = OPAQUE
            p.shader = softPatch(cxp, top + h * 0.30f, w * 0.38f, h * 0.90f, lit, (0.66f * inten).coerceAtMost(0.72f))
            cv.drawPath(shape, p)
            // Riflesso bianco sul profilo superiore REALE della vettura.
            // La fascia arriva al 36% dell'altezza: con il vecchio 19% sulle auto con ala o coda bassa
            // (GT2, Cavallino, Beast) la linea si fermava sul tetto e non raggiungeva il posteriore.
            // Il gradiente ha un tratto centrale quasi costante, così quando il lampione è sopra
            // l'auto la luce percorre parabrezza, tetto e coda invece di essere solo un breve segmento.
            cv.save()
            cv.clipRect(lampB.left - w * 0.02f, top - h * 0.025f, lampB.right + w * 0.02f, top + h * 0.36f)
            p.style = Paint.Style.STROKE
            p.strokeCap = Paint.Cap.ROUND
            p.strokeJoin = Paint.Join.ROUND
            val a = (0.81f * inten * (0.35f + 0.65f * inten)).coerceAtMost(0.83f)  // 90% della luminosità originale
            fun roofGradient(alpha: Float) = LinearGradient(
                cxp - w * 0.48f, 0f, cxp + w * 0.48f, 0f,
                intArrayOf(
                    withA(0xF0F8FF, 0f), withA(0xF0F8FF, alpha),
                    withA(0xF0F8FF, alpha), withA(0xF0F8FF, 0f)
                ),
                floatArrayOf(0f, 0.16f, 0.84f, 1f), Shader.TileMode.CLAMP
            )
            // alone largo e debole: rende la linea leggibile anche sulle carrozzerie gialle/chiare
            p.strokeWidth = (h * 0.030f).coerceAtLeast(0.0035f)
            p.shader = roofGradient(a * 0.22f)
            cv.drawPath(shape, p)
            // tratto principale
            p.strokeWidth = (h * 0.014f).coerceAtLeast(0.0020f)  // linea sottile, quasi metà di prima
            p.shader = roofGradient(a)
            cv.drawPath(shape, p)
            cv.restore()
            p.shader = null
        }
        cv.restore()
        p.style = Paint.Style.FILL
        p.shader = null
        p.xfermode = null
    }

    /** Volume della carrozzeria (come nella reference): più chiara in alto, via via più scura verso le minigonne. */
    private fun bodyShade(cv: Canvas, p: Paint, u: Float, shape: Path) {
        if (lampBFor !== shape) {
            shape.computeBounds(lampB, true)
            lampBFor = shape
        }
        p.style = Paint.Style.FILL
        p.xfermode = null
        p.color = OPAQUE
        cv.save()
        cv.scale(u, u)
        p.shader = LinearGradient(
            0f, lampB.top, 0f, lampB.bottom,
            intArrayOf(withA(0xFFFFFF, 0.10f), withA(0xFFFFFF, 0f), withA(0x000000, 0.10f), withA(0x000000, 0.30f)),
            floatArrayOf(0f, 0.35f, 0.65f, 1f), Shader.TileMode.CLAMP
        )
        cv.drawPath(shape, p)
        cv.restore()
        p.shader = null
    }

    // ---------- primitive ----------

    private fun polyArr(cv: Canvas, p: Paint, path: Path, u: Float, a: FloatArray) {
        path.reset()
        path.moveTo(a[0] * u, a[1] * u)
        var i = 2
        while (i + 1 < a.size) {
            path.lineTo(a[i] * u, a[i + 1] * u)
            i += 2
        }
        path.close()
        cv.drawPath(path, p)
    }

    private fun poly(cv: Canvas, p: Paint, path: Path, u: Float, vararg v: Float) = polyArr(cv, p, path, u, v)

    private fun stroke(p: Paint, w: Float, c: Int) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = w
        p.strokeCap = Paint.Cap.ROUND
        p.shader = null
        p.color = c
    }

    private fun fill(p: Paint, c: Int) {
        p.style = Paint.Style.FILL
        p.shader = null
        p.color = c
    }

    private fun line(cv: Canvas, p: Paint, u: Float, x1: Float, y1: Float, x2: Float, y2: Float) =
        cv.drawLine(x1 * u, y1 * u, x2 * u, y2 * u, p)

    private fun rrect(cv: Canvas, p: Paint, u: Float, l: Float, t: Float, r: Float, b: Float, rad: Float) {
        rf.set(l * u, t * u, r * u, b * u)
        cv.drawRoundRect(rf, rad * u, rad * u, p)
    }

    /** Ruota: gomma, cerchio con raggi (spokes) che girano, pinza rossa. */
    private fun wheel(cv: Canvas, p: Paint, x: Float, y: Float, r: Float, ang: Float, rim: Int, spokes: Int) {
        fill(p, 0xFF101016.toInt())
        cv.drawCircle(x, y, r, p)
        p.color = 0xFF1E1E27.toInt()
        cv.drawCircle(x, y, r * 0.78f, p)
        p.color = 0xFFD2452F.toInt()
        rf.set(x + r * 0.10f, y - r * 0.50f, x + r * 0.34f, y - r * 0.14f)
        cv.drawRoundRect(rf, r * 0.05f, r * 0.05f, p)
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = r * (if (spokes <= 6) 0.15f else 0.085f)
        p.color = rim
        val step = 6.2831855f / spokes
        for (k in 0 until spokes) {
            val a = ang + k * step
            cv.drawLine(
                x + cos(a) * r * 0.16f, y + sin(a) * r * 0.16f,
                x + cos(a) * r * 0.64f, y + sin(a) * r * 0.64f, p
            )
        }
        p.strokeWidth = r * 0.07f
        cv.drawCircle(x, y, r * 0.66f, p)
        p.style = Paint.Style.FILL
        p.color = shade(rim, 0.75f)
        cv.drawCircle(x, y, r * 0.15f, p)
    }

    private fun addPoly(path: Path, u: Float, a: FloatArray) {
        path.moveTo(a[0] * u, a[1] * u)
        var i = 2
        while (i + 1 < a.size) {
            path.lineTo(a[i] * u, a[i + 1] * u)
            i += 2
        }
        path.close()
    }

    /** Cerchio in stile "dettagliato": anello chiaro, raggi sottili, pinza rossa dietro i raggi. */
    private fun wheel2(cv: Canvas, p: Paint, x: Float, y: Float, r: Float, ang: Float, rim: Int, spokes: Int, caliper: Float = -78f) {
        fill(p, 0xFF101016.toInt())
        cv.drawCircle(x, y, r, p)
        p.color = 0xFF17171E.toInt()
        cv.drawCircle(x, y, r * 0.80f, p)
        stroke(p, r * 0.13f, 0xFFD2452F.toInt())
        p.strokeCap = Paint.Cap.BUTT
        rf.set(x - r * 0.56f, y - r * 0.56f, x + r * 0.56f, y + r * 0.56f)
        cv.drawArc(rf, caliper, 62f, false, p)
        p.strokeCap = Paint.Cap.ROUND
        stroke(p, r * 0.055f, shade(rim, 0.55f))
        val step = 6.2831855f / spokes
        for (i in 0 until spokes) {
            val a = ang + i * step
            cv.drawLine(
                x + cos(a) * r * 0.15f, y + sin(a) * r * 0.15f,
                x + cos(a) * r * 0.70f, y + sin(a) * r * 0.70f, p
            )
        }
        stroke(p, r * 0.075f, rim)
        cv.drawCircle(x, y, r * 0.74f, p)
        fill(p, lerpC(rim, 0xFFFFFF, 0.15f))
        cv.drawCircle(x, y, r * 0.15f, p)
        fill(p, shade(rim, 0.45f))
        cv.drawCircle(x, y, r * 0.05f, p)
    }

    /**
     * Luce dei fari come nella reference: un cono leggero in aria che parte dal faro, un trapezio di luce sull'asfalto
     * (bordo sinistro netto, subito davanti al muso) e due fasci che si incrociano al suo interno. Dietro: alone rosso e scia.
     * `nose` = x del punto più avanzato del muso. Da disegnare PRIMA della carrozzeria.
     */
    private fun glow(
        cv: Canvas, p: Paint, path: Path, u: Float, lt: Float,
        fx: Float, fy: Float, rx: Float, ry: Float, dist: Float, nose: Float = 0.50f
    ) {
        if (lt <= 0.02f) return
        val cream = 0xF5DFAA
        val red = 0xFF3A55
        val G = 1.15f * headMul              // guadagno fari: la reference è molto più luminosa (quasi saturo vicino al muso)
        val pl = nose + 0.03f      // inizio del trapezio a terra
        val rr = pl + 1.50f        // fine (fuori schermo)
        val yTL = -0.07f           // bordo lontano a sinistra
        val yBL = 0.097f           // bordo vicino a sinistra
        val yTR = -0.25f           // bordo lontano a destra
        val yBR = 0.105f           // bordo vicino a destra
        p.style = Paint.Style.FILL
        p.xfermode = Gfx.ADD
        p.color = OPAQUE

        // Geometria misurata sulla reference: la luce resta dentro la corsia
        cv.save()
        cv.clipRect(-3f * u, -0.285f * u, 4f * u, 0.10f * u)
        fun alphas(vararg a: Float): IntArray = IntArray(a.size) { withA(cream, (a[it] * G * lt).coerceAtMost(1f)) }
        val bStops = floatArrayOf(0f, 0.16f, 0.31f, 0.46f, 0.66f, 0.80f, 1f)

        // fascio A: il vero cono del faro (dal faro verso destra, si allarga e sfuma)
        p.shader = LinearGradient(fx * u, 0f, rr * u, 0f, alphas(0.38f, 0.22f, 0.07f), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        path.reset()
        // pendenze misurate sulla reference, applicate all'altezza del faro di ogni auto
        val dxA = rr - fx
        path.moveTo(fx * u, fy * u)
        path.lineTo(rr * u, (fy - 0.0533f * dxA) * u)
        path.lineTo(rr * u, (fy + 0.2157f * dxA) * u)
        path.close()
        cv.drawPath(path, p)

        // nucleo bianco-caldo del cono: la parte più luminosa è vicino al faro
        p.shader = LinearGradient(fx * u, 0f, (fx + 0.9f) * u, 0f, intArrayOf(withA(0xFFF4DA, 0.28f * lt * headMul), withA(0xFFF1CC, 0.12f * lt * headMul), withA(0xFFF1CC, 0f)), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        path.reset()
        path.moveTo(fx * u, (fy - 0.012f) * u)
        path.lineTo((fx + 0.9f) * u, (fy + 0.010f) * u)
        path.lineTo((fx + 0.9f) * u, (fy + 0.075f) * u)
        path.lineTo(fx * u, (fy + 0.012f) * u)
        path.close()
        cv.drawPath(path, p)

        // fascio A2: nucleo più stretto (crea le fasce di tono sovrapposte della reference)
        p.shader = LinearGradient(fx * u, 0f, rr * u, 0f, alphas(0.20f, 0.12f, 0.03f), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        path.reset()
        path.moveTo(fx * u, fy * u)
        path.lineTo(rr * u, (fy - 0.0086f * dxA) * u)
        path.lineTo(rr * u, (fy + 0.149f * dxA) * u)
        path.close()
        cv.drawPath(path, p)

        // chiazza B sull'asfalto: bordo sinistro netto, picco poco dopo il muso, poi sfuma lungo la strada
        p.shader = LinearGradient(pl * u, 0f, rr * u, 0f, alphas(0.50f, 0.60f, 0.68f, 0.54f, 0.38f, 0.25f, 0.10f), bStops, Shader.TileMode.CLAMP)
        path.reset()
        path.moveTo(pl * u, -0.047f * u)
        path.lineTo(rr * u, -0.158f * u)
        path.lineTo(rr * u, 0.060f * u)
        path.lineTo(pl * u, 0.060f * u)
        path.close()
        cv.drawPath(path, p)
        // bordo vicino più scuro
        p.shader = LinearGradient(pl * u, 0f, rr * u, 0f, alphas(0.23f, 0.27f, 0.31f, 0.24f, 0.17f, 0.11f, 0.04f), bStops, Shader.TileMode.CLAMP)
        path.reset()
        path.moveTo(pl * u, 0.060f * u)
        path.lineTo(rr * u, 0.060f * u)
        path.lineTo(rr * u, 0.092f * u)
        path.lineTo(pl * u, 0.087f * u)
        path.close()
        cv.drawPath(path, p)
        // B2: seconda fascia sovrapposta
        p.shader = LinearGradient(pl * u, 0f, rr * u, 0f, alphas(0.14f, 0.10f, 0.03f), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        path.reset()
        path.moveTo(pl * u, -0.030f * u)
        path.lineTo(rr * u, -0.120f * u)
        path.lineTo(rr * u, -0.020f * u)
        path.lineTo(pl * u, 0.030f * u)
        path.close()
        cv.drawPath(path, p)

        // punto caldo diffuso subito dopo il muso
        cv.save()
        cv.translate((pl + 0.24f) * u, 0.01f * u)
        cv.scale(1f, 0.42f)
        p.color = OPAQUE
        p.shader = RadialGradient(0f, 0f, 0.50f * u, withA(cream, 0.30f * lt * headMul), withA(cream, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, 0.50f * u, p)
        cv.restore()
        cv.restore()

        // luce che si riversa sul muso e sull'asfalto vicino al bordo sinistro della chiazza
        cv.save()
        cv.translate((pl - 0.01f) * u, 0.015f * u)
        cv.scale(1f, 0.85f)
        p.color = OPAQUE
        p.shader = RadialGradient(0f, 0f, 0.16f * u, withA(cream, 0.26f * lt * headMul), withA(cream, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, 0.16f * u, p)
        cv.restore()

        // trattini di luce che scorrono nel fascio
        p.shader = null
        p.color = withA(0xFFFFFF, 0.10f * lt * headMul)
        for (i in 0 until 6) {
            val ph = fmod(i * 0.173f - dist / u * 1.4f, 1f)
            val bx = pl + 0.08f + ph * 0.90f
            val bw = 0.07f + 0.03f * (i % 3)
            val by = -0.10f + i * 0.035f
            cv.drawRect(bx * u, by * u, (bx + bw) * u, (by + 0.005f) * u, p)
        }

        // alone rosso dietro, sulla strada
        cv.save()
        cv.translate((rx - 0.26f) * u, -0.07f * u)
        cv.scale(1f, 0.42f)
        p.color = OPAQUE
        p.shader = RadialGradient(0f, 0f, 0.70f * u, withA(red, 0.62f * lt), withA(red, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, 0.70f * u, p)
        cv.restore()

        // sottile scia rossa all'altezza del fanale
        p.color = OPAQUE
        p.shader = LinearGradient(
            rx * u, 0f, (rx - 1.40f) * u, 0f,
            withA(red, 0.95f * lt), withA(red, 0f), Shader.TileMode.CLAMP
        )
        cv.drawRect((rx - 1.40f) * u, (ry - 0.004f) * u, rx * u, (ry + 0.004f) * u, p)

        // riflessi dei fari e dei fanali sull'asfalto (sotto la linea di terra), più marcati col bagnato
        val wetK = 0.55f + 0.9f * wetV
        cv.save()
        cv.translate(fx * u, 0.040f * u)
        cv.scale(0.28f, 1f)
        p.color = OPAQUE
        p.shader = RadialGradient(0f, 0f, 0.065f * u, withA(cream, 0.30f * lt * headMul * wetK), withA(cream, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, 0.065f * u, p)
        cv.restore()
        cv.save()
        cv.translate(rx * u, 0.040f * u)
        cv.scale(0.28f, 1f)
        p.color = OPAQUE
        p.shader = RadialGradient(0f, 0f, 0.065f * u, withA(red, 0.30f * lt * wetK), withA(red, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, 0.065f * u, p)
        cv.restore()

        p.shader = null
        p.color = withA(0xFF6A80, 0.10f * lt)
        for (i in 0 until 5) {
            val ph = fmod(i * 0.21f - dist / u * 1.2f, 1f)
            val bx = rx - 0.08f - ph * 0.45f
            val by = -0.12f + i * 0.022f
            cv.drawRect(bx * u, by * u, (bx + 0.08f) * u, (by + 0.006f) * u, p)
        }
        p.xfermode = null
    }

    /** Bagliore sulle lampade (effetto "glowy" della reference): da disegnare DOPO la carrozzeria. */
    private fun bloom(cv: Canvas, p: Paint, u: Float, lt: Float, fx: Float, fy: Float, rx: Float, ry: Float) {
        if (lt <= 0.02f) return
        val cream = 0xFFEBB8
        val red = 0xFF4A70
        p.style = Paint.Style.FILL
        p.xfermode = Gfx.ADD
        p.color = OPAQUE
        // faro: alone molto ampio, alone medio, nucleo bianco
        p.shader = RadialGradient(fx * u, fy * u, 0.20f * u, withA(cream, 0.16f * lt * headMul), withA(cream, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(fx * u, fy * u, 0.20f * u, p)
        p.shader = RadialGradient(fx * u, fy * u, 0.09f * u, withA(0xFFF2D0, 0.38f * lt * headMul), withA(0xFFF2D0, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(fx * u, fy * u, 0.09f * u, p)
        p.shader = RadialGradient(fx * u, fy * u, 0.035f * u, withA(0xFFFFFF, 0.70f * lt * headMul), withA(0xFFFFFF, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(fx * u, fy * u, 0.035f * u, p)
        // flare orizzontale (ellisse schiacciata) davanti al faro
        cv.save()
        cv.translate((fx + 0.05f) * u, fy * u)
        cv.scale(1f, 0.28f)
        p.shader = RadialGradient(0f, 0f, 0.30f * u, withA(0xFFF2D0, 0.10f * lt * headMul), withA(0xFFF2D0, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, 0.30f * u, p)
        cv.restore()
        // fanale: alone + nucleo
        p.shader = RadialGradient(rx * u, ry * u, 0.20f * u, withA(red, 0.55f * lt), withA(red, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(rx * u, ry * u, 0.20f * u, p)
        p.shader = RadialGradient(rx * u, ry * u, 0.05f * u, withA(0xFFB0C0, 0.55f * lt), withA(0xFFB0C0, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(rx * u, ry * u, 0.05f * u, p)
        p.shader = null
        p.xfermode = null
    }

    /** Ombra a terra morbida (sfuma verso i bordi invece del contorno netto). */
    private fun groundShadow(cv: Canvas, p: Paint, u: Float, w: Float) {
        cv.save()
        cv.translate(0f, 0.004f * u)
        cv.scale(1f, 0.10f)
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = RadialGradient(0f, 0f, w * u, withA(0x000000, 0.65f), withA(0x000000, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, w * u, p)
        cv.restore()
        p.shader = null
    }

    /**
     * Luce colorata sulla carrozzeria come nella reference: bagliore caldo del faro sul muso
     * e magenta del fanale sulla coda. `shape` = sagoma in unità u.
     */
    private fun bodyLight(cv: Canvas, p: Paint, u: Float, lt: Float, shape: Path, fx: Float, fy: Float, rx: Float, ry: Float) {
        if (lt <= 0.02f) return
        p.style = Paint.Style.FILL
        p.xfermode = Gfx.ADD
        cv.save()
        cv.scale(u, u)
        p.color = OPAQUE
        p.shader = RadialGradient(fx, fy, 0.26f, withA(0xFFE2B0, 0.34f * lt * headMul), withA(0xFFE2B0, 0f), Shader.TileMode.CLAMP)
        cv.drawPath(shape, p)
        p.shader = RadialGradient(rx, ry, 0.28f, withA(0xFF3C8C, 0.24f * lt), withA(0xFF3C8C, 0f), Shader.TileMode.CLAMP)
        cv.drawPath(shape, p)
        cv.restore()
        p.shader = null
        p.xfermode = null
    }

    // ---------- GT2 (prototipo da salita, sempre rossa) ----------
    // Sagoma e zone di tono vettorializzate dalla foto (vedi GT2Art.kt); le ruote sono disegnate a parte perché girano.
    const val GT2 = 3
    private const val GT_RED = 0xE2271F

    /** Ruota della GT2: gomma slate, cerchio bianco a 5 razze nere (modello tracciato dalla foto), mozzo grigio. */
    private fun wheelGT(cv: Canvas, p: Paint, x: Float, y: Float, rt: Float, rim: Float, ang: Float, nt: Float, u: Float) {
        p.style = Paint.Style.FILL
        p.shader = null
        p.color = lerpC(0x4B505D, 0x2A2D36, nt) or OPAQUE
        cv.drawCircle(x, y, rt, p)
        stroke(p, rt * 0.022f, 0xFF060203.toInt())
        cv.drawCircle(x, y, rt * 0.99f, p)
        fill(p, lerpC(0xF2EEEA, 0x9C9A9A, nt) or OPAQUE)
        cv.drawCircle(x, y, rim, p)
        stroke(p, rim * 0.014f, 0xFF060203.toInt())
        cv.drawCircle(x, y, rim * 0.985f, p)
        cv.drawCircle(x, y, rim * 0.885f, p)
        cv.save()
        cv.translate(x, y)
        cv.rotate(Math.toDegrees(ang.toDouble()).toFloat())
        cv.scale(rim, rim)
        fill(p, 0xFF060203.toInt())
        cv.drawPath(GT2Art.WEDGES, p)
        cv.restore()
        fill(p, lerpC(0xC9C8CA, 0x7A7A80, nt) or OPAQUE)
        cv.drawCircle(x, y, rim * 0.34f, p)
        stroke(p, rim * 0.014f, 0xFF3A3A40.toInt())
        cv.drawCircle(x, y, rim * 0.34f, p)
        cv.drawCircle(x, y, rim * 0.20f, p)
        cv.drawCircle(x, y, rim * 0.10f, p)
        p.style = Paint.Style.FILL
    }

    private fun gt2(cv: Canvas, p: Paint, path: Path, roadU: Float, k: Float, nt: Float, lt: Float, dist: Float) {
        val u = roadU * k       // unità dell'auto (scalata); `roadU` resta l'unità della strada
        val body = lerpC(shade(GT_RED, 1f - 0.40f * nt), 0x33406A, 0.12f * nt) or OPAQUE
        litBase = GT_RED
        // fari e fanali (posizioni sul muso e sulla coda della foto)
        val fx = GT2Art.gx(2205f)
        val fy = GT2Art.gy(520f)
        val rx = GT2Art.gx(418f)
        val ry = GT2Art.gy(590f)
        // luce fari e fanali (sotto la carrozzeria)
        glow(cv, p, path, roadU, lt, fx * k, fy * k, rx * k, ry * k, dist, GT2Art.gx(2505f) * k)
        groundShadow(cv, p, u, 0.62f)
        cv.save()
        cv.scale(u, u)
        p.style = Paint.Style.FILL
        // sagoma: rosso con sfumatura verticale
        p.color = OPAQUE
        p.shader = LinearGradient(0f, GT2Art.gy(210f), 0f, GT2Art.gy(750f), lerpC(body, 0xFFFFFF, 0.10f), shade(body, 0.74f), Shader.TileMode.CLAMP)
        cv.drawPath(GT2Art.SIL, p)
        p.shader = null
        val cols = intArrayOf(
            shade(body, 0.90f),                                   // rosso medio
            shade(body, 0.72f),                                   // rosso scuro
            shade(body, 0.44f),                                   // rosso molto scuro
            shade(lerpC(body, 0xFFC8B4, 0.45f), 0.92f),           // montante rosato
            lerpC(0x7E6F5D, 0x463C30, nt),                        // pannello marrone
            lerpC(0xA2A6A7, 0x55575C, nt),                        // presa laterale grigia
            lerpC(0x899798, 0x333C3E, nt),                        // parabrezza
            lerpC(0x3E494A, 0x1C2325, nt),                        // finestrino
            lerpC(0x363938, 0x1E1F20, nt),                        // grigio scuro
            lerpC(0x1E1B1B, 0x121010, nt),                        // scuro
            0x060203                                              // nero
        )
        for (i in cols.indices) {
            p.color = cols[i] or OPAQUE
            cv.drawPath(GT2Art.LAYERS[i], p)
        }
        // scritte e sponsor (bianco, giallo, rosso sul bianco, blu, nero)
        val dcols = intArrayOf(
            lerpC(0xF4F1EE, 0x9A9A9E, nt),
            lerpC(0xF8C640, 0x8A6E22, nt),
            body,
            lerpC(0x3C3C80, 0x1C1C40, nt),
            lerpC(0x1C0A06, 0x0E0605, nt)
        )
        for (i in dcols.indices) {
            p.color = dcols[i] or OPAQUE
            cv.drawPath(GT2Art.DECALS[i], p)
        }
        cv.restore()
        p.style = Paint.Style.FILL
        p.shader = null
        bodyShade(cv, p, u, GT2Art.SIL)
        lampLight(cv, p, u, GT2Art.SIL, k)
        bodyLight(cv, p, u, lt, GT2Art.SIL, fx, fy, rx, ry)
        // ruote
        wheelGT(cv, p, GT2Art.REAR_X * u, GT2Art.REAR_Y * u, GT2Art.REAR_R * u, GT2Art.REAR_RIM * u, dist / (GT2Art.REAR_R * u), nt, u)
        wheelGT(cv, p, GT2Art.FRONT_X * u, GT2Art.FRONT_Y * u, GT2Art.FRONT_R * u, GT2Art.FRONT_RIM * u, dist / (GT2Art.FRONT_R * u), nt, u)
        // fanale e faro
        fill(p, lerpC(0xB02840, 0xFF4A70, lt) or OPAQUE)
        rrect(cv, p, u, GT2Art.gx(410f), GT2Art.gy(566f), GT2Art.gx(440f), GT2Art.gy(614f), 0.004f)
        fill(p, lerpC(0xDCE4EE, 0xFFFFFF, lt) or OPAQUE)
        rrect(cv, p, u, GT2Art.gx(2182f), GT2Art.gy(506f), GT2Art.gx(2224f), GT2Art.gy(536f), 0.006f)
        p.style = Paint.Style.FILL
        bloom(cv, p, u, lt, fx, fy, rx, ry)
    }


    // ---------- Cavallino (vettorializzato) e Beast (foto) ----------
    const val CAVALLINO = 4
    const val BEAST = 5
    const val Y_RALLY = 6

    /** Auto con colore fisso (ignorano la scelta del colore) e descrizione per il menu. */
    fun fixedColorLabel(type: Int): String? = when (type) {
        GT2 -> "Colore: rosso (fisso)"
        else -> null
    }

    /** Colori scelgibili per un'auto (indici di COLORS); null = tutti. Cavallino: rosso, nero, giallo e grigio (argento). */
    fun allowedColors(type: Int): IntArray? = when (type) {
        CAVALLINO -> intArrayOf(3, 1, 5, 2)
        Y_RALLY -> intArrayOf(0, 1)   // solo bianco e nero
        else -> null
    }

    /** Indice colore effettivo: se quello salvato non è ammesso per quest'auto si usa il primo ammesso. */
    fun effectiveColor(type: Int, idx: Int): Int {
        val a = allowedColors(type) ?: return idx.coerceIn(0, COLORS.size - 1)
        return if (idx in a) idx else a[0]
    }

    private val tonesCav: FloatArray by lazy { computeTones(CavallinoArt) }

    /**
     * Per ogni livello dell'illustrazione: rapporto di luminosità rispetto alla carrozzeria di base se è un tono di
     * carrozzeria (stessa tinta e colorato: si ricolora col colore scelto), -1 se è neutro (vetri, ombre, cromature, scritte).
     */
    private fun computeTones(art: TracedArt): FloatArray {
        val hb = FloatArray(3)
        android.graphics.Color.colorToHSV(art.silRgb or OPAQUE, hb)
        val lb = lum(art.silRgb).coerceAtLeast(1f)
        return FloatArray(art.layers.size) { i ->
            val cc = art.layerRgb[i]
            val hh = FloatArray(3)
            android.graphics.Color.colorToHSV(cc or OPAQUE, hh)
            var dh = Math.abs(hh[0] - hb[0])
            if (dh > 180f) dh = 360f - dh
            if (hh[1] > 0.30f && dh < 30f) lum(cc) / lb else -1f
        }
    }

    /** Tono di carrozzeria `r` volte la luminosità della base, nel colore scelto (più chiaro = verso il bianco). */
    private fun toneColor(color: Int, r: Float): Int =
        if (r <= 1f) shade(color, r) else lerpC(color, 0xFFFFFF, ((r - 1f) * 0.55f).coerceAtMost(0.5f))

    private fun tracedColor(rgb: Int, kind: Int, nt: Float): Int {
        val c = when (kind) {
            0 -> lerpC(shade(rgb, 1f - 0.40f * nt), 0x33406A, 0.12f * nt)
            1 -> lerpC(rgb, 0x39424C, 0.75f * nt)
            else -> shade(rgb, 1f - 0.30f * nt)
        }
        return c or OPAQUE
    }

    private val spokePath = Path()

    /** Ruota del Cavallino: gomma grigia, cerchio argento a 5 razze a stella (girano), mozzo grigio. */
    private fun wheelCav(cv: Canvas, p: Paint, x: Float, y: Float, rt: Float, ang: Float, nt: Float) {
        p.style = Paint.Style.FILL
        p.shader = null
        p.color = lerpC(0x47474C, 0x242428, nt) or OPAQUE
        cv.drawCircle(x, y, rt, p)
        stroke(p, rt * 0.025f, 0xFF0A0708.toInt())
        cv.drawCircle(x, y, rt * 0.99f, p)
        val rr = rt * 0.80f
        fill(p, lerpC(0xE8E8EA, 0x8E8E92, nt) or OPAQUE)
        cv.drawCircle(x, y, rr, p)
        fill(p, lerpC(0x2B2B30, 0x151518, nt) or OPAQUE)
        cv.drawCircle(x, y, rr * 0.86f, p)
        fill(p, lerpC(0xDADADD, 0x84848A, nt) or OPAQUE)
        for (k in 0 until 5) {
            val a = ang + k * 1.2566371f
            spokePath.reset()
            spokePath.moveTo(x + cos(a - 0.50f) * rr * 0.12f, y + sin(a - 0.50f) * rr * 0.12f)
            spokePath.lineTo(x + cos(a - 0.20f) * rr * 0.88f, y + sin(a - 0.20f) * rr * 0.88f)
            spokePath.lineTo(x + cos(a + 0.20f) * rr * 0.88f, y + sin(a + 0.20f) * rr * 0.88f)
            spokePath.lineTo(x + cos(a + 0.50f) * rr * 0.12f, y + sin(a + 0.50f) * rr * 0.12f)
            spokePath.close()
            cv.drawPath(spokePath, p)
        }
        stroke(p, rr * 0.03f, 0xFF1A1A1E.toInt())
        cv.drawCircle(x, y, rr * 0.99f, p)
        fill(p, lerpC(0xA9A9AE, 0x66666B, nt) or OPAQUE)
        cv.drawCircle(x, y, rr * 0.27f, p)
        fill(p, lerpC(0x55555A, 0x2E2E32, nt) or OPAQUE)
        cv.drawCircle(x, y, rr * 0.10f, p)
        p.style = Paint.Style.FILL
    }

    /** Auto vettorializzata (TracedArt): luce fari sotto, sagoma + zone di colore, luci sul corpo, ruote, fari/fanali, bagliore. */
    private fun traced(
        cv: Canvas, p: Paint, path: Path, roadU: Float, k: Float, art: TracedArt, color: Int, nt: Float, lt: Float, dist: Float, shadowW: Float
    ) {
        val tones = tonesCav
        val u = roadU * k       // unità dell'auto (scalata); `roadU` resta l'unità della strada
        glow(cv, p, path, roadU, lt, art.fx * k, art.fy * k, art.rx * k, art.ry * k, dist, art.nose * k)
        groundShadow(cv, p, u, shadowW)
        cv.save()
        cv.scale(u, u)
        p.style = Paint.Style.FILL
        p.shader = null
        p.color = tracedColor(color, 0, nt)
        cv.drawPath(art.sil, p)
        for (i in art.layers.indices) {
            val r = tones[i]
            p.color = if (r >= 0f) tracedColor(toneColor(color, r), 0, nt) else tracedColor(art.layerRgb[i], art.layerKind[i], nt)
            cv.drawPath(art.layers[i], p)
        }
        cv.restore()
        p.style = Paint.Style.FILL
        p.shader = null
        bodyShade(cv, p, u, art.sil)
        lampLight(cv, p, u, art.sil, k)
        bodyLight(cv, p, u, lt, art.sil, art.fx, art.fy, art.rx, art.ry)
        // ruote (centro e raggio in u, angolo dalla distanza percorsa)
        val ra = dist / (art.rearR * u)
        val fa = dist / (art.frontR * u)
        wheelCav(cv, p, art.rearX * u, art.rearY * u, art.rearR * u, ra, nt)
        wheelCav(cv, p, art.frontX * u, art.frontY * u, art.frontR * u, fa, nt)
        // fanale e faro (si accendono con le luci)
        fill(p, lerpC(0xB02840, 0xFF4A70, lt) or OPAQUE)
        rrect(cv, p, u, art.rx - 0.012f, art.ry - 0.020f, art.rx + 0.012f, art.ry + 0.020f, 0.005f)
        fill(p, withA(lerpC(0xDCE4EE, 0xFFFFFF, lt), 0.30f + 0.70f * lt))
        rrect(cv, p, u, art.fx - 0.030f, art.fy - 0.012f, art.fx + 0.020f, art.fy + 0.012f, 0.006f)
        p.style = Paint.Style.FILL
        bloom(cv, p, u, lt, art.fx, art.fy, art.rx, art.ry)
    }

    /**
     * Ruota della Beast disegnata come cerchio perfetto (gomma, disco freno fermo, 10 razze nere che ruotano attorno
     * al mozzo): nella foto le ruote sono leggermente ellittiche, quindi un disco ritagliato girerebbe storto.
     * Centro (x, y) e raggio gomma `rt` in pixel, `ang` in radianti, `nt` = quanto è buio.
     */
    private fun wheelBeast(cv: Canvas, p: Paint, x: Float, y: Float, rt: Float, ang: Float, nt: Float) {
        p.style = Paint.Style.FILL
        p.shader = null
        p.xfermode = null
        p.colorFilter = null
        // gomma e fianco
        fill(p, lerpC(0x1B1C1F, 0x0E0E11, nt) or OPAQUE)
        cv.drawCircle(x, y, rt, p)
        stroke(p, rt * 0.03f, lerpC(0x33353A, 0x1A1B1F, nt) or OPAQUE)
        cv.drawCircle(x, y, rt * 0.93f, p)
        // canale del cerchio
        val rr = rt * 0.74f
        fill(p, lerpC(0x232428, 0x121316, nt) or OPAQUE)
        cv.drawCircle(x, y, rr, p)
        stroke(p, rt * 0.035f, lerpC(0x55575E, 0x2C2E33, nt) or OPAQUE)
        cv.drawCircle(x, y, rr * 0.98f, p)
        // disco freno (fermo) e pinza
        fill(p, lerpC(0x8E9094, 0x4A4C50, nt) or OPAQUE)
        cv.drawCircle(x, y, rt * 0.47f, p)
        fill(p, lerpC(0x3A3B3F, 0x1E1F22, nt) or OPAQUE)
        cv.drawCircle(x, y, rt * 0.20f, p)
        // 10 razze che ruotano
        stroke(p, rt * 0.085f, lerpC(0x17181B, 0x0C0C0E, nt) or OPAQUE)
        p.strokeCap = Paint.Cap.ROUND
        for (k in 0 until 10) {
            val a = ang + k * 0.6283185f
            cv.drawLine(
                x + cos(a) * rt * 0.13f, y + sin(a) * rt * 0.13f,
                x + cos(a) * rr * 0.94f, y + sin(a) * rr * 0.94f, p
            )
        }
        p.strokeCap = Paint.Cap.BUTT
        // mozzo e bulloni
        fill(p, lerpC(0x26272B, 0x141518, nt) or OPAQUE)
        cv.drawCircle(x, y, rt * 0.16f, p)
        stroke(p, rt * 0.02f, lerpC(0x6A6C72, 0x35373C, nt) or OPAQUE)
        cv.drawCircle(x, y, rt * 0.16f, p)
        fill(p, lerpC(0x9A9CA0, 0x55575C, nt) or OPAQUE)
        for (k in 0 until 4) {
            val a = ang + k * 1.5707963f + 0.7853982f
            cv.drawCircle(x + cos(a) * rt * 0.105f, y + sin(a) * rt * 0.105f, rt * 0.028f, p)
        }
        p.style = Paint.Style.FILL
    }

    /**
     * Beast dalla foto (BeastPhoto): la foto ritagliata ricolorata, luci dei lampioni e dei fari come le altre auto,
     * ruote disegnate a cerchio perfetto (wheelBeast). Il filtro notte scurisce la foto come le altre carrozzerie.
     */
    private fun tracedPhoto(
        cv: Canvas, p: Paint, path: Path, roadU: Float, k: Float, color: Int, nt: Float, lt: Float, dist: Float, shadowW: Float
    ) {
        val art = BeastPhoto
        val u = roadU * k       // unità dell'auto (scalata); `roadU` resta l'unità della strada
        glow(cv, p, path, roadU, lt, art.fx * k, art.fy * k, art.rx * k, art.ry * k, dist, art.nose * k)
        groundShadow(cv, p, u, shadowW)
        val oldFilter = p.isFilterBitmap
        p.style = Paint.Style.FILL
        p.shader = null
        p.xfermode = null
        p.color = OPAQUE
        p.isFilterBitmap = true
        p.colorFilter = BeastPhoto.nightFilter(nt)
        cv.save()
        cv.scale(u, u)
        cv.drawBitmap(art.body(color), null, art.bodyRect, p)
        cv.restore()
        p.colorFilter = null
        p.isFilterBitmap = oldFilter
        lampLight(cv, p, u, art.sil, k)
        bodyLight(cv, p, u, lt, art.sil, art.fx, art.fy, art.rx, art.ry)
        // ruote a cerchio perfetto (angolo dalla distanza percorsa)
        val ra = dist / (art.rearR * u)
        val fa = dist / (art.frontR * u)
        wheelBeast(cv, p, art.rearX * u, art.rearY * u, art.rearR * u, ra, nt)
        wheelBeast(cv, p, art.frontX * u, art.frontY * u, art.frontR * u, fa, nt)
        // fanale e faro dipinti nella foto: di notte si accendono con le luci
        if (lt > 0.02f) {
            fill(p, withA(0xFF4A70, 0.85f * lt))
            rrect(cv, p, u, art.rx - 0.010f, art.ry - 0.018f, art.rx + 0.010f, art.ry + 0.018f, 0.005f)
            fill(p, withA(lerpC(0xDCE4EE, 0xFFFFFF, lt), 0.80f * lt))
            rrect(cv, p, u, art.fx - 0.028f, art.fy - 0.011f, art.fx + 0.026f, art.fy + 0.011f, 0.006f)
        }
        p.style = Paint.Style.FILL
        bloom(cv, p, u, lt, art.fx, art.fy, art.rx, art.ry)
    }

    /**
     * Cavallino dalla foto (CavallinoPhoto): come la Beast, foto ritagliata ricolorata e luci dei lampioni/fari;
     * le ruote sono quelle di sempre (wheelCav, cerchio argento a 5 razze che gira).
     */
    private fun cavPhoto(
        cv: Canvas, p: Paint, path: Path, roadU: Float, k: Float, color: Int, nt: Float, lt: Float, dist: Float, shadowW: Float
    ) {
        val art = CavallinoPhoto
        val u = roadU * k
        glow(cv, p, path, roadU, lt, art.fx * k, art.fy * k, art.rx * k, art.ry * k, dist, art.nose * k)
        groundShadow(cv, p, u, shadowW)
        val oldFilter = p.isFilterBitmap
        p.style = Paint.Style.FILL
        p.shader = null
        p.xfermode = null
        p.color = OPAQUE
        p.isFilterBitmap = true
        p.colorFilter = CavallinoPhoto.nightFilter(nt)
        cv.save()
        cv.scale(u, u)
        cv.drawBitmap(art.body(color), null, art.bodyRect, p)
        cv.restore()
        p.colorFilter = null
        p.isFilterBitmap = oldFilter
        lampLight(cv, p, u, art.sil, k)
        bodyLight(cv, p, u, lt, art.sil, art.fx, art.fy, art.rx, art.ry)
        val ra = dist / (art.rearR * u)
        val fa = dist / (art.frontR * u)
        wheelCav(cv, p, art.rearX * u, art.rearY * u, art.rearR * u, ra, nt)
        wheelCav(cv, p, art.frontX * u, art.frontY * u, art.frontR * u, fa, nt)
        if (lt > 0.02f) {
            fill(p, withA(0xFF4A70, 0.85f * lt))
            rrect(cv, p, u, art.rx - 0.010f, art.ry - 0.018f, art.rx + 0.010f, art.ry + 0.018f, 0.005f)
            fill(p, withA(lerpC(0xDCE4EE, 0xFFFFFF, lt), 0.80f * lt))
            rrect(cv, p, u, art.fx - 0.028f, art.fy - 0.011f, art.fx + 0.026f, art.fy + 0.011f, 0.006f)
        }
        p.style = Paint.Style.FILL
        bloom(cv, p, u, lt, art.fx, art.fy, art.rx, art.ry)
    }

    /** Y Rally (Lancia Ypsilon da rally, foto bianca/nera): luci dei fari e dei lampioni come le altre auto, cerchioni che girano. */
    private fun yRally(
        cv: Canvas, p: Paint, path: Path, roadU: Float, k: Float, color: Int, nt: Float, lt: Float, dist: Float, shadowW: Float
    ) {
        val art = YRallyPhoto
        val u = roadU * k
        glow(cv, p, path, roadU, lt, art.fx * k, art.fy * k, art.rx * k, art.ry * k, dist, art.nose * k)
        groundShadow(cv, p, u, shadowW)
        val oldFilter = p.isFilterBitmap
        p.style = Paint.Style.FILL
        p.shader = null
        p.xfermode = null
        p.color = OPAQUE
        p.isFilterBitmap = true
        p.colorFilter = BeastPhoto.nightFilter(nt)
        cv.save()
        cv.scale(u, u)
        cv.drawBitmap(art.body(color), null, art.bodyRect, p)
        cv.restore()
        p.colorFilter = null
        // vernice chiara: bodyShade dà volume (più scuro verso le minigonne) come sulle altre auto
        bodyShade(cv, p, u, art.sil)
        lampLight(cv, p, u, art.sil, k)
        bodyLight(cv, p, u, lt, art.sil, art.fx, art.fy, art.rx, art.ry)
        // ruote: disco freno e pinza ferma dietro, cerchione della foto che gira
        val tr = art.tyreR * u
        for (w in 0..1) {
            val x = (if (w == 0) art.rearX else art.frontX) * u
            val y = (if (w == 0) art.rearY else art.frontY) * u
            fill(p, lerpC(0x6A6C70, 0x2E3034, nt) or OPAQUE)
            cv.drawCircle(x, y, art.rimR * u * 0.80f, p)
            stroke(p, tr * 0.11f, lerpC(0xC8281E, 0x6A1610, nt) or OPAQUE)
            p.strokeCap = Paint.Cap.BUTT
            rf.set(x - tr * 0.50f, y - tr * 0.50f, x + tr * 0.50f, y + tr * 0.50f)
            cv.drawArc(rf, -75f, 60f, false, p)
        }
        p.style = Paint.Style.FILL
        p.shader = null
        p.color = OPAQUE
        p.isFilterBitmap = true
        p.colorFilter = BeastPhoto.nightFilter(nt)
        val ra = dist / (art.tyreR * u)
        // velocità angolare per frame: a 60 fps le 16 razze passano sopra il passo di campionamento e sembrano girare
        // a velocità diverse (razze lente/indietro, scritte e bulloni veloci). Oltre una certa velocità si sfuma verso il cerchione "mosso".
        val step = Math.abs(ra - lastRa)
        lastRa = ra
        val sm = if (step > 0.6f) lastBlur else (step - 0.05f) / 0.17f
        val blur = sm.coerceIn(0f, 1f)
        lastBlur = blur
        for (w in 0..1) {
            val x = (if (w == 0) art.rearX else art.frontX) * u
            val y = (if (w == 0) art.rearY else art.frontY) * u
            val deg = Math.toDegrees(ra.toDouble()).toFloat() % 360f
            p.alpha = 255
            if (blur < 0.98f) rimPhoto2(cv, p, if (w == 0) art.rimRear else art.rimFront, x, y, u, deg)
            if (blur > 0.02f) {
                p.alpha = (255 * blur).toInt()
                rimPhoto2(cv, p, if (w == 0) art.rimRearBlur else art.rimFrontBlur, x, y, u, 0f)
                p.alpha = 255
            }
        }
        p.colorFilter = null
        p.isFilterBitmap = oldFilter
        // fari e fanali: si accendono di notte
        if (lt > 0.02f) {
            p.style = Paint.Style.FILL
            p.shader = null
            cv.save()
            cv.scale(u, u)
            p.color = withA(lerpC(0xDCE4EE, 0xFFFFFF, lt), 0.85f * lt)
            cv.drawPath(art.headLamp, p)
            p.color = withA(0xFF4A70, 0.85f * lt)
            cv.drawPath(art.tailLamp, p)
            cv.restore()
        }
        p.style = Paint.Style.FILL
        bloom(cv, p, u, lt, art.fx, art.fy, art.rx, art.ry)
    }

    private var lastRa = 0f
    private var lastBlur = 0f

    private fun rimPhoto2(cv: Canvas, p: Paint, bmp: android.graphics.Bitmap, x: Float, y: Float, u: Float, deg: Float) {
        val h = YRallyPhoto.RIM_HALF * u
        rf.set(x - h, y - h, x + h, y + h)
        cv.save()
        cv.rotate(deg, x, y)
        cv.drawBitmap(bmp, null, rf, p)
        cv.restore()
    }

    // ---------- SUV ----------

    private fun suv(cv: Canvas, p: Paint, path: Path, roadU: Float, k: Float, body: Int, nt: Float, lt: Float, dist: Float) {
        val u = roadU * k       // unità dell'auto (scalata); `roadU` resta l'unità della strada
        val wr = 0.095f
        val rwx = -0.31f
        val fwx = 0.304f
        val dark = 0xFF15151B.toInt()
        groundShadow(cv, p, u, 0.56f)
        fill(p, 0xFF0B0B10.toInt())
        rf.set(-0.44f * u, -0.12f * u, 0.44f * u, -0.03f * u)
        cv.drawRect(rf, p)
        fill(p, dark)
        rrect(cv, p, u, -0.503f, -0.135f, -0.45f, -0.093f, 0.012f)
        rrect(cv, p, u, 0.45f, -0.135f, 0.50f, -0.093f, 0.012f)
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = LinearGradient(
            0f, -0.38f * u, 0f, -0.115f * u,
            lerpC(body, 0xFFFFFF, 0.12f), shade(body, 0.62f), Shader.TileMode.CLAMP
        )
        polyArr(cv, p, path, u, SUV_BODY)
        p.shader = null
        p.color = OPAQUE
        p.shader = LinearGradient(
            0f, -0.358f * u, 0f, -0.272f * u,
            lerpC(0x7A6A9E, 0x2A2440, nt), lerpC(0x4B3D70, 0x1C1830, nt), Shader.TileMode.CLAMP
        )
        polyArr(cv, p, path, u, SUV_GLASS)
        p.shader = null
        lampLight(cv, p, u, SUV_PATH, k)
        bodyLight(cv, p, u, lt, SUV_PATH, 0.474f, -0.19f, -0.478f, -0.195f)
        fill(p, 0xFF0F0D16.toInt())
        rf.set(-0.236f * u, -0.358f * u, -0.202f * u, -0.272f * u)
        cv.drawRect(rf, p)
        rf.set(-0.038f * u, -0.358f * u, -0.011f * u, -0.272f * u)
        cv.drawRect(rf, p)
        stroke(p, 0.004f * u, withA(0xFFFFFF, 0.18f))
        line(cv, p, u, -0.47f, -0.272f, 0.17f, -0.272f)
        stroke(p, 0.003f * u, withA(0x000000, 0.45f))
        line(cv, p, u, -0.22f, -0.272f, -0.22f, -0.125f)
        line(cv, p, u, -0.025f, -0.272f, -0.025f, -0.125f)
        fill(p, withA(lerpC(body, 0xFFFFFF, 0.45f), 0.55f))
        rrect(cv, p, u, -0.257f, -0.238f, -0.234f, -0.227f, 0.003f)
        rrect(cv, p, u, -0.084f, -0.238f, -0.043f, -0.227f, 0.003f)
        fill(p, 0xFF1A1622.toInt())
        rrect(cv, p, u, 0.224f, -0.245f, 0.288f, -0.234f, 0.003f)
        fill(p, dark)
        rrect(cv, p, u, 0.131f, -0.290f, 0.169f, -0.253f, 0.012f)
        fill(p, dark)
        val fl = wr * 1.38f
        for (wxp in floatArrayOf(rwx, fwx)) {
            rf.set((wxp - fl) * u, (-wr - fl) * u, (wxp + fl) * u, (-wr + fl) * u)
            cv.drawArc(rf, 180f, 180f, true, p)
            rf.set((wxp - fl) * u, -wr * u, (wxp + fl) * u, -0.06f * u)
            cv.drawRect(rf, p)
        }
        val rim = lerpC(body, 0xFFFFFF, 0.30f)
        wheel(cv, p, rwx * u, -wr * u, wr * u, dist / (wr * u), rim, 6)
        wheel(cv, p, fwx * u, -wr * u, wr * u, dist / (wr * u), rim, 6)
        fill(p, 0xFF0C0C12.toInt())
        rrect(cv, p, u, -0.419f, -0.403f, 0.088f, -0.389f, 0.004f)
        rrect(cv, p, u, -0.395f, -0.390f, -0.385f, -0.378f, 0.001f)
        rrect(cv, p, u, -0.012f, -0.390f, -0.002f, -0.378f, 0.001f)
        rrect(cv, p, u, 0.050f, -0.390f, 0.060f, -0.378f, 0.001f)
        fill(p, lerpC(0x9A2020, 0xFF3B30, lt))
        rrect(cv, p, u, -0.446f, -0.392f, -0.424f, -0.384f, 0.002f)
        fill(p, lerpC(0xC98A1A, 0xFFB22E, lt))
        rrect(cv, p, u, 0.090f, -0.392f, 0.112f, -0.384f, 0.002f)
        fill(p, 0xFF0F0D16.toInt())
        rrect(cv, p, u, 0.426f, -0.226f, 0.482f, -0.152f, 0.012f)
        fill(p, lerpC(0xDCE4EE, 0xFFFFFF, lt))
        rrect(cv, p, u, 0.434f, -0.218f, 0.474f, -0.160f, 0.010f)
        fill(p, lerpC(0xC98A1A, 0xFFB22E, lt))
        rrect(cv, p, u, 0.404f, -0.172f, 0.424f, -0.164f, 0.002f)
        fill(p, lerpC(0xB02840, 0xFF4A70, lt))
        rrect(cv, p, u, -0.478f, -0.236f, -0.446f, -0.155f, 0.008f)
        fill(p, withA(0xFFFFFF, 0.25f * lt))
        rrect(cv, p, u, -0.470f, -0.226f, -0.456f, -0.170f, 0.005f)
        glow(cv, p, path, roadU, lt, 0.474f * k, -0.19f * k, -0.478f * k, -0.195f * k, dist)
        bloom(cv, p, u, lt, 0.474f, -0.19f, -0.478f, -0.195f)
    }

    // ---------- supercar (vettorializzata dalla reference, vedi HyperArt.kt) ----------

    private fun polyPath(path: Path, u: Float, a: FloatArray) {
        path.reset()
        path.moveTo(a[0] * u, a[1] * u)
        var i = 2
        while (i + 1 < a.size) {
            path.lineTo(a[i] * u, a[i + 1] * u)
            i += 2
        }
        path.close()
    }

    private fun hyperLayerColor(l: HyperArt.Layer, body: Int, nt: Float, lt: Float): Int = when (l.kind) {
        0 -> if (l.t <= 0f) shade(body, 1f + l.t) else lerpC(body, 0xFFFFFF, l.t)
        3 -> lerpC(0xDCE4EE, 0xFFFFFF, lt)
        4 -> lerpC(0xB02840, 0xFF4A70, lt)
        else -> shade(l.rgb or OPAQUE, 1f - 0.30f * nt)
    }

    /** Cerchio della supercar (reference): gomma scura, pinza rossa, 12 razze sottili che ruotano, anello chiaro e mozzo. */
    private fun wheel4(cv: Canvas, p: Paint, x: Float, y: Float, r: Float, ang: Float, caliper: Float) {
        p.style = Paint.Style.FILL
        p.color = 0xFF0A0A12.toInt()
        cv.drawCircle(x, y, r * 1.02f, p)
        p.color = 0xFF14141F.toInt()
        cv.drawCircle(x, y, r * 0.90f, p)
        // pinza freno (dietro le razze)
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.BUTT
        p.strokeWidth = r * 0.17f
        p.color = 0xFFD6453A.toInt()
        rf.set(x - r * 0.56f, y - r * 0.56f, x + r * 0.56f, y + r * 0.56f)
        cv.drawArc(rf, caliper, 62f, false, p)
        // razze sottili, leggermente inclinate
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = r * 0.05f
        p.color = 0xFF4B4268.toInt()
        for (i in 0 until 12) {
            val a = ang + i * 0.5235988f
            val b = a - 0.16f
            cv.drawLine(x + cos(a) * r * 0.15f, y + sin(a) * r * 0.15f, x + cos(b) * r * 0.88f, y + sin(b) * r * 0.88f, p)
        }
        // anello chiaro del cerchio
        p.color = 0xFFAD97C4.toInt()
        p.strokeWidth = r * 0.085f
        cv.drawCircle(x, y, r * 0.935f, p)
        p.style = Paint.Style.FILL
        p.color = 0xFFB8A5D0.toInt()
        cv.drawCircle(x, y, r * 0.17f, p)
        p.color = 0xFF2A2440.toInt()
        cv.drawCircle(x, y, r * 0.05f, p)
    }

    private fun hyper(cv: Canvas, p: Paint, path: Path, u: Float, k: Float, body: Int, nt: Float, lt: Float, dist: Float) {
        val uc = u * k          // unità dell'auto (scalata); `u` resta l'unità della strada
        val wr = 0.0628f
        val wy = -0.0636f
        val fwx = 0.2864f
        val rwx = -0.3315f
        // luce fari e fanali (sotto la carrozzeria): posizioni dell'auto scalate, geometria della strada invariata
        glow(cv, p, path, u, lt, 0.436f * k, -0.084f * k, -0.440f * k, -0.152f * k, dist, 0.50f * k)
        // ombra a terra
        groundShadow(cv, p, uc, 0.58f)
        // carrozzeria: sagoma + zone di tono tracciate dalla reference in alta definizione (si ricolorano con `body`)
        cv.save()
        cv.scale(uc, uc)
        fill(p, body)
        cv.drawPath(HyperArt.SIL, p)
        for (l in HyperArt.LAYERS) {
            p.color = hyperLayerColor(l, body, nt, lt)
            cv.drawPath(l.path, p)
        }
        cv.restore()
        p.style = Paint.Style.FILL
        p.shader = null
        lampLight(cv, p, uc, HyperArt.SIL, k)
        bodyLight(cv, p, uc, lt, HyperArt.SIL, 0.436f, -0.084f, -0.440f, -0.152f)
        // ruote
        wheel4(cv, p, rwx * uc, wy * uc, wr * uc, dist / (wr * uc), -28f)
        wheel4(cv, p, fwx * uc, wy * uc, wr * uc, dist / (wr * uc), 150f)
        p.style = Paint.Style.FILL
        bloom(cv, p, uc, lt, 0.436f, -0.084f, -0.440f, -0.152f)
    }

    // ---------- utilitaria (vettorializzata dalla foto di riferimento, stile cartoon: vedi YpsArt.kt) ----------

    /** Cerchio dell'utilitaria: gomma nera, cerchio argento con tante razze sottili che ruotano, mozzo con i bulloni. */
    private fun wheelY(cv: Canvas, p: Paint, x: Float, y: Float, rt: Float, ang: Float, nt: Float) {
        val rr = rt * 0.74f
        val sil = lerpC(0xB4B6B2, 0x6A6C6A, nt) or OPAQUE
        p.style = Paint.Style.FILL
        p.shader = null
        p.color = 0xFF0F0A0A.toInt()
        cv.drawCircle(x, y, rt * 1.02f, p)
        p.color = 0xFF2A2B2A.toInt()
        cv.drawCircle(x, y, rt * 0.92f, p)
        p.color = 0xFF3A3C3B.toInt()
        cv.drawCircle(x, y, rr, p)
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.color = sil
        p.strokeWidth = rr * 0.040f
        for (i in 0 until 24) {
            val a = ang + i * 0.2617994f
            cv.drawLine(x + cos(a) * rr * 0.26f, y + sin(a) * rr * 0.26f, x + cos(a) * rr * 0.95f, y + sin(a) * rr * 0.95f, p)
        }
        p.strokeWidth = rr * 0.10f
        cv.drawCircle(x, y, rr * 0.95f, p)
        p.strokeWidth = rr * 0.04f
        cv.drawCircle(x, y, rr * 0.42f, p)
        p.style = Paint.Style.FILL
        p.color = shade(sil, 1.08f) or OPAQUE
        cv.drawCircle(x, y, rr * 0.27f, p)
        p.color = 0xFF2A2A2E.toInt()
        for (i in 0 until 5) {
            val a = ang + i * 1.2566371f
            cv.drawCircle(x + cos(a) * rr * 0.16f, y + sin(a) * rr * 0.16f, rr * 0.035f, p)
        }
    }

    private fun hatch(cv: Canvas, p: Paint, path: Path, roadU: Float, k: Float, body: Int, nt: Float, lt: Float, dist: Float) {
        val u = roadU * k       // unità dell'auto (scalata); `roadU` resta l'unità della strada
        val fx = YpsArt.gx(885f)
        val fy = YpsArt.gy(535f)
        val rx = YpsArt.gx(140f)
        val ry = YpsArt.gy(505f)
        // luce fari e fanali (sotto la carrozzeria)
        glow(cv, p, path, roadU, lt, fx * k, fy * k, rx * k, ry * k, dist, YpsArt.gx(945f) * k)
        groundShadow(cv, p, u, 0.56f)
        // carrozzeria: sagoma piatta + zone di tono e contorni tracciati dalla foto (si ricolora con `body`)
        cv.save()
        cv.scale(u, u)
        fill(p, body)
        cv.drawPath(YpsArt.SIL, p)
        val cols = intArrayOf(
            shade(body, 0.80f),                         // carrozzeria in ombra
            lerpC(body, 0xFFFFFF, 0.30f),               // riflesso chiaro
            lerpC(0x3C3E3D, 0x1E201F, nt),              // vetro
            lerpC(0x2E302E, 0x151615, nt),              // vetro scuro
            lerpC(0x1B1D1B, 0x0E0F0E, nt),              // grigio scuro (paraurti, specchio)
            lerpC(0x9EA09D, 0x5A5C5A, nt),              // argento
            lerpC(0xCCCBC9, 0x6A6A68, nt),              // maniglia
            lerpC(0xDCE4EE, 0xFFFFFF, lt),              // faro
            lerpC(0xD8D8DC, 0xFF4A70, lt),              // fanale
            0x0F0505                                    // contorni neri
        )
        for (i in cols.indices) {
            p.color = cols[i] or OPAQUE
            cv.drawPath(YpsArt.LAYERS[i], p)
        }
        // contorno nero continuo attorno alla sagoma (stile cartoon, come la supercar)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 0.0040f
        p.strokeJoin = Paint.Join.ROUND
        p.color = 0xFF0F0505.toInt()
        cv.drawPath(YpsArt.SIL, p)
        cv.restore()
        p.style = Paint.Style.FILL
        p.shader = null
        bodyShade(cv, p, u, YpsArt.SIL)
        lampLight(cv, p, u, YpsArt.SIL, k)
        bodyLight(cv, p, u, lt, YpsArt.SIL, fx, fy, rx, ry)
        // ruote
        wheelY(cv, p, YpsArt.REAR_X * u, YpsArt.REAR_Y * u, YpsArt.REAR_R * u, dist / (YpsArt.REAR_R * u), nt)
        wheelY(cv, p, YpsArt.FRONT_X * u, YpsArt.FRONT_Y * u, YpsArt.FRONT_R * u, dist / (YpsArt.FRONT_R * u), nt)
        p.style = Paint.Style.FILL
        bloom(cv, p, u, lt, fx, fy, rx, ry)
    }
}
