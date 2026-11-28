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
    val NAMES = arrayOf("SUV del deserto", "Coupé sportiva", "Supercar", "Superbike", "Utilitaria")
    val COLOR_NAMES = arrayOf("Bianco", "Nero", "Argento", "Rosso", "Arancio", "Giallo", "Verde", "Blu", "Viola")
    val COLORS = intArrayOf(
        0xF2F2F2, 0x1C1C22, 0xB0B6BF, 0xD32F2F, 0xF57C00,
        0xFBC02D, 0x2E9E4F, 0x2962FF, 0x8E44AD
    )
    val AUTO = intArrayOf(0x8E54C9, 0xE8C9C0, 0x8E44AD, 0xC0392B, 0xE8710A)

    private class Spec(
        val body: FloatArray, val glass: FloatArray,
        val rwx: Float, val fwx: Float, val wr: Float,
        val headX: Float, val headY: Float, val tailX: Float, val tailY: Float,
        val topY: Float, val botY: Float
    )

    private val COUPE = Spec(
        floatArrayOf(
            -0.50f, -0.06f, -0.505f, -0.115f, -0.47f, -0.15f, -0.38f, -0.172f, -0.26f, -0.195f,
            -0.15f, -0.208f, -0.02f, -0.212f, 0.08f, -0.198f, 0.17f, -0.15f, 0.30f, -0.125f,
            0.43f, -0.105f, 0.495f, -0.085f, 0.50f, -0.06f
        ),
        floatArrayOf(-0.20f, -0.165f, -0.12f, -0.203f, -0.02f, -0.206f, 0.07f, -0.193f, 0.14f, -0.152f, -0.02f, -0.152f),
        -0.29f, 0.30f, 0.072f, 0.49f, -0.10f, -0.50f, -0.105f, -0.212f, -0.06f
    )
    private val SUV_BODY = floatArrayOf(
        -0.472f, -0.115f, -0.476f, -0.285f, -0.468f, -0.372f, -0.452f, -0.380f, 0.115f, -0.380f,
        0.18f, -0.275f, 0.445f, -0.250f, 0.472f, -0.235f, 0.472f, -0.115f
    )
    private val SUV_GLASS = floatArrayOf(-0.419f, -0.358f, 0.108f, -0.358f, 0.165f, -0.272f, -0.419f, -0.272f)

    private val rf = RectF()

    /** dist = distanza percorsa in pixel (fa girare le ruote), nt = quanto è buio, lt = intensità luci. */
    fun draw(
        cv: Canvas, p: Paint, path: Path, type: Int, u: Float, color: Int,
        nt: Float, lt: Float, t: Float, dist: Float
    ) {
        val body = shade(color, 1f - 0.40f * nt)
        when (type) {
            0 -> suv(cv, p, path, u, body, nt, lt, dist)
            1 -> solid(cv, p, path, 1, u, COUPE, body, nt, lt, dist)
            2 -> hyper(cv, p, path, u, body, nt, lt, dist)
            3 -> superbike(cv, p, path, u * 0.62f, body, lt, dist)
            else -> hatch(cv, p, path, u, body, nt, lt, dist)
        }
        p.style = Paint.Style.FILL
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
        // pinza del freno
        p.color = 0xFFD2452F.toInt()
        rf.set(x + r * 0.10f, y - r * 0.50f, x + r * 0.34f, y - r * 0.14f)
        cv.drawRoundRect(rf, r * 0.05f, r * 0.05f, p)
        // raggi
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

    /**
     * Luci: alone e cono dei fari, pozza sull'asfalto, striature di velocità,
     * alone del fanale e scia rossa dietro l'auto.
     */
    private fun lights(
        cv: Canvas, p: Paint, path: Path, u: Float, lt: Float,
        fx: Float, fy: Float, rx: Float, ry: Float, dist: Float
    ) {
        if (lt <= 0.02f) return
        val cream = 0xFFF1C0
        val red = 0xFF4A70
        p.style = Paint.Style.FILL
        p.xfermode = Gfx.ADD
        // pozza di luce sulla strada davanti
        cv.save()
        cv.translate((fx + 0.52f) * u, -0.07f * u)
        cv.scale(1f, 0.24f)
        p.color = OPAQUE // l'alpha del paint moltiplica lo shader
        p.shader = RadialGradient(0f, 0f, 0.62f * u, withA(cream, 0.80f * lt), withA(cream, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, 0.62f * u, p)
        cv.restore()
        // cono dei fari
        p.color = OPAQUE // l'alpha del paint moltiplica lo shader
        p.shader = LinearGradient(
            fx * u, 0f, (fx + 1.1f) * u, 0f,
            withA(cream, 0.50f * lt), withA(cream, 0f), Shader.TileMode.CLAMP
        )
        path.reset()
        path.moveTo(fx * u, (fy - 0.02f) * u)
        path.lineTo((fx + 1.1f) * u, (fy - 0.07f) * u)
        path.lineTo((fx + 1.1f) * u, -0.015f * u)
        path.lineTo(fx * u, (fy + 0.025f) * u)
        path.close()
        cv.drawPath(path, p)
        // striature di velocità
        p.shader = null
        p.color = withA(cream, 0.22f * lt)
        for (i in 0 until 6) {
            val ph = fmod(i * 0.173f - dist / u * 1.4f, 1f)
            val bx = fx + 0.12f + ph * 0.95f
            val bw = 0.07f + 0.04f * (i % 3)
            val by = -0.13f + i * 0.02f
            cv.drawRect(bx * u, by * u, (bx + bw) * u, (by + 0.006f) * u, p)
        }
        // alone del faro
        p.color = OPAQUE // l'alpha del paint moltiplica lo shader
        p.shader = RadialGradient(
            fx * u, fy * u, 0.17f * u, withA(0xFFFFFF, 0.70f * lt), withA(cream, 0f), Shader.TileMode.CLAMP
        )
        cv.drawCircle(fx * u, fy * u, 0.17f * u, p)
        // alone del fanale
        p.color = OPAQUE // l'alpha del paint moltiplica lo shader
        p.shader = RadialGradient(
            rx * u, ry * u, 0.16f * u, withA(red, 0.85f * lt), withA(red, 0f), Shader.TileMode.CLAMP
        )
        cv.drawCircle(rx * u, ry * u, 0.16f * u, p)
        // scia rossa sulla strada dietro
        cv.save()
        cv.translate((rx - 0.30f) * u, -0.07f * u)
        cv.scale(1f, 0.26f)
        p.color = OPAQUE // l'alpha del paint moltiplica lo shader
        p.shader = RadialGradient(0f, 0f, 0.65f * u, withA(red, 0.55f * lt), withA(red, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, 0.65f * u, p)
        cv.restore()
        p.shader = null
        p.color = withA(0xFF6A80, 0.20f * lt)
        for (i in 0 until 5) {
            val ph = fmod(i * 0.21f - dist / u * 1.2f, 1f)
            val bx = rx - 0.08f - ph * 0.55f
            val by = -0.12f + i * 0.022f
            cv.drawRect(bx * u, by * u, (bx + 0.09f) * u, (by + 0.006f) * u, p)
        }
        p.xfermode = null
    }

    // ---------- SUV (modello principale) ----------

    private fun suv(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, nt: Float, lt: Float, dist: Float) {
        val wr = 0.095f
        val rwx = -0.31f
        val fwx = 0.304f
        val dark = 0xFF15151B.toInt()
        // ombra a terra
        fill(p, withA(0x000000, 0.45f))
        rf.set(-0.52f * u, -0.02f * u, 0.52f * u, 0.03f * u)
        cv.drawOval(rf, p)
        // sottoscocca scuro
        fill(p, 0xFF0B0B10.toInt())
        rf.set(-0.44f * u, -0.12f * u, 0.44f * u, -0.03f * u)
        cv.drawRect(rf, p)
        // paraurti neri
        fill(p, dark)
        rrect(cv, p, u, -0.503f, -0.135f, -0.45f, -0.093f, 0.012f)
        rrect(cv, p, u, 0.45f, -0.135f, 0.50f, -0.093f, 0.012f)
        // carrozzeria
        p.style = Paint.Style.FILL
        p.color = OPAQUE // l'alpha del paint moltiplica lo shader
        p.shader = LinearGradient(
            0f, -0.38f * u, 0f, -0.115f * u,
            lerpC(body, 0xFFFFFF, 0.12f), shade(body, 0.62f), Shader.TileMode.CLAMP
        )
        polyArr(cv, p, path, u, SUV_BODY)
        p.shader = null
        // vetri
        p.color = OPAQUE // l'alpha del paint moltiplica lo shader
        p.shader = LinearGradient(
            0f, -0.358f * u, 0f, -0.272f * u,
            lerpC(0x7A6A9E, 0x2A2440, nt), lerpC(0x4B3D70, 0x1C1830, nt), Shader.TileMode.CLAMP
        )
        polyArr(cv, p, path, u, SUV_GLASS)
        p.shader = null
        // montanti
        fill(p, 0xFF0F0D16.toInt())
        rf.set(-0.236f * u, -0.358f * u, -0.202f * u, -0.272f * u)
        cv.drawRect(rf, p)
        rf.set(-0.038f * u, -0.358f * u, -0.011f * u, -0.272f * u)
        cv.drawRect(rf, p)
        // linea di cintura
        stroke(p, 0.004f * u, withA(0xFFFFFF, 0.18f))
        line(cv, p, u, -0.47f, -0.272f, 0.17f, -0.272f)
        // portiere e maniglie
        stroke(p, 0.003f * u, withA(0x000000, 0.45f))
        line(cv, p, u, -0.22f, -0.272f, -0.22f, -0.125f)
        line(cv, p, u, -0.025f, -0.272f, -0.025f, -0.125f)
        fill(p, withA(lerpC(body, 0xFFFFFF, 0.45f), 0.55f))
        rrect(cv, p, u, -0.257f, -0.238f, -0.234f, -0.227f, 0.003f)
        rrect(cv, p, u, -0.084f, -0.238f, -0.043f, -0.227f, 0.003f)
        // sfiato sul cofano
        fill(p, 0xFF1A1622.toInt())
        rrect(cv, p, u, 0.224f, -0.245f, 0.288f, -0.234f, 0.003f)
        // specchietto
        fill(p, dark)
        rrect(cv, p, u, 0.131f, -0.290f, 0.169f, -0.253f, 0.012f)
        // parafanghi svasati neri
        fill(p, dark)
        val fl = wr * 1.38f
        for (wxp in floatArrayOf(rwx, fwx)) {
            rf.set((wxp - fl) * u, (-wr - fl) * u, (wxp + fl) * u, (-wr + fl) * u)
            cv.drawArc(rf, 180f, 180f, true, p)
            rf.set((wxp - fl) * u, -wr * u, (wxp + fl) * u, -0.06f * u)
            cv.drawRect(rf, p)
        }
        // ruote
        val rim = lerpC(body, 0xFFFFFF, 0.30f)
        wheel(cv, p, rwx * u, -wr * u, wr * u, dist / (wr * u), rim, 6)
        wheel(cv, p, fwx * u, -wr * u, wr * u, dist / (wr * u), rim, 6)
        // portapacchi con luci di ingombro
        fill(p, 0xFF0C0C12.toInt())
        rrect(cv, p, u, -0.419f, -0.403f, 0.088f, -0.389f, 0.004f)
        rrect(cv, p, u, -0.395f, -0.390f, -0.385f, -0.378f, 0.001f)
        rrect(cv, p, u, -0.012f, -0.390f, -0.002f, -0.378f, 0.001f)
        rrect(cv, p, u, 0.050f, -0.390f, 0.060f, -0.378f, 0.001f)
        fill(p, lerpC(0x9A2020, 0xFF3B30, lt))
        rrect(cv, p, u, -0.446f, -0.392f, -0.424f, -0.384f, 0.002f)
        fill(p, lerpC(0xC98A1A, 0xFFB22E, lt))
        rrect(cv, p, u, 0.090f, -0.392f, 0.112f, -0.384f, 0.002f)
        // faro anteriore: cornice scura + vetro bianco
        fill(p, 0xFF0F0D16.toInt())
        rrect(cv, p, u, 0.426f, -0.226f, 0.482f, -0.152f, 0.012f)
        fill(p, lerpC(0xDCE4EE, 0xFFFFFF, lt))
        rrect(cv, p, u, 0.434f, -0.218f, 0.474f, -0.160f, 0.010f)
        // freccia ambra
        fill(p, lerpC(0xC98A1A, 0xFFB22E, lt))
        rrect(cv, p, u, 0.404f, -0.172f, 0.424f, -0.164f, 0.002f)
        // fanale posteriore
        fill(p, lerpC(0xB02840, 0xFF4A70, lt))
        rrect(cv, p, u, -0.478f, -0.236f, -0.446f, -0.155f, 0.008f)
        fill(p, withA(0xFFFFFF, 0.25f * lt))
        rrect(cv, p, u, -0.470f, -0.226f, -0.456f, -0.170f, 0.005f)
        lights(cv, p, path, u, lt, 0.474f, -0.19f, -0.478f, -0.195f, dist)
    }

    // ---------- coupé ----------

    private fun solid(
        cv: Canvas, p: Paint, path: Path, type: Int, u: Float, s: Spec, body: Int,
        nt: Float, lt: Float, dist: Float
    ) {
        fill(p, withA(0x000000, 0.42f))
        rf.set(-0.53f * u, -0.014f * u, 0.53f * u, 0.024f * u)
        cv.drawOval(rf, p)
        fill(p, 0xFF0B0B10.toInt())
        rf.set(-0.47f * u, s.botY * u, 0.47f * u, -0.016f * u)
        cv.drawRect(rf, p)
        p.style = Paint.Style.FILL
        p.color = OPAQUE // l'alpha del paint moltiplica lo shader
        p.shader = LinearGradient(
            0f, s.topY * u, 0f, s.botY * u,
            lerpC(body, 0xFFFFFF, 0.20f), shade(body, 0.70f), Shader.TileMode.CLAMP
        )
        polyArr(cv, p, path, u, s.body)
        p.shader = null
        fill(p, withA(0x000000, 0.38f))
        rf.set(-0.46f * u, (s.botY - 0.020f) * u, 0.46f * u, s.botY * u)
        cv.drawRect(rf, p)
        fill(p, 0xFF0C0C12.toInt())
        cv.drawCircle(s.rwx * u, -s.wr * u, s.wr * 1.2f * u, p)
        cv.drawCircle(s.fwx * u, -s.wr * u, s.wr * 1.2f * u, p)
        val rim = 0xFFC9CDD8.toInt()
        wheel(cv, p, s.rwx * u, -s.wr * u, s.wr * u, dist / (s.wr * u), rim, 10)
        wheel(cv, p, s.fwx * u, -s.wr * u, s.wr * u, dist / (s.wr * u), rim, 10)
        p.style = Paint.Style.FILL
        p.color = OPAQUE // l'alpha del paint moltiplica lo shader
        p.shader = LinearGradient(
            0f, s.topY * u, 0f, (s.topY + 0.13f) * u,
            lerpC(0xB7CFE8, 0x2B3552, nt), lerpC(0x5A708F, 0x10162A, nt), Shader.TileMode.CLAMP
        )
        polyArr(cv, p, path, u, s.glass)
        p.shader = null
        detailsCoupe(cv, p, path, u, body, lt)
        lights(cv, p, path, u, lt, s.headX, s.headY, s.tailX, s.tailY, dist)
    }

    private fun detailsCoupe(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, lt: Float) {
        stroke(p, 0.004f * u, withA(0xFFFFFF, 0.30f))
        line(cv, p, u, -0.42f, -0.16f, 0.40f, -0.118f)
        stroke(p, 0.003f * u, withA(0x000000, 0.5f))
        line(cv, p, u, -0.02f, -0.15f, -0.04f, -0.07f)
        line(cv, p, u, 0.14f, -0.14f, 0.12f, -0.075f)
        fill(p, 0xFF0B0B10.toInt())
        poly(cv, p, path, u, -0.17f, -0.115f, -0.09f, -0.13f, -0.07f, -0.105f, -0.15f, -0.088f)
        p.color = shade(body, 0.7f)
        poly(cv, p, path, u, 0.085f, -0.165f, 0.12f, -0.172f, 0.125f, -0.160f, 0.10f, -0.157f)
        poly(cv, p, path, u, -0.50f, -0.115f, -0.525f, -0.128f, -0.46f, -0.135f, -0.46f, -0.12f)
        p.color = lerpC(0xDDE8F5, 0xFFFFFF, lt)
        cv.drawCircle(0.44f * u, -0.10f * u, 0.022f * u, p)
        p.color = lerpC(0xB02840, 0xFF4A70, lt)
        cv.drawRect(-0.505f * u, -0.115f * u, -0.47f * u, -0.095f * u, p)
    }

    // ---------- hypercar (Lamborghini Revuelto style) ----------

    private val HY_BODY = floatArrayOf(
        -0.490f, -0.085f, -0.500f, -0.120f, -0.496f, -0.155f, -0.470f, -0.176f,
        -0.400f, -0.190f, -0.300f, -0.198f, -0.190f, -0.205f, -0.060f, -0.212f,
        0.060f, -0.215f, 0.170f, -0.200f, 0.260f, -0.168f, 0.330f, -0.150f,
        0.390f, -0.145f, 0.450f, -0.128f, 0.490f, -0.108f, 0.505f, -0.082f,
        0.508f, -0.045f, 0.505f, -0.030f, 0.200f, -0.035f, -0.220f, -0.035f,
        -0.480f, -0.040f
    )
    private val HY_GLASS = floatArrayOf(
        -0.130f, -0.196f, -0.085f, -0.205f, 0.030f, -0.210f, 0.150f, -0.192f,
        0.230f, -0.162f, 0.110f, -0.158f, -0.040f, -0.170f, -0.120f, -0.175f
    )
    private val HY_INTAKE = floatArrayOf(
        -0.180f, -0.196f, -0.080f, -0.180f, -0.010f, -0.100f,
        -0.060f, -0.035f, -0.170f, -0.060f, -0.200f, -0.130f
    )

    /** Percorso con angoli arrotondati (curve quadratiche sui punti medi). */
    private fun smooth(path: Path, u: Float, a: FloatArray) {
        val n = a.size / 2
        fun px(i: Int) = a[(i % n) * 2] * u
        fun py(i: Int) = a[(i % n) * 2 + 1] * u
        path.reset()
        path.moveTo((px(n - 1) + px(0)) * 0.5f, (py(n - 1) + py(0)) * 0.5f)
        for (i in 0 until n) {
            path.quadTo(px(i), py(i), (px(i) + px(i + 1)) * 0.5f, (py(i) + py(i + 1)) * 0.5f)
        }
        path.close()
    }

    private fun hyper(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, nt: Float, lt: Float, dist: Float) {
        val wr = 0.080f
        val rwx = -0.300f
        val fwx = 0.310f
        // ombra e sottoscocca
        fill(p, withA(0x000000, 0.45f))
        rf.set(-0.54f * u, -0.016f * u, 0.54f * u, 0.026f * u)
        cv.drawOval(rf, p)
        fill(p, 0xFF08080D.toInt())
        rf.set(-0.47f * u, -0.055f * u, 0.47f * u, -0.010f * u)
        cv.drawRect(rf, p)
        // carrozzeria con gradiente verticale
        smooth(path, u, HY_BODY)
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = LinearGradient(
            0f, -0.215f * u, 0f, -0.035f * u,
            lerpC(body, 0xFFFFFF, 0.22f), shade(body, 0.55f), Shader.TileMode.CLAMP
        )
        cv.drawPath(path, p)
        p.shader = null
        // tutto il resto è ritagliato dentro la sagoma
        cv.save()
        cv.clipPath(path)
        // fiancata inferiore più scura
        fill(p, withA(0x000000, 0.30f))
        rf.set(-0.52f * u, -0.080f * u, 0.52f * u, -0.028f * u)
        cv.drawRect(rf, p)
        // passaruota
        fill(p, 0xFF08080D.toInt())
        cv.drawCircle(rwx * u, -wr * u, wr * 1.18f * u, p)
        cv.drawCircle(fwx * u, -wr * u, wr * 1.12f * u, p)
        // presa d'aria laterale grande (carbonio)
        polyArr(cv, p, path, u, HY_INTAKE)
        fill(p, withA(lerpC(body, 0xFFFFFF, 0.5f), 0.45f))
        poly(cv, p, path, u, -0.180f, -0.196f, -0.080f, -0.180f, -0.082f, -0.186f, -0.178f, -0.202f)
        fill(p, lerpC(0x1A1A22, 0x08080C, nt))
        poly(cv, p, path, u, -0.160f, -0.160f, -0.100f, -0.150f, -0.060f, -0.080f, -0.130f, -0.070f)
        // linee di carattere
        stroke(p, 0.004f * u, withA(0xFFFFFF, 0.34f))
        line(cv, p, u, -0.40f, -0.190f, -0.20f, -0.205f)
        line(cv, p, u, -0.20f, -0.208f, 0.05f, -0.215f)
        stroke(p, 0.003f * u, withA(0xFFFFFF, 0.20f))
        line(cv, p, u, 0.20f, -0.105f, 0.04f, -0.105f)
        line(cv, p, u, 0.04f, -0.105f, -0.04f, -0.114f)
        stroke(p, 0.003f * u, withA(0x000000, 0.45f))
        line(cv, p, u, 0.06f, -0.165f, 0.035f, -0.055f)
        // minigonna
        fill(p, 0xFF0B0B10.toInt())
        poly(cv, p, path, u, -0.18f, -0.050f, 0.18f, -0.050f, 0.18f, -0.035f, -0.18f, -0.035f)
        // diffusore e splitter
        poly(cv, p, path, u, -0.500f, -0.095f, -0.420f, -0.070f, -0.420f, -0.030f, -0.500f, -0.030f)
        poly(cv, p, path, u, 0.440f, -0.065f, 0.510f, -0.065f, 0.510f, -0.030f, 0.380f, -0.030f)
        fill(p, withA(0xFFFFFF, 0.30f))
        poly(cv, p, path, u, 0.380f, -0.040f, 0.510f, -0.040f, 0.510f, -0.036f, 0.380f, -0.036f)
        cv.restore()
        // vetri
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = LinearGradient(
            0f, -0.210f * u, 0f, -0.158f * u,
            lerpC(0x5A6078, 0x1E2236, nt), lerpC(0x232638, 0x0B0D18, nt), Shader.TileMode.CLAMP
        )
        polyArr(cv, p, path, u, HY_GLASS)
        p.shader = null
        stroke(p, 0.003f * u, withA(0xFFFFFF, 0.28f))
        line(cv, p, u, -0.085f, -0.205f, 0.030f, -0.210f)
        // specchietto
        fill(p, 0xFF0B0B10.toInt())
        poly(cv, p, path, u, 0.150f, -0.170f, 0.185f, -0.172f, 0.195f, -0.158f, 0.160f, -0.154f)
        // ruote nere a 10 razze, pinza grigia (carbonio)
        val rim = 0xFF1A1A22.toInt()
        wheel(cv, p, rwx * u, -wr * u, wr * u, dist / (wr * u), rim, 10)
        wheel(cv, p, fwx * u, -wr * u, wr * u, dist / (wr * u), rim, 10)
        // faro a LED a forma di Y (doppio tratto)
        stroke(p, 0.005f * u, lerpC(0xDDE8F5, 0xFFFFFF, lt))
        line(cv, p, u, 0.390f, -0.125f, 0.440f, -0.100f)
        line(cv, p, u, 0.440f, -0.100f, 0.470f, -0.085f)
        line(cv, p, u, 0.440f, -0.100f, 0.455f, -0.120f)
        // fanale posteriore sottile a Y
        stroke(p, 0.008f * u, lerpC(0xB02840, 0xFF4A70, lt))
        line(cv, p, u, -0.490f, -0.160f, -0.440f, -0.168f)
        p.style = Paint.Style.FILL
        lights(cv, p, path, u, lt, 0.485f, -0.085f, -0.495f, -0.160f, dist)
    }

    // ---------- moto ----------

    private fun superbike(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, lt: Float, dist: Float) {
        val rr = 0.16f
        val wx = 0.36f
        fill(p, withA(0x000000, 0.42f))
        rf.set(-0.55f * u, -0.014f * u, 0.55f * u, 0.024f * u)
        cv.drawOval(rf, p)
        wheel(cv, p, -wx * u, -rr * u, rr * u, dist / (rr * u), 0xFFC9CDD8.toInt(), 10)
        wheel(cv, p, wx * u, -rr * u, rr * u, dist / (rr * u), 0xFFC9CDD8.toInt(), 10)
        p.style = Paint.Style.FILL
        p.color = OPAQUE // l'alpha del paint moltiplica lo shader
        p.shader = LinearGradient(0f, -0.38f * u, 0f, -0.15f * u, lerpC(body, 0xFFFFFF, 0.2f), shade(body, 0.7f), Shader.TileMode.CLAMP)
        polyArr(cv, p, path, u, floatArrayOf(-0.30f, -0.18f, -0.20f, -0.36f, 0.10f, -0.38f, 0.30f, -0.22f, 0.18f, -0.15f, -0.10f, -0.15f))
        polyArr(cv, p, path, u, floatArrayOf(-0.46f, -0.30f, -0.20f, -0.36f, -0.28f, -0.22f))
        p.shader = null
        stroke(p, 0.035f * u, 0xFF2A2D38.toInt())
        line(cv, p, u, 0.26f, -0.26f, 0.35f, -rr)
        stroke(p, 0.03f * u, 0xFF9AA0AC.toInt())
        line(cv, p, u, -0.38f, -0.20f, -0.16f, -0.12f)
        stroke(p, 0.09f * u, 0xFF202530.toInt())
        line(cv, p, u, -0.06f, -0.37f, 0.06f, -0.58f)
        p.strokeWidth = 0.045f * u
        line(cv, p, u, 0.05f, -0.54f, 0.25f, -0.40f)
        line(cv, p, u, -0.08f, -0.36f, 0.08f, -0.22f)
        fill(p, 0xFFF2F2F2.toInt())
        cv.drawCircle(0.10f * u, -0.66f * u, 0.055f * u, p)
        p.color = 0xFF1B2236.toInt()
        cv.drawCircle(0.125f * u, -0.665f * u, 0.028f * u, p)
        p.color = lerpC(0xFFF3C0, 0xFFFFFF, lt)
        cv.drawCircle(0.30f * u, -0.30f * u, 0.03f * u, p)
        lights(cv, p, path, u, lt, 0.32f, -0.30f, -0.46f, -0.30f, dist)
    }

    // ---------- utilitaria (Lancia Ypsilon 2017) ----------

    private fun hatch(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, nt: Float, lt: Float, dist: Float) {
        val wr = 0.090f
        val rwx = -0.295f
        val fwx = 0.315f
        val dark = 0xFF15151B.toInt()

        // ombra a terra
        fill(p, withA(0x000000, 0.42f))
        rf.set(-0.51f * u, -0.018f * u, 0.51f * u, 0.028f * u)
        cv.drawOval(rf, p)

        // sottoscocca
        fill(p, 0xFF0B0B10.toInt())
        rf.set(-0.44f * u, -0.10f * u, 0.44f * u, -0.03f * u)
        cv.drawRect(rf, p)

        // paraurti anteriori/posteriori arrotondati
        fill(p, dark)
        rrect(cv, p, u, -0.500f, -0.130f, -0.450f, -0.088f, 0.015f)
        rrect(cv, p, u, 0.450f, -0.130f, 0.500f, -0.088f, 0.015f)

        // carrozzeria principale: profilo Ypsilon, frontale corto e arrotondato,
        // padiglione che scende verso il posteriore, effetto coupé
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = LinearGradient(
            0f, -0.38f * u, 0f, -0.10f * u,
            lerpC(body, 0xFFFFFF, 0.15f), shade(body, 0.60f), Shader.TileMode.CLAMP
        )
        poly(cv, p, path, u,
            -0.490f, -0.115f, -0.488f, -0.245f, -0.470f, -0.330f,
            -0.420f, -0.375f, -0.280f, -0.395f, -0.050f, -0.402f,
            0.120f, -0.398f, 0.280f, -0.380f, 0.380f, -0.310f,
            0.450f, -0.235f, 0.485f, -0.160f, 0.495f, -0.115f,
            0.460f, -0.095f, 0.200f, -0.095f, -0.200f, -0.095f,
            -0.460f, -0.095f
        )
        p.shader = null

        // vetri: parabrezza ampio (montante A molto inclinato), finestrino laterale unico
        // e lunotto posteriore che suggerisce il montante C nascosto
        p.color = OPAQUE
        p.shader = LinearGradient(
            0f, -0.400f * u, 0f, -0.260f * u,
            lerpC(0x6A7A9E, 0x2A3040, nt), lerpC(0x3B4A70, 0x181C2A, nt), Shader.TileMode.CLAMP
        )
        // parabrezza + finestrino anteriore (superficie continua)
        poly(cv, p, path, u,
            -0.460f, -0.340f, -0.410f, -0.378f, -0.260f, -0.393f,
            -0.050f, -0.398f, 0.120f, -0.394f, 0.150f, -0.275f,
            -0.240f, -0.275f, -0.430f, -0.275f
        )
        // finestrino posteriore piccolo (effetto coupé, maniglia nascosta nel montante C)
        poly(cv, p, path, u,
            0.170f, -0.392f, 0.300f, -0.375f, 0.370f, -0.310f,
            0.400f, -0.275f, 0.170f, -0.275f
        )
        p.shader = null

        // montante B nero (sottile)
        fill(p, 0xFF0F0D16.toInt())
        rf.set(0.135f * u, -0.396f * u, 0.155f * u, -0.275f * u)
        cv.drawRect(rf, p)

        // cornice del montante C / maniglia posteriore nascosta (tratto scuro verticale)
        fill(p, 0xFF0F0D16.toInt())
        poly(cv, p, path, u,
            0.350f, -0.370f, 0.385f, -0.330f, 0.395f, -0.275f,
            0.360f, -0.275f, 0.350f, -0.330f
        )

        // linea di cintura morbida e curva (tipica Ypsilon)
        stroke(p, 0.004f * u, withA(0xFFFFFF, 0.18f))
        line(cv, p, u, -0.470f, -0.275f, 0.440f, -0.275f)

        // portiere e maniglie (solo anteriore visibile, la posteriore è nascosta)
        stroke(p, 0.003f * u, withA(0x000000, 0.45f))
        line(cv, p, u, 0.145f, -0.275f, 0.145f, -0.100f)
        fill(p, withA(lerpC(body, 0xFFFFFF, 0.45f), 0.55f))
        rrect(cv, p, u, -0.160f, -0.235f, -0.125f, -0.224f, 0.004f)

        // specchietto
        fill(p, dark)
        rrect(cv, p, u, 0.100f, -0.298f, 0.135f, -0.258f, 0.014f)

        // passaruota arrotondati
        fill(p, dark)
        val fl = wr * 1.32f
        for (wxp in floatArrayOf(rwx, fwx)) {
            rf.set((wxp - fl) * u, (-wr - fl) * u, (wxp + fl) * u, (-wr + fl) * u)
            cv.drawArc(rf, 180f, 180f, true, p)
            rf.set((wxp - fl) * u, -wr * u, (wxp + fl) * u, -0.058f * u)
            cv.drawRect(rf, p)
        }

        // ruote: cerchi a razze sottili, tonalità scura
        val rim = 0xFF2E2E34.toInt()
        wheel(cv, p, rwx * u, -wr * u, wr * u, dist / (wr * u), rim, 12)
        wheel(cv, p, fwx * u, -wr * u, wr * u, dist / (wr * u), rim, 12)

        // faro anteriore: forma arrotondata e allungata verso il parafango (tipico restyling 2017)
        fill(p, 0xFF0F0D16.toInt())
        poly(cv, p, path, u,
            0.405f, -0.235f, 0.480f, -0.215f, 0.495f, -0.150f,
            0.435f, -0.148f
        )
        fill(p, lerpC(0xDCE4EE, 0xFFFFFF, lt))
        poly(cv, p, path, u,
            0.415f, -0.228f, 0.476f, -0.210f, 0.488f, -0.158f,
            0.432f, -0.158f
        )

        // fanale posteriore: sviluppo verticale ai lati del portellone (segno distintivo Ypsilon)
        fill(p, 0xFF0F0D16.toInt())
        poly(cv, p, path, u,
            -0.488f, -0.270f, -0.440f, -0.250f, -0.430f, -0.140f,
            -0.475f, -0.140f
        )
        fill(p, lerpC(0xB02840, 0xFF4A70, lt))
        poly(cv, p, path, u,
            -0.480f, -0.260f, -0.444f, -0.244f, -0.436f, -0.150f,
            -0.468f, -0.150f
        )
        fill(p, withA(0xFFFFFF, 0.25f * lt))
        poly(cv, p, path, u,
            -0.470f, -0.250f, -0.452f, -0.238f, -0.448f, -0.180f,
            -0.462f, -0.180f
        )

        // freccia laterale
        fill(p, lerpC(0xC98A1A, 0xFFB22E, lt))
        rrect(cv, p, u, 0.380f, -0.165f, 0.408f, -0.155f, 0.002f)

        lights(cv, p, path, u, lt, 0.485f, -0.185f, -0.485f, -0.195f, dist)
    }
}
