package app.cityweather

import android.graphics.Canvas
import android.graphics.LinearGradient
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
    val NAMES = arrayOf("SUV del deserto", "Supercar", "Utilitaria", "GT2")
    val COLOR_NAMES = arrayOf("Bianco", "Nero", "Argento", "Rosso", "Arancio", "Giallo", "Verde", "Blu", "Viola")
    val COLORS = intArrayOf(
        0xF2F2F2, 0x1C1C22, 0xB0B6BF, 0xD32F2F, 0xF57C00,
        0xFBC02D, 0x2E9E4F, 0x2962FF, 0x8E44AD
    )
    private val SUV_BODY = floatArrayOf(
        -0.472f, -0.115f, -0.476f, -0.285f, -0.468f, -0.372f, -0.452f, -0.380f, 0.115f, -0.380f,
        0.18f, -0.275f, 0.445f, -0.250f, 0.472f, -0.235f, 0.472f, -0.115f
    )
    private val SUV_GLASS = floatArrayOf(-0.419f, -0.358f, 0.108f, -0.358f, 0.165f, -0.272f, -0.419f, -0.272f)

    private val rf = RectF()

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
     * type: 0 = SUV, 1 = Supercar, 2 = Utilitaria, 3 = GT2 (sempre rossa).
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
        val body = shade(color, 1f - 0.40f * nt)
        when (type) {
            0 -> suv(cv, p, path, u, body, nt, lt, dist)
            1 -> hyper(cv, p, path, u, body, nt, lt, dist)
            2 -> hatch(cv, p, path, u, body, nt, lt, dist)
            3 -> gt2(cv, p, path, u, nt, lt, dist) // sempre rossa: ignora il colore scelto
            else -> suv(cv, p, path, u, body, nt, lt, dist) // fallback sicuro
        }
        p.style = Paint.Style.FILL
        p.shader = null
        p.xfermode = null
    }

    /**
     * Luce dei lampioni sulla carrozzeria (effetto della reference): un alone caldo che scivola sul corpo
     * mentre il lampione passa sopra l'auto. `shape` è la sagoma in unità u (viene riempita, quindi niente clip sporche).
     */
    private fun lampLight(cv: Canvas, p: Paint, u: Float, shape: Path, k: Float = 1f) {
        if (lampN == 0 || lampOnV <= 0.05f) return
        val warm = 0xFFC890
        p.style = Paint.Style.FILL
        p.xfermode = Gfx.ADD
        cv.save()
        cv.scale(u, u)
        for (i in 0 until lampN) {
            val lx = lampRel[i] / k
            if (lx < -1.2f || lx > 1.2f) continue
            p.color = OPAQUE
            p.shader = RadialGradient(
                lx, -0.40f, 0.58f,
                withA(warm, 0.25f * lampOnV), withA(warm, 0f), Shader.TileMode.CLAMP
            )
            cv.drawPath(shape, p)
            // riflesso più stretto e brillante sul tetto/cofano
            p.color = OPAQUE
            p.shader = RadialGradient(
                lx, -0.34f, 0.22f,
                withA(0xFFF0DA, 0.13f * lampOnV), withA(0xFFF0DA, 0f), Shader.TileMode.CLAMP
            )
            cv.drawPath(shape, p)
        }
        cv.restore()
        p.shader = null
        p.xfermode = null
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

    /** Fari + fanali: luce sulla strada (glow) e piccolo bagliore sulle lampade (bloom). */
    private fun lights(
        cv: Canvas, p: Paint, path: Path, u: Float, lt: Float,
        fx: Float, fy: Float, rx: Float, ry: Float, dist: Float
    ) {
        glow(cv, p, path, u, lt, fx, fy, rx, ry, dist)
        bloom(cv, p, u, lt, fx, fy, rx, ry)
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
        p.shader = RadialGradient(rx, ry, 0.36f, withA(0xFF3C8C, 0.48f * lt), withA(0xFF3C8C, 0f), Shader.TileMode.CLAMP)
        cv.drawPath(shape, p)
        cv.restore()
        p.shader = null
        p.xfermode = null
    }

    // ---------- GT2 (prototipo da salita, sempre rossa) ----------
    // Sagoma tracciata dalla reference (coordinate foto in pixel -> unità u: x da 1285, y da 846, scala 2440).
    const val GT2 = 3
    private const val GT_RED = 0xE2271F
    private fun gx(v: Float) = (v - 1285f) / 2440f
    private fun gy(v: Float) = (v - 846f) / 2440f
    private fun gt(vararg v: Float): FloatArray = FloatArray(v.size) { if (it % 2 == 0) gx(v[it]) else gy(v[it]) }
    private val GT_BODY = gt(410f, 540f,520f, 537f,525f, 400f,532f, 360f,555f, 275f,620f, 262f,760f, 245f,1000f, 225f,1250f, 212f,1420f, 213f,1465f, 225f,1745f, 398f,1850f, 408f,1950f, 440f,2100f, 468f,2170f, 498f,2228f, 545f,2222f, 575f,2178f, 585f,2165f, 745f,930f, 748f,905f, 700f,570f, 650f,412f, 640f)
    private val GT_WING = gt(65f, 30f,455f, 35f,482f, 60f,484f, 325f,440f, 345f,352f, 348f,65f, 225f)
    private val GT_STRUTS = gt(356f, 350f,540f, 378f,518f, 527f,392f, 497f,400f, 430f)
    private val GT_SCOOP = gt(850f, 230f,1000f, 196f,1180f, 168f,1232f, 175f,1246f, 205f,1200f, 212f)
    private val GT_QUARTER = gt(618f, 350f,650f, 292f,700f, 268f,1225f, 250f,1225f, 410f,700f, 405f,640f, 382f)
    private val GT_SIDEGLASS = gt(1225f, 250f,1440f, 252f,1522f, 288f,1692f, 382f,1700f, 402f,1672f, 466f,1235f, 412f)
    private val GT_WSHIELD = gt(1452f, 226f,1502f, 242f,1746f, 392f,1698f, 402f,1520f, 290f)
    private val GT_BROWN = gt(1688f, 468f,1792f, 462f,1795f, 692f,1690f, 690f)
    private val GT_SKIRT = gt(930f, 742f,1790f, 735f,1806f, 744f,1782f, 770f,940f, 772f)
    private val GT_VALANCE = gt(392f, 497f,412f, 540f,412f, 645f,570f, 652f,566f, 700f,418f, 690f)
    private val GT_SPLITTER = gt(2176f, 568f,2216f, 576f,2500f, 700f,2506f, 722f,2186f, 766f)
    private val GT_POD = gt(925f, 610f,1005f, 610f,1005f, 770f,925f, 770f)
    private val GT_PATH: Path by lazy { unitPath(GT_BODY) }

    private fun wheelGT(cv: Canvas, p: Paint, x: Float, y: Float, r: Float, ang: Float, nt: Float) {
        fill(p, lerpC(0xFF3A3B52.toInt(), 0xFF22232F.toInt(), nt))
        cv.drawCircle(x, y, r, p)
        fill(p, 0xFF1C1D28.toInt())
        cv.drawCircle(x, y, r * 0.86f, p)
        fill(p, lerpC(0xF1F1F4, 0x9C9DA6, nt) or OPAQUE)
        cv.drawCircle(x, y, r * 0.70f, p)
        stroke(p, r * 0.20f, 0xFF15151B.toInt())
        val step = 6.2831855f / 5f
        for (k in 0 until 5) {
            val a = ang + k * step
            cv.drawLine(x + cos(a) * r * 0.30f, y + sin(a) * r * 0.30f, x + cos(a) * r * 0.62f, y + sin(a) * r * 0.62f, p)
        }
        fill(p, lerpC(0xC9CBD2, 0x7A7C84, nt) or OPAQUE)
        cv.drawCircle(x, y, r * 0.17f, p)
        fill(p, 0xFF2A2A30.toInt())
        cv.drawCircle(x, y, r * 0.06f, p)
    }

    private fun gt2(cv: Canvas, p: Paint, path: Path, u: Float, nt: Float, lt: Float, dist: Float) {
        val body = shade(GT_RED, 1f - 0.40f * nt) or OPAQUE
        val wr = 0.0721f
        val wy = -0.0721f
        val rwx = -0.2270f
        val fwx = 0.2889f
        val fx = 0.378f
        val fy = -0.1336f
        val rx = -0.3553f
        val ry = -0.1328f
        val dark = 0xFF15151B.toInt()
        // luce fari e fanali (sotto la carrozzeria)
        glow(cv, p, path, u, lt, fx, fy, rx, ry, dist)
        groundShadow(cv, p, u, 0.60f)
        // dietro la carrozzeria: puntoni dell'ala, fondo posteriore, presa d'aria sul tetto
        fill(p, 0xFF17171C.toInt())
        polyArr(cv, p, path, u, GT_STRUTS)
        polyArr(cv, p, path, u, GT_VALANCE)
        polyArr(cv, p, path, u, GT_SCOOP)
        // ala posteriore
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = LinearGradient(0f, -0.32f * u, 0f, -0.14f * u, lerpC(body, 0xFFFFFF, 0.10f), shade(body, 0.78f), Shader.TileMode.CLAMP)
        polyArr(cv, p, path, u, GT_WING)
        // carrozzeria
        p.shader = LinearGradient(0f, -0.247f * u, 0f, -0.04f * u, lerpC(body, 0xFFFFFF, 0.12f), shade(body, 0.66f), Shader.TileMode.CLAMP)
        polyArr(cv, p, path, u, GT_BODY)
        p.shader = null
        // vetri e pannello marrone del montante
        fill(p, 0xFF141418.toInt())
        polyArr(cv, p, path, u, GT_QUARTER)
        fill(p, lerpC(0x4A5A60, 0x1E2528, nt) or OPAQUE)
        polyArr(cv, p, path, u, GT_SIDEGLASS)
        fill(p, lerpC(0x6F8088, 0x2A3238, nt) or OPAQUE)
        polyArr(cv, p, path, u, GT_WSHIELD)
        fill(p, lerpC(0x86694A, 0x4A3B2A, nt) or OPAQUE)
        polyArr(cv, p, path, u, GT_BROWN)
        // linea di spalla
        stroke(p, 0.004f * u, withA(0xFFFFFF, 0.18f))
        line(cv, p, u, gx(525f), gy(400f), gx(1660f), gy(440f))
        p.style = Paint.Style.FILL
        lampLight(cv, p, u, GT_PATH)
        bodyLight(cv, p, u, lt, GT_PATH, fx, fy, rx, ry)
        // passaruota
        fill(p, dark)
        val fl = 0.082f
        for (wxp in floatArrayOf(rwx, fwx)) {
            rf.set((wxp - fl) * u, (wy - fl) * u, (wxp + fl) * u, (wy + fl) * u)
            cv.drawArc(rf, 180f, 180f, true, p)
            rf.set((wxp - fl) * u, wy * u, (wxp + fl) * u, -0.040f * u)
            cv.drawRect(rf, p)
        }
        // ruote bianche a 5 razze
        wheelGT(cv, p, rwx * u, wy * u, wr * u, dist / (wr * u), nt)
        wheelGT(cv, p, fwx * u, wy * u, wr * u, dist / (wr * u), nt)
        // minigonna, presa laterale grigia con i due fori, splitter anteriore
        fill(p, dark)
        polyArr(cv, p, path, u, GT_SKIRT)
        polyArr(cv, p, path, u, GT_SPLITTER)
        fill(p, lerpC(0xA6A8AA, 0x55575C, nt) or OPAQUE)
        polyArr(cv, p, path, u, GT_POD)
        fill(p, 0xFF111114.toInt())
        cv.drawCircle(gx(968f) * u, gy(658f) * u, 17f / 2440f * u, p)
        cv.drawCircle(gx(968f) * u, gy(707f) * u, 21f / 2440f * u, p)
        // fanale e faro
        fill(p, lerpC(0xB02840, 0xFF4A70, lt) or OPAQUE)
        rrect(cv, p, u, gx(404f), gy(505f), gx(432f), gy(540f), 0.004f)
        fill(p, lerpC(0xDCE4EE, 0xFFFFFF, lt) or OPAQUE)
        rrect(cv, p, u, gx(2148f), gy(502f), gx(2210f), gy(538f), 0.006f)
        p.style = Paint.Style.FILL
        bloom(cv, p, u, lt, fx, fy, rx, ry)
    }

    // ---------- SUV ----------

    private fun suv(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, nt: Float, lt: Float, dist: Float) {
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
        lampLight(cv, p, u, SUV_PATH)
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
        lights(cv, p, path, u, lt, 0.474f, -0.19f, -0.478f, -0.195f, dist)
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

    /** Scala della supercar rispetto alle altre auto (è più lunga: ~5 m contro ~4 m). */
    private const val HYPER_SCALE = 1.25f

    private fun hyper(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, nt: Float, lt: Float, dist: Float) {
        val k = HYPER_SCALE
        val uc = u * k          // unità dell'auto (più grande); `u` resta l'unità della strada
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

    // ---------- utilitaria (ricostruita dalla foto di riferimento, vedi HatchArt.kt) ----------

    /** Cerchio dell'utilitaria: gomma, cerchio argento a razze "a Y" che ruotano, anello e mozzo. */
    private fun wheelH(cv: Canvas, p: Paint, x: Float, y: Float, rt: Float, ang: Float, nt: Float) {
        val rr = rt * 0.727f
        val sil = lerpC(0xBCC0C9, 0x70747F, nt)
        p.style = Paint.Style.FILL
        p.color = 0xFF0C0C10.toInt()
        cv.drawCircle(x, y, rt * 1.03f, p)
        p.color = 0xFF26262C.toInt()
        cv.drawCircle(x, y, rr, p)
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.color = sil or OPAQUE
        p.strokeWidth = rr * 0.075f
        for (i in 0 until 10) {
            val a = ang + i * 0.6283185f
            val mx = x + cos(a) * rr * 0.52f
            val my = y + sin(a) * rr * 0.52f
            cv.drawLine(x + cos(a) * rr * 0.22f, y + sin(a) * rr * 0.22f, mx, my, p)
            for (sg in -1..1 step 2) {
                val b = a + sg * 0.17f
                cv.drawLine(mx, my, x + cos(b) * rr * 0.93f, y + sin(b) * rr * 0.93f, p)
            }
        }
        p.strokeWidth = rr * 0.07f
        cv.drawCircle(x, y, rr * 0.955f, p)
        p.style = Paint.Style.FILL
        p.color = shade(sil, 1.08f) or OPAQUE
        cv.drawCircle(x, y, rr * 0.24f, p)
        p.color = 0xFF2A2A30.toInt()
        cv.drawCircle(x, y, rr * 0.07f, p)
    }

    private fun hatch(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, nt: Float, lt: Float, dist: Float) {
        val wr = 0.0767f
        val wy = -0.0767f
        val rwx = -0.3454f
        val fwx = 0.3001f
        // luce fari e fanali (sotto la carrozzeria)
        glow(cv, p, path, u, lt, 0.4321f, -0.2025f, -0.4421f, -0.2237f, dist, 0.50f)
        // ombra a terra
        groundShadow(cv, p, u, 0.56f)
        // carrozzeria: sagoma + zone di tono tracciate dalla foto (si ricolorano con `body`)
        cv.save()
        cv.scale(u, u)
        fill(p, body)
        cv.drawPath(HatchArt.SIL, p)
        for (l in HatchArt.LAYERS) {
            p.color = hyperLayerColor(l, body, nt, lt)
            cv.drawPath(l.path, p)
        }
        cv.restore()
        p.style = Paint.Style.FILL
        p.shader = null
        lampLight(cv, p, u, HatchArt.SIL)
        bodyLight(cv, p, u, lt, HatchArt.SIL, 0.4321f, -0.2025f, -0.4421f, -0.2237f)
        // ruote
        wheelH(cv, p, rwx * u, wy * u, wr * u, dist / (wr * u), nt)
        wheelH(cv, p, fwx * u, wy * u, wr * u, dist / (wr * u), nt)
        p.style = Paint.Style.FILL
        bloom(cv, p, u, lt, 0.4321f, -0.2025f, -0.4421f, -0.2237f)
    }
}
