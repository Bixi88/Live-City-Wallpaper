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
    // Aggiunto colore arancio per la Ypsilon (indice 4)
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
            4 -> hatch(cv, p, path, u, body, nt, lt, dist)
            else -> suv(cv, p, path, u, body, nt, lt, dist) // fallback sicuro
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

    private fun lights(
        cv: Canvas, p: Paint, path: Path, u: Float, lt: Float,
        fx: Float, fy: Float, rx: Float, ry: Float, dist: Float
    ) {
        if (lt <= 0.02f) return
        val cream = 0xFFF1C0
        val red = 0xFF4A70
        p.style = Paint.Style.FILL
        p.xfermode = Gfx.ADD
        cv.save()
        cv.translate((fx + 0.40f) * u, -0.07f * u)
        cv.scale(1f, 0.24f)
        p.color = OPAQUE
        p.shader = RadialGradient(0f, 0f, 0.42f * u, withA(cream, 0.26f * lt), withA(cream, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, 0.42f * u, p)
        cv.restore()
        p.color = OPAQUE
        p.shader = LinearGradient(
            fx * u, 0f, (fx + 0.95f) * u, 0f,
            withA(cream, 0.24f * lt), withA(cream, 0f), Shader.TileMode.CLAMP
        )
        path.reset()
        path.moveTo(fx * u, (fy - 0.02f) * u)
        path.lineTo((fx + 0.95f) * u, (fy - 0.06f) * u)
        path.lineTo((fx + 0.95f) * u, -0.015f * u)
        path.lineTo(fx * u, (fy + 0.025f) * u)
        path.close()
        cv.drawPath(path, p)
        p.shader = null
        p.color = withA(cream, 0.12f * lt)
        for (i in 0 until 6) {
            val ph = fmod(i * 0.173f - dist / u * 1.4f, 1f)
            val bx = fx + 0.12f + ph * 0.95f
            val bw = 0.07f + 0.04f * (i % 3)
            val by = -0.13f + i * 0.02f
            cv.drawRect(bx * u, by * u, (bx + bw) * u, (by + 0.006f) * u, p)
        }
        p.color = OPAQUE
        p.shader = RadialGradient(
            fx * u, fy * u, 0.10f * u, withA(0xFFFFFF, 0.45f * lt), withA(cream, 0f), Shader.TileMode.CLAMP
        )
        cv.drawCircle(fx * u, fy * u, 0.10f * u, p)
        p.color = OPAQUE
        p.shader = RadialGradient(
            rx * u, ry * u, 0.10f * u, withA(red, 0.50f * lt), withA(red, 0f), Shader.TileMode.CLAMP
        )
        cv.drawCircle(rx * u, ry * u, 0.10f * u, p)
        cv.save()
        cv.translate((rx - 0.20f) * u, -0.07f * u)
        cv.scale(1f, 0.26f)
        p.color = OPAQUE
        p.shader = RadialGradient(0f, 0f, 0.36f * u, withA(red, 0.22f * lt), withA(red, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, 0.36f * u, p)
        cv.restore()
        p.shader = null
        p.color = withA(0xFF6A80, 0.10f * lt)
        for (i in 0 until 5) {
            val ph = fmod(i * 0.21f - dist / u * 1.2f, 1f)
            val bx = rx - 0.08f - ph * 0.55f
            val by = -0.12f + i * 0.022f
            cv.drawRect(bx * u, by * u, (bx + 0.09f) * u, (by + 0.006f) * u, p)
        }
        p.xfermode = null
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
    private fun wheel2(cv: Canvas, p: Paint, x: Float, y: Float, r: Float, ang: Float, rim: Int, spokes: Int) {
        fill(p, 0xFF101016.toInt())
        cv.drawCircle(x, y, r, p)
        p.color = 0xFF17171E.toInt()
        cv.drawCircle(x, y, r * 0.80f, p)
        stroke(p, r * 0.13f, 0xFFD2452F.toInt())
        p.strokeCap = Paint.Cap.BUTT
        rf.set(x - r * 0.56f, y - r * 0.56f, x + r * 0.56f, y + r * 0.56f)
        cv.drawArc(rf, -78f, 62f, false, p)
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

    /** Alone fari: da disegnare PRIMA della carrozzeria, così non copre i dettagli. */
    private fun glow(
        cv: Canvas, p: Paint, path: Path, u: Float, lt: Float,
        fx: Float, fy: Float, rx: Float, ry: Float, dist: Float
    ) {
        if (lt <= 0.02f) return
        val cream = 0xFFF1C0
        val red = 0xFF4A70
        p.style = Paint.Style.FILL
        p.xfermode = Gfx.ADD
        cv.save()
        cv.translate((fx + 0.40f) * u, -0.07f * u)
        cv.scale(1f, 0.24f)
        p.color = OPAQUE
        p.shader = RadialGradient(0f, 0f, 0.42f * u, withA(cream, 0.26f * lt), withA(cream, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, 0.42f * u, p)
        cv.restore()
        p.color = OPAQUE
        p.shader = LinearGradient(
            fx * u, 0f, (fx + 0.95f) * u, 0f,
            withA(cream, 0.24f * lt), withA(cream, 0f), Shader.TileMode.CLAMP
        )
        path.reset()
        path.moveTo(fx * u, (fy - 0.02f) * u)
        path.lineTo((fx + 0.95f) * u, (fy - 0.06f) * u)
        path.lineTo((fx + 0.95f) * u, -0.015f * u)
        path.lineTo(fx * u, (fy + 0.025f) * u)
        path.close()
        cv.drawPath(path, p)
        p.shader = null
        p.color = withA(cream, 0.12f * lt)
        for (i in 0 until 6) {
            val ph = fmod(i * 0.173f - dist / u * 1.4f, 1f)
            val bx = fx + 0.10f + ph * 0.80f
            val bw = 0.07f + 0.03f * (i % 3)
            val by = -0.13f + i * 0.02f
            cv.drawRect(bx * u, by * u, (bx + bw) * u, (by + 0.006f) * u, p)
        }
        cv.save()
        cv.translate((rx - 0.20f) * u, -0.07f * u)
        cv.scale(1f, 0.26f)
        p.color = OPAQUE
        p.shader = RadialGradient(0f, 0f, 0.36f * u, withA(red, 0.22f * lt), withA(red, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(0f, 0f, 0.36f * u, p)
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

    /** Piccolo bagliore sulle lampade: da disegnare DOPO la carrozzeria. */
    private fun bloom(cv: Canvas, p: Paint, u: Float, lt: Float, fx: Float, fy: Float, rx: Float, ry: Float) {
        if (lt <= 0.02f) return
        val cream = 0xFFF1C0
        val red = 0xFF4A70
        p.style = Paint.Style.FILL
        p.xfermode = Gfx.ADD
        p.color = OPAQUE
        p.shader = RadialGradient(fx * u, fy * u, 0.075f * u, withA(0xFFFFFF, 0.55f * lt), withA(cream, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(fx * u, fy * u, 0.075f * u, p)
        p.shader = RadialGradient(rx * u, ry * u, 0.07f * u, withA(red, 0.60f * lt), withA(red, 0f), Shader.TileMode.CLAMP)
        cv.drawCircle(rx * u, ry * u, 0.07f * u, p)
        p.shader = null
        p.xfermode = null
    }

    // ---------- SUV ----------

    private fun suv(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, nt: Float, lt: Float, dist: Float) {
        val wr = 0.095f
        val rwx = -0.31f
        val fwx = 0.304f
        val dark = 0xFF15151B.toInt()
        fill(p, withA(0x000000, 0.45f))
        rf.set(-0.52f * u, -0.02f * u, 0.52f * u, 0.03f * u)
        cv.drawOval(rf, p)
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
        p.color = OPAQUE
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
        p.color = OPAQUE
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

    // ---------- supercar (sagoma e ombre dal tracciato SVG, specchiata verso destra) ----------

    private val HY_SIL = floatArrayOf(
        0.5000f, -0.0968f, 0.4989f, -0.1010f, 0.4974f, -0.1051f, 0.4957f, -0.1090f,
        0.4936f, -0.1128f, 0.4913f, -0.1164f, 0.4888f, -0.1199f, 0.4861f, -0.1232f,
        0.4833f, -0.1265f, 0.4803f, -0.1296f, 0.4772f, -0.1327f, 0.4740f, -0.1356f,
        0.4708f, -0.1386f, 0.4675f, -0.1414f, 0.4642f, -0.1442f, 0.4609f, -0.1469f,
        0.4575f, -0.1495f, 0.4540f, -0.1521f, 0.4505f, -0.1546f, 0.4470f, -0.1570f,
        0.4434f, -0.1593f, 0.4397f, -0.1616f, 0.4361f, -0.1638f, 0.4323f, -0.1660f,
        0.4286f, -0.1682f, 0.4249f, -0.1703f, 0.4211f, -0.1724f, 0.4173f, -0.1745f,
        0.4135f, -0.1766f, 0.4097f, -0.1786f, 0.4058f, -0.1805f, 0.4019f, -0.1822f,
        0.3979f, -0.1838f, 0.3939f, -0.1853f, 0.3898f, -0.1865f, 0.3856f, -0.1877f,
        0.3814f, -0.1887f, 0.3772f, -0.1897f, 0.3730f, -0.1906f, 0.3688f, -0.1915f,
        0.3645f, -0.1923f, 0.3603f, -0.1933f, 0.3561f, -0.1942f, 0.3519f, -0.1952f,
        0.3477f, -0.1962f, 0.3435f, -0.1972f, 0.3393f, -0.1981f, 0.3351f, -0.1991f,
        0.3309f, -0.2000f, 0.3267f, -0.2008f, 0.3224f, -0.2015f, 0.3182f, -0.2022f,
        0.3139f, -0.2027f, 0.3096f, -0.2032f, 0.3053f, -0.2035f, 0.3010f, -0.2037f,
        0.2967f, -0.2039f, 0.2924f, -0.2039f, 0.2881f, -0.2037f, 0.2837f, -0.2035f,
        0.2794f, -0.2032f, 0.2751f, -0.2027f, 0.2708f, -0.2021f, 0.2665f, -0.2015f,
        0.2622f, -0.2008f, 0.2580f, -0.2000f, 0.2537f, -0.1993f, 0.2494f, -0.1987f,
        0.2452f, -0.1981f, 0.2409f, -0.1977f, 0.2366f, -0.1974f, 0.2324f, -0.1973f,
        0.2282f, -0.1974f, 0.2239f, -0.1977f, 0.2197f, -0.1982f, 0.2154f, -0.1989f,
        0.2112f, -0.1997f, 0.2070f, -0.2006f, 0.2028f, -0.2016f, 0.1985f, -0.2026f,
        0.1943f, -0.2037f, 0.1901f, -0.2049f, 0.1859f, -0.2060f, 0.1817f, -0.2071f,
        0.1775f, -0.2082f, 0.1733f, -0.2092f, 0.1691f, -0.2102f, 0.1649f, -0.2112f,
        0.1607f, -0.2122f, 0.1565f, -0.2132f, 0.1523f, -0.2142f, 0.1482f, -0.2153f,
        0.1440f, -0.2164f, 0.1399f, -0.2175f, 0.1357f, -0.2187f, 0.1316f, -0.2198f,
        0.1274f, -0.2209f, 0.1232f, -0.2220f, 0.1190f, -0.2230f, 0.1148f, -0.2240f,
        0.1106f, -0.2248f, 0.1064f, -0.2256f, 0.1021f, -0.2263f, 0.0979f, -0.2269f,
        0.0936f, -0.2275f, 0.0893f, -0.2280f, 0.0850f, -0.2285f, 0.0807f, -0.2289f,
        0.0764f, -0.2292f, 0.0721f, -0.2296f, 0.0678f, -0.2299f, 0.0635f, -0.2301f,
        0.0592f, -0.2304f, 0.0549f, -0.2306f, 0.0506f, -0.2308f, 0.0463f, -0.2309f,
        0.0420f, -0.2311f, 0.0377f, -0.2312f, 0.0334f, -0.2314f, 0.0291f, -0.2315f,
        0.0248f, -0.2316f, 0.0205f, -0.2318f, 0.0162f, -0.2319f, 0.0119f, -0.2320f,
        0.0076f, -0.2321f, 0.0032f, -0.2323f, -0.0011f, -0.2324f, -0.0054f, -0.2325f,
        -0.0097f, -0.2326f, -0.0140f, -0.2326f, -0.0183f, -0.2327f, -0.0227f, -0.2327f,
        -0.0270f, -0.2327f, -0.0313f, -0.2327f, -0.0356f, -0.2326f, -0.0399f, -0.2325f,
        -0.0442f, -0.2324f, -0.0485f, -0.2322f, -0.0528f, -0.2319f, -0.0571f, -0.2316f,
        -0.0613f, -0.2312f, -0.0656f, -0.2308f, -0.0699f, -0.2303f, -0.0742f, -0.2297f,
        -0.0784f, -0.2291f, -0.0827f, -0.2285f, -0.0869f, -0.2277f, -0.0912f, -0.2270f,
        -0.0954f, -0.2262f, -0.0996f, -0.2253f, -0.1039f, -0.2245f, -0.1081f, -0.2236f,
        -0.1123f, -0.2227f, -0.1165f, -0.2217f, -0.1207f, -0.2208f, -0.1249f, -0.2198f,
        -0.1291f, -0.2189f, -0.1333f, -0.2179f, -0.1375f, -0.2169f, -0.1417f, -0.2159f,
        -0.1459f, -0.2148f, -0.1500f, -0.2137f, -0.1542f, -0.2126f, -0.1584f, -0.2115f,
        -0.1625f, -0.2103f, -0.1666f, -0.2091f, -0.1708f, -0.2079f, -0.1749f, -0.2066f,
        -0.1790f, -0.2053f, -0.1830f, -0.2039f, -0.1871f, -0.2024f, -0.1911f, -0.2009f,
        -0.1952f, -0.1994f, -0.1991f, -0.1977f, -0.2031f, -0.1960f, -0.2070f, -0.1942f,
        -0.2109f, -0.1923f, -0.2147f, -0.1903f, -0.2185f, -0.1882f, -0.2223f, -0.1860f,
        -0.2260f, -0.1838f, -0.2297f, -0.1817f, -0.2335f, -0.1795f, -0.2373f, -0.1775f,
        -0.2412f, -0.1757f, -0.2451f, -0.1741f, -0.2491f, -0.1727f, -0.2532f, -0.1715f,
        -0.2574f, -0.1705f, -0.2616f, -0.1696f, -0.2659f, -0.1688f, -0.2702f, -0.1681f,
        -0.2745f, -0.1675f, -0.2788f, -0.1669f, -0.2831f, -0.1663f, -0.2874f, -0.1656f,
        -0.2917f, -0.1649f, -0.2959f, -0.1642f, -0.3002f, -0.1635f, -0.3044f, -0.1628f,
        -0.3086f, -0.1620f, -0.3128f, -0.1612f, -0.3171f, -0.1605f, -0.3213f, -0.1597f,
        -0.3255f, -0.1588f, -0.3297f, -0.1580f, -0.3340f, -0.1572f, -0.3382f, -0.1563f,
        -0.3424f, -0.1554f, -0.3466f, -0.1545f, -0.3508f, -0.1535f, -0.3550f, -0.1525f,
        -0.3592f, -0.1514f, -0.3634f, -0.1503f, -0.3675f, -0.1491f, -0.3717f, -0.1479f,
        -0.3758f, -0.1465f, -0.3798f, -0.1452f, -0.3839f, -0.1437f, -0.3879f, -0.1421f,
        -0.3919f, -0.1404f, -0.3958f, -0.1386f, -0.3996f, -0.1367f, -0.4034f, -0.1347f,
        -0.4072f, -0.1327f, -0.4109f, -0.1305f, -0.4146f, -0.1283f, -0.4182f, -0.1260f,
        -0.4219f, -0.1237f, -0.4255f, -0.1213f, -0.4292f, -0.1190f, -0.4328f, -0.1166f,
        -0.4365f, -0.1143f, -0.4402f, -0.1120f, -0.4440f, -0.1100f, -0.4478f, -0.1081f,
        -0.4518f, -0.1064f, -0.4559f, -0.1050f, -0.4600f, -0.1039f, -0.4643f, -0.1029f,
        -0.4685f, -0.1019f, -0.4726f, -0.1007f, -0.4767f, -0.0992f, -0.4805f, -0.0973f,
        -0.4841f, -0.0948f, -0.4873f, -0.0919f, -0.4901f, -0.0885f, -0.4925f, -0.0848f,
        -0.4942f, -0.0808f, -0.4954f, -0.0766f, -0.4958f, -0.0722f, -0.4954f, -0.0680f,
        -0.4943f, -0.0638f, -0.4930f, -0.0596f, -0.4917f, -0.0555f, -0.4908f, -0.0514f,
        -0.4906f, -0.0474f, -0.4915f, -0.0433f, -0.4938f, -0.0392f, -0.4978f, -0.0351f,
        -0.4762f, -0.0286f, -0.4384f, -0.0211f, -0.3897f, -0.0189f, -0.0114f, -0.0189f,
        0.3508f, -0.0189f, 0.3832f, -0.0200f, 0.4211f, -0.0308f, 0.4589f, -0.0449f,
        0.4778f, -0.0622f, 0.4914f, -0.0811f
    )

    private val HY_SHADE = arrayOf(
        floatArrayOf(
            -0.4892f, -0.0859f, -0.4789f, -0.0951f, -0.4730f, -0.0870f, -0.4562f, -0.0822f,
            -0.4481f, -0.0773f, -0.4314f, -0.0627f, -0.4211f, -0.0568f, -0.4076f, -0.0243f,
            -0.4492f, -0.0265f, -0.4503f, -0.0276f, -0.4368f, -0.0308f, -0.4438f, -0.0324f,
            -0.4465f, -0.0351f, -0.4622f, -0.0286f, -0.4697f, -0.0292f, -0.4714f, -0.0335f,
            -0.4795f, -0.0400f, -0.4654f, -0.0411f, -0.4632f, -0.0432f, -0.4816f, -0.0600f,
            -0.4843f, -0.0692f, -0.4919f, -0.0805f
        ),
        floatArrayOf(
            0.4784f, -0.1286f, 0.4924f, -0.1119f, 0.4973f, -0.0978f, 0.4751f, -0.0659f,
            0.4654f, -0.0568f, 0.4519f, -0.0503f, 0.3935f, -0.0341f, 0.4038f, -0.0714f,
            0.4022f, -0.1016f, 0.4341f, -0.1119f, 0.4443f, -0.1259f, 0.4443f, -0.1314f,
            0.4557f, -0.1405f, 0.4622f, -0.1395f
        ),
        floatArrayOf(
            0.4308f, -0.1486f, 0.4043f, -0.1259f, 0.4070f, -0.1146f, 0.4119f, -0.1119f,
            0.4335f, -0.1232f, 0.4103f, -0.1092f, 0.4005f, -0.1076f, 0.3908f, -0.1341f,
            0.3978f, -0.1395f
        ),
        floatArrayOf(
            -0.2119f, -0.1681f, -0.1481f, -0.1605f, -0.1405f, -0.1514f, -0.1416f, -0.1459f,
            -0.1443f, -0.1432f, -0.1611f, -0.1438f, -0.1978f, -0.1519f, -0.1984f, -0.1541f,
            -0.1957f, -0.1562f, -0.1908f, -0.1551f, -0.1903f, -0.1589f
        ),
        floatArrayOf(
            0.2373f, -0.1849f, 0.2703f, -0.1941f, 0.3173f, -0.1978f, 0.3200f, -0.1930f,
            0.3849f, -0.1838f, 0.3995f, -0.1805f, 0.4043f, -0.1773f, 0.3778f, -0.1746f,
            0.3665f, -0.1649f, 0.3632f, -0.1649f, 0.3222f, -0.1789f, 0.2870f, -0.1795f
        ),
        floatArrayOf(
            0.2243f, -0.1951f, 0.0886f, -0.1546f, 0.0876f, -0.1503f, 0.1065f, -0.1319f,
            0.1211f, -0.1211f, 0.1411f, -0.1108f, 0.1827f, -0.0962f, 0.1870f, -0.0924f,
            0.1557f, -0.0903f, 0.1216f, -0.0714f, 0.0854f, -0.0622f, 0.0789f, -0.0627f,
            0.0827f, -0.0681f, 0.0811f, -0.0719f, 0.0903f, -0.0757f, 0.0919f, -0.0800f,
            0.0768f, -0.0968f, 0.0849f, -0.0859f, 0.0854f, -0.0811f, 0.0665f, -0.0795f,
            0.0600f, -0.0768f, 0.0303f, -0.0762f, -0.1470f, -0.0589f, -0.1870f, -0.1059f,
            -0.1730f, -0.1022f, -0.1578f, -0.1016f, -0.1081f, -0.1081f, -0.0124f, -0.1303f,
            0.0184f, -0.1405f, 0.0178f, -0.1422f, -0.1476f, -0.1211f, -0.1854f, -0.1146f,
            -0.1903f, -0.1108f, -0.1984f, -0.1168f, -0.2027f, -0.1173f, -0.2157f, -0.1086f,
            -0.2070f, -0.0832f, -0.1951f, -0.0649f, -0.1805f, -0.0616f, -0.1654f, -0.0686f,
            -0.1335f, -0.0427f, 0.0378f, -0.0519f, 0.0454f, -0.0535f, 0.0503f, -0.0584f,
            0.0530f, -0.0546f, 0.0670f, -0.0551f, 0.1227f, -0.0659f, 0.2054f, -0.0859f,
            0.2049f, -0.0692f, 0.1686f, -0.0611f, 0.1638f, -0.0584f, 0.1686f, -0.0568f,
            0.2076f, -0.0595f, 0.2157f, -0.0373f, 0.2249f, -0.0227f, 0.2238f, -0.0205f,
            -0.2303f, -0.0205f, -0.2308f, -0.0227f, -0.2238f, -0.0319f, -0.2232f, -0.0362f,
            -0.2357f, -0.0216f, -0.2449f, -0.0211f, -0.2324f, -0.0449f, -0.2259f, -0.0714f,
            -0.2276f, -0.1011f, -0.2400f, -0.1341f, -0.2254f, -0.1254f, -0.2227f, -0.1205f,
            -0.2168f, -0.1200f, 0.0151f, -0.1443f, 0.0573f, -0.1541f, 0.1568f, -0.1832f,
            0.1589f, -0.1854f, 0.1465f, -0.1903f, 0.1670f, -0.2005f, 0.1865f, -0.1930f,
            0.1822f, -0.1989f
        ),
        floatArrayOf(
            -0.1605f, -0.0438f, -0.1822f, -0.0459f, -0.1919f, -0.0454f, -0.1984f, -0.0427f,
            -0.1768f, -0.0411f
        )
    )

    private val HY_GLASS = floatArrayOf(
        0.1778f, -0.2076f, 0.1157f, -0.2232f, 0.0697f, -0.2292f, 0.0157f, -0.2314f,
        -0.0654f, -0.2303f, -0.1195f, -0.2205f, -0.1735f, -0.2065f, -0.2168f, -0.1886f,
        -0.2438f, -0.1741f, -0.2222f, -0.1703f, -0.1735f, -0.1649f, -0.1384f, -0.1595f,
        -0.0654f, -0.1676f, 0.0157f, -0.1762f, 0.0968f, -0.1849f, 0.1508f, -0.1919f
    )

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

    private fun hyper(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, nt: Float, lt: Float, dist: Float) {
        val wr = 0.0811f
        val wy = -0.0811f
        val fwx = 0.3049f
        val rwx = -0.3249f
        val dim = 1f - 0.5f * nt
        // alone fari (sotto la carrozzeria)
        glow(cv, p, path, u, lt, 0.49f, -0.115f, -0.49f, -0.100f, dist)
        // ombra + sottoscocca
        fill(p, withA(0x000000, 0.45f))
        rf.set(-0.54f * u, -0.014f * u, 0.54f * u, 0.026f * u)
        cv.drawOval(rf, p)
        fill(p, 0xFF08080D.toInt())
        rf.set(-0.36f * u, -0.040f * u, 0.34f * u, -0.018f * u)
        cv.drawRect(rf, p)
        // carrozzeria
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = LinearGradient(
            0f, -0.25f * u, 0f, -0.03f * u,
            lerpC(body, 0xFFFFFF, 0.28f), shade(body, 0.62f), Shader.TileMode.CLAMP
        )
        polyArr(cv, p, path, u, HY_SIL)
        p.shader = null
        cv.save()
        polyPath(path, u, HY_SIL)
        cv.clipPath(path)
        // ombre (dal tracciato), riempimento even-odd per i buchi
        fill(p, withA(0x000000, 0.50f))
        path.reset()
        path.fillType = Path.FillType.EVEN_ODD
        for (a in HY_SHADE) addPoly(path, u, a)
        cv.drawPath(path, p)
        path.fillType = Path.FillType.WINDING
        // archi ruota
        fill(p, 0xFF08080D.toInt())
        cv.drawCircle(fwx * u, wy * u, wr * 1.20f * u, p)
        cv.drawCircle(rwx * u, wy * u, wr * 1.20f * u, p)
        // pieghe di spalla
        stroke(p, 0.011f * u, withA(lerpC(body, 0xFFFFFF, 0.6f), 0.30f * dim))
        path.reset()
        path.moveTo(-0.435f * u, -0.128f * u)
        path.quadTo(-0.34f * u, -0.190f * u, -0.235f * u, -0.170f * u)
        cv.drawPath(path, p)
        path.reset()
        path.moveTo(0.175f * u, -0.150f * u)
        path.quadTo(0.300f * u, -0.205f * u, 0.440f * u, -0.135f * u)
        cv.drawPath(path, p)
        // linee porta
        stroke(p, 0.0030f * u, withA(0x000000, 0.55f))
        path.reset()
        path.moveTo(0.172f * u, -0.168f * u)
        path.quadTo(0.150f * u, -0.100f * u, 0.150f * u, -0.034f * u)
        cv.drawPath(path, p)
        path.reset()
        path.moveTo(-0.062f * u, -0.160f * u)
        path.quadTo(-0.075f * u, -0.100f * u, -0.082f * u, -0.034f * u)
        cv.drawPath(path, p)
        line(cv, p, u, 0.150f, -0.034f, -0.082f, -0.034f)
        // maniglia
        fill(p, withA(0x000000, 0.55f))
        rrect(cv, p, u, 0.040f, -0.128f, 0.095f, -0.120f, 0.004f)
        fill(p, withA(0xFFFFFF, 0.35f * dim))
        rrect(cv, p, u, 0.042f, -0.1295f, 0.093f, -0.1275f, 0.002f)
        // presa d'aria laterale con pannello blu e pinna
        fill(p, 0xFF0B0B10.toInt())
        poly(cv, p, path, u, -0.072f, -0.152f, -0.205f, -0.170f, -0.222f, -0.112f, -0.160f, -0.056f, -0.080f, -0.060f)
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = LinearGradient(
            0f, -0.14f * u, 0f, -0.07f * u,
            lerpC(0x0E1A55, 0x050820, nt), lerpC(0x080F38, 0x03051A, nt), Shader.TileMode.CLAMP
        )
        poly(cv, p, path, u, -0.090f, -0.130f, -0.188f, -0.145f, -0.200f, -0.112f, -0.150f, -0.072f, -0.092f, -0.076f)
        p.shader = null
        stroke(p, 0.0045f * u, withA(lerpC(body, 0xFFFFFF, 0.45f), 0.7f * dim))
        line(cv, p, u, -0.072f, -0.152f, -0.205f, -0.170f)
        stroke(p, 0.005f * u, withA(lerpC(body, 0xFFFFFF, 0.25f), 0.9f))
        line(cv, p, u, -0.082f, -0.108f, -0.195f, -0.121f)
        // fascia laterale nera con filetto rosso
        fill(p, withA(0x000000, 0.75f))
        poly(cv, p, path, u, -0.215f, -0.046f, 0.215f, -0.040f, 0.215f, -0.020f, -0.215f, -0.020f)
        stroke(p, 0.0025f * u, 0xFFD2452F.toInt())
        line(cv, p, u, -0.20f, -0.0455f, 0.20f, -0.041f)
        // presa frontale a chevron + labbro
        fill(p, 0xFF0B0B10.toInt())
        poly(cv, p, path, u, 0.385f, -0.100f, 0.495f, -0.082f, 0.490f, -0.060f, 0.395f, -0.068f, 0.372f, -0.082f)
        stroke(p, 0.003f * u, withA(0xFFFFFF, 0.30f * dim))
        line(cv, p, u, 0.365f, -0.030f, 0.505f, -0.047f)
        // feritoie cofano motore
        stroke(p, 0.0035f * u, withA(0x000000, 0.45f))
        for (i in 0 until 4) {
            val x0 = -0.440f + i * 0.028f
            line(cv, p, u, x0, -0.128f - i * 0.012f, x0 + 0.016f, -0.124f - i * 0.012f)
        }
        // diffusore posteriore con alette
        fill(p, 0xFF14141A.toInt())
        poly(cv, p, path, u, -0.503f, -0.090f, -0.425f, -0.062f, -0.412f, -0.020f, -0.500f, -0.032f)
        stroke(p, 0.004f * u, 0xFF4A4A54.toInt())
        for (i in 0 until 3) {
            line(cv, p, u, -0.485f + i * 0.027f, -0.075f + i * 0.012f, -0.470f + i * 0.027f, -0.030f)
        }
        // catadiottro
        fill(p, 0xFFD2452F.toInt())
        rrect(cv, p, u, -0.470f, -0.085f, -0.448f, -0.077f, 0.004f)
        cv.restore()
        // contorno
        stroke(p, 0.0035f * u, shade(body, 0.40f))
        polyPath(path, u, HY_SIL)
        cv.drawPath(path, p)
        // vetri
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = LinearGradient(
            0f, -0.245f * u, 0f, -0.165f * u,
            lerpC(0x555A66, 0x1E222E, nt), lerpC(0x24262E, 0x0A0B12, nt), Shader.TileMode.CLAMP
        )
        polyArr(cv, p, path, u, HY_GLASS)
        p.shader = null
        cv.save()
        polyPath(path, u, HY_GLASS)
        cv.clipPath(path)
        // interni: sedile, poggiatesta, volante, montante, riflesso
        fill(p, withA(0x000000, 0.55f))
        poly(cv, p, path, u, -0.075f, -0.200f, 0.020f, -0.205f, 0.040f, -0.160f, -0.090f, -0.160f)
        fill(p, withA(0x000000, 0.70f))
        poly(cv, p, path, u, -0.050f, -0.236f, 0.005f, -0.236f, 0.014f, -0.205f, -0.058f, -0.205f)
        fill(p, withA(0x6C7080, 0.55f * dim))
        poly(cv, p, path, u, 0.098f, -0.208f, 0.150f, -0.200f, 0.158f, -0.182f, 0.112f, -0.184f)
        stroke(p, 0.0045f * u, withA(0x000000, 0.65f))
        line(cv, p, u, -0.140f, -0.240f, -0.155f, -0.160f)
        fill(p, withA(0xFFFFFF, 0.12f * dim))
        poly(cv, p, path, u, 0.02f, -0.243f, 0.07f, -0.241f, 0.0f, -0.19f, -0.05f, -0.195f)
        cv.restore()
        // filo luminoso sul tetto
        stroke(p, 0.0045f * u, withA(lerpC(body, 0xFFFFFF, 0.7f), 0.75f * dim))
        path.reset()
        path.moveTo(HY_GLASS[2] * u, HY_GLASS[3] * u)
        for (i in 2..9) path.lineTo(HY_GLASS[2 * i] * u, HY_GLASS[2 * i + 1] * u)
        cv.drawPath(path, p)
        // specchietto
        fill(p, shade(body, 0.55f))
        poly(cv, p, path, u, 0.158f, -0.192f, 0.192f, -0.193f, 0.196f, -0.183f, 0.168f, -0.176f)
        stroke(p, 0.002f * u, withA(0x000000, 0.7f))
        line(cv, p, u, 0.158f, -0.192f, 0.192f, -0.193f)
        // faro: involucro blu scuro + Y diurna
        fill(p, lerpC(0x2A2F5C, 0x14173A, nt))
        poly(cv, p, path, u, 0.398f, -0.150f, 0.472f, -0.130f, 0.493f, -0.104f, 0.470f, -0.092f, 0.418f, -0.108f)
        stroke(p, 0.0040f * u, lerpC(0xE8EEF8, 0xFFFFFF, lt))
        line(cv, p, u, 0.408f, -0.146f, 0.458f, -0.118f)
        line(cv, p, u, 0.458f, -0.118f, 0.486f, -0.112f)
        line(cv, p, u, 0.458f, -0.118f, 0.430f, -0.094f)
        // fanale posteriore
        fill(p, 0xFF0B0B10.toInt())
        poly(cv, p, path, u, -0.482f, -0.101f, -0.436f, -0.114f, -0.436f, -0.103f, -0.480f, -0.089f)
        fill(p, lerpC(0xB02840, 0xFF4A70, lt))
        poly(cv, p, path, u, -0.477f, -0.098f, -0.441f, -0.108f, -0.441f, -0.101f, -0.476f, -0.092f)
        fill(p, withA(0xFFFFFF, 0.55f * lt))
        poly(cv, p, path, u, -0.470f, -0.097f, -0.452f, -0.103f, -0.452f, -0.100f, -0.469f, -0.094f)
        // ruote
        val rim = lerpC(body, 0xFFFFFF, 0.50f)
        wheel2(cv, p, rwx * u, wy * u, wr * u, dist / (wr * u), rim, 12)
        wheel2(cv, p, fwx * u, wy * u, wr * u, dist / (wr * u), rim, 12)
        p.style = Paint.Style.FILL
        bloom(cv, p, u, lt, 0.48f, -0.115f, -0.478f, -0.098f)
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
        p.color = OPAQUE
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

    // ---------- utilitaria (hatchback, sagoma dal tracciato SVG, specchiata verso destra) ----------

    private val HA_SIL = floatArrayOf(
        -0.4983f, -0.1684f, -0.4906f, -0.1768f, -0.4864f, -0.2060f, -0.4697f, -0.2345f,
        -0.4704f, -0.2387f, -0.4739f, -0.2422f, -0.4725f, -0.2477f, -0.4544f, -0.2700f,
        -0.4280f, -0.2965f, -0.3820f, -0.3340f, -0.3820f, -0.3479f, -0.3779f, -0.3521f,
        -0.2575f, -0.3695f, -0.1921f, -0.3751f, -0.1468f, -0.3772f, -0.0884f, -0.3772f,
        -0.0285f, -0.3730f, 0.0390f, -0.3626f, 0.0633f, -0.3563f, 0.0863f, -0.3479f,
        0.1100f, -0.3375f, 0.1663f, -0.3083f, 0.2122f, -0.2811f, 0.2547f, -0.2533f,
        0.2846f, -0.2554f, 0.3479f, -0.2429f, 0.4168f, -0.2234f, 0.4572f, -0.2060f,
        0.4690f, -0.1962f, 0.4823f, -0.1754f, 0.4816f, -0.1663f, 0.4997f, -0.1294f,
        0.4990f, -0.1051f, 0.4948f, -0.0988f, 0.4906f, -0.0821f, 0.4906f, -0.0759f,
        0.4983f, -0.0668f, 0.4948f, -0.0619f, 0.4864f, -0.0571f, 0.4523f, -0.0480f,
        0.3869f, -0.0480f, 0.3807f, -0.0522f, 0.3695f, -0.0515f, 0.3667f, -0.0480f,
        0.2178f, -0.0480f, 0.2122f, -0.0522f, 0.2046f, -0.0487f, -0.2109f, -0.0536f,
        -0.2610f, -0.0529f, -0.2651f, -0.0480f, -0.4196f, -0.0480f, -0.4238f, -0.0585f,
        -0.4266f, -0.0612f, -0.4433f, -0.0626f, -0.4502f, -0.0689f, -0.4544f, -0.0703f,
        -0.4704f, -0.0703f, -0.4830f, -0.0828f, -0.4934f, -0.0898f, -0.4941f, -0.0939f,
        -0.4913f, -0.1009f, -0.4976f, -0.1134f, -0.4997f, -0.1246f
    )

    private val HA_HI = arrayOf(
        floatArrayOf(
            0.1301f, -0.3090f, 0.1267f, -0.3083f, 0.0912f, -0.3278f, 0.0550f, -0.3424f,
            0.0063f, -0.3549f, -0.0111f, -0.3577f, -0.0264f, -0.3563f, -0.0341f, -0.3605f,
            -0.0550f, -0.3633f, -0.0960f, -0.3653f, -0.1677f, -0.3633f, -0.2596f, -0.3521f,
            -0.2999f, -0.3452f, -0.3083f, -0.3410f, -0.3382f, -0.3396f, -0.3389f, -0.3445f,
            -0.3347f, -0.3479f, -0.2095f, -0.3660f, -0.1468f, -0.3695f, -0.0557f, -0.3674f,
            0.0056f, -0.3598f, 0.0438f, -0.3507f, 0.0932f, -0.3312f, 0.1294f, -0.3118f
        ),
        floatArrayOf(
            0.1183f, -0.3264f, 0.1260f, -0.3257f, 0.1503f, -0.3132f, 0.1559f, -0.3069f,
            0.1628f, -0.3062f, 0.1788f, -0.2971f, 0.1816f, -0.2916f, 0.1872f, -0.2916f,
            0.2255f, -0.2686f, 0.2310f, -0.2617f, 0.2227f, -0.2610f, 0.2011f, -0.2686f,
            0.1990f, -0.2735f, 0.1949f, -0.2735f, 0.1914f, -0.2777f, 0.1816f, -0.2811f,
            0.1566f, -0.2992f, 0.1218f, -0.3187f
        ),
        floatArrayOf(
            -0.0842f, -0.2526f, 0.1141f, -0.2408f, 0.1148f, -0.2366f, 0.1072f, -0.2283f,
            -0.0821f, -0.2373f
        ),
        floatArrayOf(
            -0.3319f, -0.2533f, -0.3271f, -0.2596f, -0.3229f, -0.2596f, -0.3159f, -0.2554f,
            -0.2422f, -0.2498f, -0.2387f, -0.2519f, -0.2596f, -0.2540f, -0.2644f, -0.2568f,
            -0.2707f, -0.2554f, -0.2860f, -0.2582f, -0.2867f, -0.2624f, -0.2839f, -0.2672f,
            -0.2937f, -0.2707f, -0.3013f, -0.2804f, -0.3069f, -0.2818f, -0.3069f, -0.2853f,
            -0.3034f, -0.2860f, -0.2992f, -0.2811f, -0.2937f, -0.2797f, -0.2888f, -0.2853f,
            -0.2804f, -0.2860f, -0.2603f, -0.2756f, -0.2582f, -0.2714f, -0.2519f, -0.2728f,
            -0.2310f, -0.2672f, -0.1837f, -0.2610f, -0.0884f, -0.2540f, -0.0856f, -0.2373f,
            -0.1601f, -0.2401f, -0.1621f, -0.2422f, -0.1684f, -0.2401f, -0.1865f, -0.2436f,
            -0.1900f, -0.2408f, -0.3250f, -0.2436f, -0.3319f, -0.2450f
        ),
        floatArrayOf(
            0.2387f, -0.2491f, 0.2665f, -0.2463f, 0.3612f, -0.2283f, 0.4433f, -0.2074f,
            0.4447f, -0.2046f, 0.4398f, -0.2039f, 0.3987f, -0.2150f, 0.3473f, -0.2248f,
            0.2672f, -0.2338f, 0.2644f, -0.2359f, 0.2422f, -0.2394f, 0.2394f, -0.2422f
        ),
        floatArrayOf(
            0.0251f, -0.0884f, 0.0445f, -0.0884f, 0.0508f, -0.0905f, 0.1475f, -0.0856f,
            0.1482f, -0.0835f, 0.0257f, -0.0856f
        )
    )

    private val HA_REFL = arrayOf(
        floatArrayOf(
            -0.0682f, -0.3340f, -0.0626f, -0.3396f, -0.0508f, -0.3396f, -0.0077f, -0.3347f,
            0.0237f, -0.3285f, 0.0612f, -0.3159f, 0.0696f, -0.3097f, 0.0745f, -0.3104f,
            0.0932f, -0.3006f, 0.0974f, -0.2951f, 0.1093f, -0.2916f, 0.1127f, -0.2888f,
            0.1127f, -0.2853f, 0.1058f, -0.2784f, 0.1023f, -0.2784f, 0.0974f, -0.2832f,
            0.0807f, -0.2811f, 0.0717f, -0.2839f, -0.0605f, -0.3006f, -0.0654f, -0.3111f
        ),
        floatArrayOf(
            -0.1176f, -0.3333f, -0.1176f, -0.3299f, -0.1239f, -0.3250f, -0.1280f, -0.3125f,
            -0.1392f, -0.3118f, -0.1420f, -0.3097f, -0.2046f, -0.3159f, -0.2102f, -0.3236f,
            -0.2143f, -0.3173f, -0.2596f, -0.3215f, -0.2589f, -0.3250f, -0.2436f, -0.3243f,
            -0.2373f, -0.3292f, -0.2345f, -0.3285f, -0.2331f, -0.3229f, -0.2289f, -0.3222f,
            -0.2262f, -0.3243f, -0.2296f, -0.3285f, -0.2283f, -0.3312f, -0.1997f, -0.3340f,
            -0.1962f, -0.3319f, -0.1914f, -0.3361f, -0.1246f, -0.3403f, -0.1204f, -0.3382f
        )
    )

    private val HA_GLASS = arrayOf(
        floatArrayOf(
            0.1322f, -0.2289f, 0.1155f, -0.2665f, 0.0431f, -0.3055f, -0.0264f, -0.3312f,
            -0.0752f, -0.3445f, -0.0842f, -0.3417f, -0.0849f, -0.2533f, 0.1148f, -0.2276f
        ),
        floatArrayOf(
            -0.0891f, -0.3445f, -0.2596f, -0.3431f, -0.2978f, -0.3347f, -0.3257f, -0.3138f,
            -0.2839f, -0.2944f, -0.2283f, -0.2735f, -0.1587f, -0.2582f, -0.0891f, -0.2498f
        ),
        floatArrayOf(
            -0.3361f, -0.3069f, -0.3605f, -0.3173f, -0.4092f, -0.2860f, -0.4544f, -0.2512f,
            -0.4753f, -0.2234f, -0.4440f, -0.2129f, -0.4092f, -0.2234f, -0.3674f, -0.2338f,
            -0.3361f, -0.2498f
        )
    )

    private val HA_HEAD = floatArrayOf(
        0.3800f, -0.1858f, 0.3932f, -0.2018f, 0.4294f, -0.1983f, 0.4412f, -0.1928f,
        0.4579f, -0.1795f, 0.4725f, -0.1621f, 0.4732f, -0.1580f, 0.4697f, -0.1573f,
        0.4168f, -0.1726f, 0.3820f, -0.1788f, 0.3800f, -0.1809f
    )

    private val HA_TAIL = floatArrayOf(
        -0.4266f, -0.2262f, -0.4245f, -0.2109f, -0.4182f, -0.1969f, -0.4189f, -0.1921f,
        -0.4656f, -0.1865f, -0.4746f, -0.1872f, -0.4635f, -0.2060f, -0.4502f, -0.2088f,
        -0.4322f, -0.2255f
    )

    private val HA_MIRROR = floatArrayOf(0.138f, -0.250f, 0.184f, -0.253f, 0.192f, -0.237f, 0.166f, -0.226f, 0.140f, -0.232f)

    private fun hatch(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, nt: Float, lt: Float, dist: Float) {
        val wr = 0.0835f
        val wy = -0.0828f
        val rwx = -0.3466f
        val fwx = 0.2902f
        val dim = 1f - 0.5f * nt
        // alone fari (sotto la carrozzeria)
        glow(cv, p, path, u, lt, 0.455f, -0.172f, -0.462f, -0.195f, dist)
        // ombra + sottoscocca
        fill(p, withA(0x000000, 0.42f))
        rf.set(-0.52f * u, -0.016f * u, 0.52f * u, 0.026f * u)
        cv.drawOval(rf, p)
        fill(p, 0xFF0B0B10.toInt())
        rf.set(-0.30f * u, -0.06f * u, 0.25f * u, -0.02f * u)
        cv.drawRect(rf, p)
        // carrozzeria
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = LinearGradient(
            0f, -0.38f * u, 0f, -0.05f * u,
            lerpC(body, 0xFFFFFF, 0.16f), shade(body, 0.58f), Shader.TileMode.CLAMP
        )
        polyArr(cv, p, path, u, HA_SIL)
        p.shader = null
        cv.save()
        polyPath(path, u, HA_SIL)
        cv.clipPath(path)
        // fascia bassa scura
        fill(p, withA(0x000000, 0.30f))
        rf.set(-0.55f * u, -0.085f * u, 0.55f * u, -0.05f * u)
        cv.drawRect(rf, p)
        // archi ruota
        fill(p, 0xFF0B0B10.toInt())
        cv.drawCircle(rwx * u, wy * u, wr * 1.17f * u, p)
        cv.drawCircle(fwx * u, wy * u, wr * 1.17f * u, p)
        // riflessi sulla carrozzeria
        fill(p, withA(0xFFFFFF, 0.30f * dim))
        for (a in HA_HI) polyArr(cv, p, path, u, a)
        // linee porta
        stroke(p, 0.0030f * u, withA(0x000000, 0.50f))
        path.reset()
        path.moveTo(0.205f * u, -0.200f * u)
        path.quadTo(0.208f * u, -0.125f * u, 0.192f * u, -0.064f * u)
        cv.drawPath(path, p)
        path.reset()
        path.moveTo(-0.100f * u, -0.196f * u)
        path.quadTo(-0.110f * u, -0.125f * u, -0.108f * u, -0.064f * u)
        cv.drawPath(path, p)
        line(cv, p, u, 0.192f, -0.064f, -0.108f, -0.064f)
        stroke(p, 0.004f * u, withA(0x000000, 0.20f))
        line(cv, p, u, -0.100f, -0.128f, 0.196f, -0.138f)
        // maniglia
        fill(p, withA(0x000000, 0.55f))
        rrect(cv, p, u, -0.082f, -0.176f, -0.030f, -0.166f, 0.004f)
        fill(p, withA(0xFFFFFF, 0.40f * dim))
        rrect(cv, p, u, -0.080f, -0.1775f, -0.032f, -0.1745f, 0.002f)
        // minigonna
        fill(p, withA(0x15151B, 0.55f))
        poly(cv, p, path, u, -0.230f, -0.066f, 0.200f, -0.066f, 0.200f, -0.050f, -0.230f, -0.050f)
        // paraurti anteriore: griglia + fendinebbia
        fill(p, withA(0x0B0B10, 0.90f))
        poly(cv, p, path, u, 0.385f, -0.118f, 0.490f, -0.100f, 0.496f, -0.068f, 0.388f, -0.064f)
        stroke(p, 0.0025f * u, withA(0xFFFFFF, 0.20f * dim))
        for (i in 0 until 3) {
            line(cv, p, u, 0.392f, -0.106f + i * 0.014f, 0.486f, -0.090f + i * 0.0115f)
        }
        fill(p, lerpC(0xB8C0CC, 0xFFFFFF, lt))
        cv.drawCircle(0.412f * u, -0.078f * u, 0.0095f * u, p)
        // paraurti posteriore + catadiottro
        fill(p, withA(0x0B0B10, 0.85f))
        poly(cv, p, path, u, -0.505f, -0.112f, -0.480f, -0.096f, -0.420f, -0.064f, -0.505f, -0.064f)
        fill(p, 0xFFD2452F.toInt())
        rrect(cv, p, u, -0.498f, -0.103f, -0.468f, -0.094f, 0.003f)
        cv.restore()
        // contorno
        stroke(p, 0.0035f * u, shade(body, 0.38f))
        polyPath(path, u, HA_SIL)
        cv.drawPath(path, p)
        // vetri
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        p.shader = LinearGradient(
            0f, -0.40f * u, 0f, -0.22f * u,
            lerpC(0x6A7A9E, 0x2A3040, nt), lerpC(0x2A3552, 0x181C2A, nt), Shader.TileMode.CLAMP
        )
        for (a in HA_GLASS) polyArr(cv, p, path, u, a)
        p.shader = null
        path.reset()
        for (a in HA_GLASS) addPoly(path, u, a)
        cv.save()
        cv.clipPath(path)
        fill(p, withA(0xFFFFFF, 0.20f * dim))
        for (a in HA_REFL) polyArr(cv, p, path, u, a)
        // interni: poggiatesta, sedili, volante
        fill(p, withA(0x10141F, 0.78f))
        poly(cv, p, path, u, -0.062f, -0.338f, -0.016f, -0.338f, -0.010f, -0.296f, -0.066f, -0.296f)
        poly(cv, p, path, u, -0.075f, -0.296f, 0.000f, -0.296f, 0.012f, -0.250f, -0.090f, -0.250f)
        poly(cv, p, path, u, -0.205f, -0.338f, -0.160f, -0.338f, -0.154f, -0.300f, -0.210f, -0.300f)
        poly(cv, p, path, u, -0.290f, -0.338f, -0.246f, -0.338f, -0.240f, -0.302f, -0.295f, -0.302f)
        fill(p, withA(0x10141F, 0.70f))
        poly(cv, p, path, u, 0.074f, -0.302f, 0.112f, -0.292f, 0.120f, -0.268f, 0.086f, -0.272f)
        cv.restore()
        // specchietto
        fill(p, shade(body, 0.80f))
        polyArr(cv, p, path, u, HA_MIRROR)
        stroke(p, 0.002f * u, withA(0x000000, 0.65f))
        polyPath(path, u, HA_MIRROR)
        cv.drawPath(path, p)
        stroke(p, 0.0025f * u, withA(0xFFFFFF, 0.40f * dim))
        line(cv, p, u, 0.142f, -0.2485f, 0.182f, -0.2510f)
        // fari
        fill(p, lerpC(0xDCE4EE, 0xFFFFFF, lt))
        polyArr(cv, p, path, u, HA_HEAD)
        stroke(p, 0.003f * u, withA(0x0B0B10, 0.85f))
        polyPath(path, u, HA_HEAD)
        cv.drawPath(path, p)
        fill(p, lerpC(0xB02840, 0xFF4A70, lt))
        polyArr(cv, p, path, u, HA_TAIL)
        stroke(p, 0.003f * u, withA(0x0B0B10, 0.85f))
        polyPath(path, u, HA_TAIL)
        cv.drawPath(path, p)
        // ruote
        val rim = lerpC(0xB9BEC9, 0x6E7280, nt)
        wheel2(cv, p, rwx * u, wy * u, wr * u, dist / (wr * u), rim, 10)
        wheel2(cv, p, fwx * u, wy * u, wr * u, dist / (wr * u), rim, 10)
        p.style = Paint.Style.FILL
        bloom(cv, p, u, lt, 0.445f, -0.175f, -0.445f, -0.200f)
    }
}
