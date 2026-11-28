package app.cityweather

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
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
    val NAMES = arrayOf("SUV del deserto", "Coupé sportiva", "Supercar", "Superbike", "Polizia", "Bici")
    val COLOR_NAMES = arrayOf("Bianco", "Nero", "Argento", "Rosso", "Arancio", "Giallo", "Verde", "Blu", "Viola")
    val COLORS = intArrayOf(
        0xF2F2F2, 0x1C1C22, 0xB0B6BF, 0xD32F2F, 0xF57C00,
        0xFBC02D, 0x2E9E4F, 0x2962FF, 0x8E44AD
    )
    val AUTO = intArrayOf(0xD9C8B0, 0xE8C9C0, 0x8E44AD, 0xC0392B, 0xF2F2F2, 0xF2F2F2)

    private class Spec(
        val body: FloatArray, val glass: FloatArray,
        val rwx: Float, val fwx: Float, val wr: Float,
        val headX: Float, val headY: Float, val tailX: Float, val tailY: Float,
        val topY: Float, val botY: Float
    )

    private val SUV = Spec(
        floatArrayOf(
            -0.50f, -0.07f, -0.50f, -0.22f, -0.455f, -0.225f, -0.45f, -0.335f, 0.17f, -0.335f,
            0.27f, -0.232f, 0.48f, -0.225f, 0.505f, -0.205f, 0.505f, -0.07f
        ),
        floatArrayOf(-0.42f, -0.235f, -0.415f, -0.322f, 0.155f, -0.322f, 0.235f, -0.236f),
        -0.31f, 0.31f, 0.088f, 0.505f, -0.15f, -0.50f, -0.15f, -0.335f, -0.065f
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
    private val SUPER = Spec(
        floatArrayOf(
            -0.50f, -0.045f, -0.505f, -0.085f, -0.49f, -0.125f, -0.40f, -0.135f, -0.30f, -0.150f,
            -0.20f, -0.172f, -0.12f, -0.188f, -0.03f, -0.195f, 0.05f, -0.192f, 0.17f, -0.135f,
            0.30f, -0.108f, 0.43f, -0.083f, 0.495f, -0.060f, 0.50f, -0.040f, 0.495f, -0.028f,
            -0.45f, -0.028f
        ),
        floatArrayOf(-0.12f, -0.148f, -0.05f, -0.184f, 0.055f, -0.182f, 0.15f, -0.138f, 0.02f, -0.143f),
        -0.285f, 0.285f, 0.066f, 0.49f, -0.075f, -0.50f, -0.105f, -0.195f, -0.028f
    )
    private val POLICE = Spec(
        floatArrayOf(
            -0.50f, -0.065f, -0.505f, -0.150f, -0.47f, -0.175f, -0.33f, -0.185f, -0.23f, -0.255f,
            -0.08f, -0.270f, 0.07f, -0.262f, 0.17f, -0.190f, 0.40f, -0.170f, 0.49f, -0.140f, 0.50f, -0.065f
        ),
        floatArrayOf(-0.21f, -0.190f, -0.15f, -0.250f, -0.07f, -0.262f, 0.06f, -0.255f, 0.14f, -0.192f),
        -0.31f, 0.31f, 0.078f, 0.495f, -0.15f, -0.50f, -0.15f, -0.27f, -0.065f
    )

    private val rf = RectF()

    /** dist = distanza percorsa in pixel (fa girare le ruote), nt = quanto è buio, lt = intensità luci. */
    fun draw(
        cv: Canvas, p: Paint, path: Path, type: Int, u: Float, color: Int,
        nt: Float, lt: Float, t: Float, dist: Float
    ) {
        val body = shade(color, 1f - 0.40f * nt)
        when (type) {
            0 -> solid(cv, p, path, 0, u, SUV, body, nt, lt, t, dist)
            1 -> solid(cv, p, path, 1, u, COUPE, body, nt, lt, t, dist)
            2 -> solid(cv, p, path, 2, u, SUPER, body, nt, lt, t, dist)
            3 -> superbike(cv, p, path, u * 0.62f, body, lt, dist)
            4 -> solid(cv, p, path, 4, u, POLICE, body, nt, lt, t, dist)
            else -> bicycle(cv, p, path, u * 0.62f, body, lt, dist)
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

    private fun wheel(cv: Canvas, p: Paint, x: Float, y: Float, r: Float, ang: Float) {
        fill(p, 0xFF0E0E13.toInt())
        cv.drawCircle(x, y, r, p)
        p.color = 0xFF23232C.toInt()
        cv.drawCircle(x, y, r * 0.86f, p)
        p.color = 0xFFC9CDD8.toInt()
        cv.drawCircle(x, y, r * 0.66f, p)
        p.color = 0xFF2B2C36.toInt()
        cv.drawCircle(x, y, r * 0.54f, p)
        p.color = 0xFF7D818C.toInt()
        cv.drawCircle(x, y, r * 0.46f, p)
        p.color = 0xFFD32F2F.toInt()
        rf.set(x + r * 0.10f, y - r * 0.46f, x + r * 0.36f, y - r * 0.12f)
        cv.drawRoundRect(rf, r * 0.05f, r * 0.05f, p)
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = r * 0.085f
        p.color = 0xFFDADDE6.toInt()
        for (k in 0 until 10) {
            val a = ang + k * 0.6283185f
            cv.drawLine(
                x + cos(a) * r * 0.14f, y + sin(a) * r * 0.14f,
                x + cos(a) * r * 0.62f, y + sin(a) * r * 0.62f, p
            )
        }
        p.style = Paint.Style.FILL
        p.color = 0xFF9AA0AC.toInt()
        cv.drawCircle(x, y, r * 0.15f, p)
    }

    /** Fari anteriori, luce sulla strada, fanali posteriori e alone rosso dietro. */
    private fun lights(
        cv: Canvas, p: Paint, path: Path, u: Float, lt: Float,
        fx: Float, fy: Float, rx: Float, ry: Float
    ) {
        if (lt <= 0.02f) return
        p.style = Paint.Style.FILL
        p.xfermode = Gfx.ADD
        // cono dei fari
        p.shader = LinearGradient(
            fx * u, 0f, (fx + 0.95f) * u, 0f,
            withA(0xFFF1C8, 0.55f * lt), withA(0xFFF1C8, 0f), Shader.TileMode.CLAMP
        )
        path.reset()
        path.moveTo(fx * u, (fy - 0.012f) * u)
        path.lineTo((fx + 0.95f) * u, -0.05f * u)
        path.lineTo((fx + 0.95f) * u, 0.012f * u)
        path.lineTo(fx * u, (fy + 0.02f) * u)
        path.close()
        cv.drawPath(path, p)
        // pozza di luce sull'asfalto davanti
        cv.save()
        cv.translate((fx + 0.42f) * u, 0f)
        cv.scale(1f, 0.16f)
        p.shader = RadialGradient(
            0f, 0f, 0.55f * u, withA(0xFFF1C8, 0.45f * lt), withA(0xFFF1C8, 0f), Shader.TileMode.CLAMP
        )
        cv.drawCircle(0f, 0f, 0.55f * u, p)
        cv.restore()
        // bagliore del faro
        p.shader = RadialGradient(
            fx * u, fy * u, 0.14f * u, withA(0xFFFFFF, 0.85f * lt), withA(0xFFF1C8, 0f), Shader.TileMode.CLAMP
        )
        cv.drawCircle(fx * u, fy * u, 0.14f * u, p)
        // bagliore del fanale
        p.shader = RadialGradient(
            rx * u, ry * u, 0.12f * u, withA(0xFF3B30, 0.9f * lt), withA(0xFF3B30, 0f), Shader.TileMode.CLAMP
        )
        cv.drawCircle(rx * u, ry * u, 0.12f * u, p)
        // alone rosso sulla strada dietro
        cv.save()
        cv.translate((rx - 0.30f) * u, 0f)
        cv.scale(1f, 0.16f)
        p.shader = RadialGradient(
            0f, 0f, 0.50f * u, withA(0xFF2A1A, 0.45f * lt), withA(0xFF2A1A, 0f), Shader.TileMode.CLAMP
        )
        cv.drawCircle(0f, 0f, 0.50f * u, p)
        cv.restore()
        p.shader = null
        p.xfermode = null
    }

    // ---------- auto "solide" ----------

    private fun solid(
        cv: Canvas, p: Paint, path: Path, type: Int, u: Float, s: Spec, body: Int,
        nt: Float, lt: Float, t: Float, dist: Float
    ) {
        // ombra a terra
        fill(p, withA(0x000000, 0.40f))
        rf.set(-0.53f * u, -0.014f * u, 0.53f * u, 0.024f * u)
        cv.drawOval(rf, p)
        // sottoscocca
        fill(p, 0xFF0B0B10.toInt())
        rf.set(-0.47f * u, s.botY * u, 0.47f * u, -0.016f * u)
        cv.drawRect(rf, p)
        // carrozzeria con sfumatura
        p.shader = LinearGradient(
            0f, s.topY * u, 0f, s.botY * u,
            lerpC(body, 0xFFFFFF, 0.20f), shade(body, 0.70f), Shader.TileMode.CLAMP
        )
        polyArr(cv, p, path, u, s.body)
        p.shader = null
        // minigonna scura
        fill(p, withA(0x000000, 0.38f))
        rf.set(-0.46f * u, (s.botY - 0.020f) * u, 0.46f * u, s.botY * u)
        cv.drawRect(rf, p)
        // passaruota
        fill(p, 0xFF0C0C12.toInt())
        cv.drawCircle(s.rwx * u, -s.wr * u, s.wr * 1.2f * u, p)
        cv.drawCircle(s.fwx * u, -s.wr * u, s.wr * 1.2f * u, p)
        wheel(cv, p, s.rwx * u, -s.wr * u, s.wr * u, dist / (s.wr * u))
        wheel(cv, p, s.fwx * u, -s.wr * u, s.wr * u, dist / (s.wr * u))
        // vetri
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(
            0f, (s.topY) * u, 0f, (s.topY + 0.13f) * u,
            lerpC(0xB7CFE8, 0x2B3552, nt), lerpC(0x5A708F, 0x10162A, nt), Shader.TileMode.CLAMP
        )
        polyArr(cv, p, path, u, s.glass)
        p.shader = null

        when (type) {
            0 -> detailsSuv(cv, p, path, u, s, body, lt)
            1 -> detailsCoupe(cv, p, path, u, body, lt)
            2 -> detailsSuper(cv, p, path, u, body, lt)
            else -> detailsPolice(cv, p, path, u, s, body, lt, t)
        }
        lights(cv, p, path, u, lt, s.headX, s.headY, s.tailX, s.tailY)
    }

    private fun detailsSuv(cv: Canvas, p: Paint, path: Path, u: Float, s: Spec, body: Int, lt: Float) {
        // montante, portiere
        stroke(p, 0.012f * u, shade(body, 0.8f))
        line(cv, p, u, -0.12f, -0.325f, -0.12f, -0.235f)
        stroke(p, 0.003f * u, withA(0x000000, 0.5f))
        line(cv, p, u, -0.12f, -0.225f, -0.12f, -0.09f)
        line(cv, p, u, 0.12f, -0.225f, 0.12f, -0.09f)
        // portapacchi
        stroke(p, 0.006f * u, 0xFF1A1A20.toInt())
        line(cv, p, u, -0.40f, -0.345f, 0.14f, -0.345f)
        line(cv, p, u, -0.38f, -0.337f, -0.38f, -0.345f)
        line(cv, p, u, 0.10f, -0.337f, 0.10f, -0.345f)
        // ruota di scorta
        fill(p, 0xFF15151B.toInt())
        cv.drawCircle(-0.535f * u, -0.17f * u, 0.07f * u, p)
        p.color = 0xFF2A2A33.toInt()
        cv.drawCircle(-0.535f * u, -0.17f * u, 0.045f * u, p)
        // passaruota svasati
        stroke(p, 0.014f * u, 0xFF101016.toInt())
        cv.drawCircle(s.rwx * u, -s.wr * u, s.wr * 1.28f * u, p)
        cv.drawCircle(s.fwx * u, -s.wr * u, s.wr * 1.28f * u, p)
        // paraurti / barra
        fill(p, 0xFF15151B.toInt())
        rf.set(0.47f * u, -0.11f * u, 0.52f * u, -0.075f * u)
        cv.drawRect(rf, p)
        // specchietto
        p.color = shade(body, 0.7f)
        cv.drawRect(0.19f * u, -0.255f * u, 0.225f * u, -0.225f * u, p)
        // faro tondo e fanale
        p.color = lerpC(0xDDE8F5, 0xFFFFFF, lt)
        cv.drawCircle(0.485f * u, -0.17f * u, 0.028f * u, p)
        p.color = lerpC(0x8E1B1B, 0xFF3B30, lt)
        cv.drawRect(-0.505f * u, -0.20f * u, -0.485f * u, -0.135f * u, p)
    }

    private fun detailsCoupe(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, lt: Float) {
        stroke(p, 0.004f * u, withA(0xFFFFFF, 0.30f))
        line(cv, p, u, -0.42f, -0.16f, 0.40f, -0.118f)
        stroke(p, 0.003f * u, withA(0x000000, 0.5f))
        line(cv, p, u, -0.02f, -0.15f, -0.04f, -0.07f)
        line(cv, p, u, 0.14f, -0.14f, 0.12f, -0.075f)
        // presa laterale
        fill(p, 0xFF0B0B10.toInt())
        poly(cv, p, path, u, -0.17f, -0.115f, -0.09f, -0.13f, -0.07f, -0.105f, -0.15f, -0.088f)
        // specchietto
        p.color = shade(body, 0.7f)
        poly(cv, p, path, u, 0.085f, -0.165f, 0.12f, -0.172f, 0.125f, -0.160f, 0.10f, -0.157f)
        // codolo posteriore
        poly(cv, p, path, u, -0.50f, -0.115f, -0.525f, -0.128f, -0.46f, -0.135f, -0.46f, -0.12f)
        // fari
        p.color = lerpC(0xDDE8F5, 0xFFFFFF, lt)
        cv.drawCircle(0.44f * u, -0.10f * u, 0.022f * u, p)
        p.color = lerpC(0x8E1B1B, 0xFF3B30, lt)
        cv.drawRect(-0.505f * u, -0.115f * u, -0.47f * u, -0.095f * u, p)
    }

    private fun detailsSuper(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, lt: Float) {
        // linea di spalla
        stroke(p, 0.004f * u, withA(0xFFFFFF, 0.30f))
        line(cv, p, u, -0.40f, -0.139f, 0.40f, -0.098f)
        // taglio portiera e minigonna
        stroke(p, 0.003f * u, withA(0x000000, 0.5f))
        line(cv, p, u, -0.015f, -0.145f, -0.045f, -0.050f)
        line(cv, p, u, -0.40f, -0.052f, 0.40f, -0.052f)
        // presa d'aria posteriore
        fill(p, 0xFF0B0B10.toInt())
        poly(cv, p, path, u, -0.20f, -0.112f, -0.08f, -0.132f, -0.045f, -0.100f, -0.16f, -0.078f)
        stroke(p, 0.0025f * u, 0xFF3A3A48.toInt())
        line(cv, p, u, -0.17f, -0.105f, -0.09f, -0.122f)
        line(cv, p, u, -0.15f, -0.092f, -0.07f, -0.110f)
        // splitter
        fill(p, 0xFF0B0B10.toInt())
        poly(cv, p, path, u, 0.45f, -0.045f, 0.505f, -0.042f, 0.505f, -0.030f, 0.40f, -0.030f)
        // specchietto
        p.color = shade(body, 0.7f)
        poly(cv, p, path, u, 0.10f, -0.150f, 0.14f, -0.158f, 0.145f, -0.148f, 0.115f, -0.146f)
        // alettone
        p.color = shade(body, 0.6f)
        poly(cv, p, path, u, -0.50f, -0.125f, -0.525f, -0.140f, -0.44f, -0.142f, -0.45f, -0.130f)
        // fari a LED
        p.color = lerpC(0xDDE8F5, 0xFFFFFF, lt)
        poly(cv, p, path, u, 0.405f, -0.088f, 0.49f, -0.076f, 0.486f, -0.069f, 0.415f, -0.080f)
        // fanale a Y
        p.color = lerpC(0x8E1B1B, 0xFF3B30, lt)
        poly(cv, p, path, u, -0.50f, -0.122f, -0.455f, -0.126f, -0.50f, -0.102f)
    }

    private fun detailsPolice(cv: Canvas, p: Paint, path: Path, u: Float, s: Spec, body: Int, lt: Float, t: Float) {
        fill(p, 0xFF1B1F2A.toInt())
        rf.set(-0.50f * u, -0.150f * u, 0.50f * u, -0.115f * u)
        cv.drawRect(rf, p)
        stroke(p, 0.003f * u, withA(0x000000, 0.5f))
        line(cv, p, u, -0.10f, -0.26f, -0.11f, -0.075f)
        line(cv, p, u, 0.10f, -0.25f, 0.09f, -0.075f)
        // barra luminosa lampeggiante
        val flash = ((t * 5f).toInt() % 2) == 0
        fill(p, if (flash) 0xFFFF3B30.toInt() else 0xFF7A1B16.toInt())
        rf.set(-0.10f * u, -0.292f * u, 0f, -0.270f * u)
        cv.drawRect(rf, p)
        p.color = if (flash) 0xFF1B3A7A.toInt() else 0xFF3B7BFF.toInt()
        rf.set(0f, -0.292f * u, 0.10f * u, -0.270f * u)
        cv.drawRect(rf, p)
        // bagliore della barra
        p.xfermode = Gfx.ADD
        p.color = withA(if (flash) 0xFF3B30 else 0x3B7BFF, 0.35f)
        cv.drawCircle(if (flash) -0.05f * u else 0.05f * u, -0.28f * u, 0.12f * u, p)
        p.xfermode = null
        p.color = shade(body, 0.7f)
        cv.drawRect(0.11f * u, -0.205f * u, 0.145f * u, -0.18f * u, p)
        p.color = lerpC(0xDDE8F5, 0xFFFFFF, lt)
        cv.drawRect(0.475f * u, -0.165f * u, 0.5f * u, -0.14f * u, p)
        p.color = lerpC(0x8E1B1B, 0xFF3B30, lt)
        cv.drawRect(-0.505f * u, -0.165f * u, -0.48f * u, -0.14f * u, p)
    }

    // ---------- moto e bici ----------

    private fun superbike(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, lt: Float, dist: Float) {
        val rr = 0.16f
        val wx = 0.36f
        fill(p, withA(0x000000, 0.40f))
        rf.set(-0.55f * u, -0.014f * u, 0.55f * u, 0.024f * u)
        cv.drawOval(rf, p)
        wheel(cv, p, -wx * u, -rr * u, rr * u, dist / (rr * u))
        wheel(cv, p, wx * u, -rr * u, rr * u, dist / (rr * u))
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, -0.38f * u, 0f, -0.15f * u, lerpC(body, 0xFFFFFF, 0.2f), shade(body, 0.7f), Shader.TileMode.CLAMP)
        polyArr(cv, p, path, u, floatArrayOf(-0.30f, -0.18f, -0.20f, -0.36f, 0.10f, -0.38f, 0.30f, -0.22f, 0.18f, -0.15f, -0.10f, -0.15f))
        polyArr(cv, p, path, u, floatArrayOf(-0.46f, -0.30f, -0.20f, -0.36f, -0.28f, -0.22f))
        p.shader = null
        // forcella e scarico
        stroke(p, 0.035f * u, 0xFF2A2D38.toInt())
        line(cv, p, u, 0.26f, -0.26f, 0.35f, -rr)
        stroke(p, 0.03f * u, 0xFF9AA0AC.toInt())
        line(cv, p, u, -0.38f, -0.20f, -0.16f, -0.12f)
        // pilota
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
        lights(cv, p, path, u, lt, 0.32f, -0.30f, -0.46f, -0.30f)
    }

    private fun bicycle(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, lt: Float, dist: Float) {
        val rr = 0.15f
        val wx = 0.36f
        fill(p, withA(0x000000, 0.40f))
        rf.set(-0.55f * u, -0.014f * u, 0.55f * u, 0.024f * u)
        cv.drawOval(rf, p)
        stroke(p, 0.03f * u, 0xFF1E212B.toInt())
        cv.drawCircle(-wx * u, -rr * u, rr * u, p)
        cv.drawCircle(wx * u, -rr * u, rr * u, p)
        // raggi che girano
        p.strokeWidth = 0.008f * u
        p.color = 0xFF9AA0AC.toInt()
        val ang = dist / (rr * u)
        for (k in 0 until 6) {
            val a = ang + k * 0.5235988f
            val dx = cos(a) * rr * u
            val dy = sin(a) * rr * u
            cv.drawLine(-wx * u - dx, -rr * u - dy, -wx * u + dx, -rr * u + dy, p)
            cv.drawLine(wx * u - dx, -rr * u - dy, wx * u + dx, -rr * u + dy, p)
        }
        stroke(p, 0.03f * u, body)
        line(cv, p, u, -wx, -rr, -0.08f, -0.32f)
        line(cv, p, u, -0.08f, -0.32f, 0.22f, -0.32f)
        line(cv, p, u, 0.22f, -0.32f, wx, -rr)
        line(cv, p, u, -wx, -rr, 0.02f, -rr)
        line(cv, p, u, 0.02f, -rr, 0.22f, -0.32f)
        stroke(p, 0.06f * u, 0xFF2B3A55.toInt())
        line(cv, p, u, -0.08f, -0.34f, 0.04f, -0.58f)
        p.strokeWidth = 0.035f * u
        line(cv, p, u, 0.04f, -0.55f, 0.22f, -0.34f)
        // gambe che pedalano
        val pa = dist / (0.12f * u)
        val fx = 0.02f + cos(pa) * 0.07f
        val fy = -rr + sin(pa) * 0.07f
        line(cv, p, u, -0.08f, -0.34f, fx, fy)
        fill(p, body)
        cv.drawCircle(0.07f * u, -0.66f * u, 0.05f * u, p)
        p.color = lerpC(0xFFF3C0, 0xFFFFFF, lt)
        cv.drawCircle(0.24f * u, -0.30f * u, 0.022f * u, p)
        lights(cv, p, path, u, lt, 0.26f, -0.30f, -0.40f, -0.20f)
    }
}
