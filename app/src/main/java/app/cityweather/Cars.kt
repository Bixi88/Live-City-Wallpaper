package app.cityweather

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import app.cityweather.Gfx.lerpC
import app.cityweather.Gfx.shade
import app.cityweather.Gfx.withA

/**
 * Disegno procedurale dei veicoli. Origine = centro, a terra; fronte verso +x.
 * Tutte le misure sono frazioni di u (lunghezza del veicolo).
 */
object Cars {
    val NAMES = arrayOf("SUV del deserto", "Coupé sportiva", "Supercar", "Superbike", "Polizia", "Bici")
    val COLOR_NAMES = arrayOf("Bianco", "Nero", "Argento", "Rosso", "Arancio", "Giallo", "Verde", "Blu", "Viola")
    val COLORS = intArrayOf(
        0xF2F2F2, 0x1C1C22, 0xB0B6BF, 0xD32F2F, 0xF57C00,
        0xFBC02D, 0x2E9E4F, 0x2962FF, 0x8E44AD
    )
    val AUTO = intArrayOf(0xD9C8B0, 0xE8C9C0, 0xA9ADB6, 0xC0392B, 0xF2F2F2, 0xF2F2F2)

    private val rf = RectF()

    fun draw(cv: Canvas, p: Paint, path: Path, type: Int, u: Float, color: Int, night: Float, t: Float) {
        val body = shade(color, 1f - 0.45f * night)
        when (type) {
            0 -> box(cv, p, path, u, body, 0.20f, 0.17f, 0.34f, 0.33f, 0.04f, 0.09f, 0.085f, 0.31f, night)
            1 -> box(cv, p, path, u, body, 0.15f, 0.13f, 0.30f, 0.30f, 0.14f, 0.20f, 0.075f, 0.30f, night)
            2 -> supercar(cv, p, path, u, body, night)
            3 -> superbike(cv, p, path, u * 0.6f, body, night)
            4 -> {
                box(cv, p, path, u, body, 0.17f, 0.14f, 0.32f, 0.30f, 0.08f, 0.12f, 0.08f, 0.31f, night)
                policeExtras(cv, p, u, t)
            }
            else -> bicycle(cv, p, path, u * 0.6f, body, night)
        }
    }

    private fun poly(cv: Canvas, p: Paint, path: Path, u: Float, vararg v: Float) {
        path.reset()
        path.moveTo(v[0] * u, v[1] * u)
        var i = 2
        while (i + 1 < v.size) {
            path.lineTo(v[i] * u, v[i + 1] * u)
            i += 2
        }
        path.close()
        cv.drawPath(path, p)
    }

    private fun stroke(p: Paint, w: Float, c: Int) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = w
        p.strokeCap = Paint.Cap.ROUND
        p.color = c
    }

    private fun fill(p: Paint, c: Int) {
        p.style = Paint.Style.FILL
        p.shader = null
        p.color = c
    }

    private fun wheel(cv: Canvas, p: Paint, x: Float, y: Float, r: Float) {
        fill(p, 0xFF14141A.toInt())
        cv.drawCircle(x, y, r, p)
        p.color = 0xFF9AA0AA.toInt()
        cv.drawCircle(x, y, r * 0.52f, p)
        p.color = 0xFF3A3D48.toInt()
        cv.drawCircle(x, y, r * 0.2f, p)
    }

    private fun glow(cv: Canvas, p: Paint, path: Path, u: Float, night: Float,
                     fx: Float, fy: Float, rx: Float, ry: Float) {
        if (night <= 0.05f) return
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(
            fx * u, 0f, (fx + 0.65f) * u, 0f,
            withA(0xFFF3C0, 0.45f * night), withA(0xFFF3C0, 0f), Shader.TileMode.CLAMP
        )
        path.reset()
        path.moveTo(fx * u, fy * u)
        path.lineTo((fx + 0.65f) * u, (fy - 0.04f) * u)
        path.lineTo((fx + 0.65f) * u, 0f)
        path.lineTo(fx * u, (fy + 0.03f) * u)
        path.close()
        cv.drawPath(path, p)
        p.shader = null
        p.color = withA(0xFF3B30, 0.22f * night)
        cv.drawCircle(rx * u, ry * u, 0.09f * u, p)
        p.color = withA(0xFF3B30, 0.35f * night)
        cv.drawCircle(rx * u, ry * u, 0.05f * u, p)
    }

    private fun box(
        cv: Canvas, p: Paint, path: Path, u: Float, body: Int,
        bodyH: Float, cabH: Float, cabL: Float, cabR: Float,
        a: Float, b: Float, rr: Float, wx: Float, night: Float
    ) {
        val bb = rr * 0.9f
        val top = -(bb + bodyH)
        fill(p, body)
        rf.set(-0.5f * u, top * u, 0.5f * u, -bb * u)
        cv.drawRoundRect(rf, 0.03f * u, 0.03f * u, p)
        p.color = shade(body, 0.72f)
        cv.drawRect(-0.5f * u, (-bb - 0.05f) * u, 0.5f * u, -bb * u, p)
        p.color = body
        poly(cv, p, path, u, -cabL, top, -cabL + a, top - cabH, cabR - b, top - cabH, cabR, top)
        p.color = lerpC(0x9CC0E0, 0x1B2236, night)
        poly(
            cv, p, path, u,
            -cabL + 0.03f, top - 0.012f,
            -cabL + a + 0.02f, top - cabH + 0.025f,
            cabR - b - 0.015f, top - cabH + 0.025f,
            cabR - 0.035f, top - 0.012f
        )
        p.color = withA(0xFFFFFF, 0.28f)
        cv.drawRect(-0.46f * u, top * u, 0.46f * u, (top + 0.012f) * u, p)
        wheel(cv, p, -wx * u, -rr * u, rr * u)
        wheel(cv, p, wx * u, -rr * u, rr * u)
        p.color = lerpC(0xFFF3C0, 0xFFFFFF, night)
        cv.drawRect(0.46f * u, (top + 0.025f) * u, 0.5f * u, (top + 0.065f) * u, p)
        p.color = lerpC(0xB71C1C, 0xFF3B30, night)
        cv.drawRect(-0.5f * u, (top + 0.025f) * u, -0.465f * u, (top + 0.065f) * u, p)
        glow(cv, p, path, u, night, 0.5f, top + 0.045f, -0.5f, top + 0.045f)
    }

    private fun policeExtras(cv: Canvas, p: Paint, u: Float, t: Float) {
        val bb = 0.08f * 0.9f
        val top = -(bb + 0.17f)
        val roof = top - 0.14f
        fill(p, 0xFF1B1F2A.toInt())
        cv.drawRect(-0.5f * u, (top + 0.05f) * u, 0.5f * u, (top + 0.085f) * u, p)
        val flash = ((t * 5f).toInt() % 2) == 0
        p.color = if (flash) 0xFFFF3B30.toInt() else 0xFF7A1B16.toInt()
        cv.drawRect(-0.09f * u, (roof - 0.022f) * u, 0f, roof * u, p)
        p.color = if (flash) 0xFF1B3A7A.toInt() else 0xFF3B7BFF.toInt()
        cv.drawRect(0f, (roof - 0.022f) * u, 0.09f * u, roof * u, p)
    }

    private fun supercar(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, night: Float) {
        val rr = 0.068f
        val bb = 0.05f
        fill(p, body)
        poly(
            cv, p, path, u,
            -0.50f, -bb, -0.50f, -bb - 0.085f, -0.30f, -bb - 0.115f, -0.12f, -bb - 0.175f,
            0.08f, -bb - 0.175f, 0.27f, -bb - 0.10f, 0.50f, -bb - 0.075f, 0.50f, -bb
        )
        p.color = shade(body, 0.72f)
        cv.drawRect(-0.5f * u, (-bb - 0.03f) * u, 0.5f * u, -bb * u, p)
        p.color = lerpC(0x9CC0E0, 0x1B2236, night)
        poly(
            cv, p, path, u,
            -0.14f, -bb - 0.12f, -0.09f, -bb - 0.16f, 0.06f, -bb - 0.16f, 0.19f, -bb - 0.10f
        )
        p.color = shade(body, 0.8f)
        cv.drawRect(-0.52f * u, (-bb - 0.125f) * u, -0.43f * u, (-bb - 0.105f) * u, p)
        wheel(cv, p, -0.30f * u, -rr * u, rr * u)
        wheel(cv, p, 0.30f * u, -rr * u, rr * u)
        p.color = lerpC(0xFFF3C0, 0xFFFFFF, night)
        cv.drawRect(0.43f * u, (-bb - 0.08f) * u, 0.5f * u, (-bb - 0.065f) * u, p)
        p.color = lerpC(0xB71C1C, 0xFF3B30, night)
        cv.drawRect(-0.5f * u, (-bb - 0.08f) * u, -0.47f * u, (-bb - 0.05f) * u, p)
        glow(cv, p, path, u, night, 0.5f, -bb - 0.07f, -0.5f, -bb - 0.065f)
    }

    private fun superbike(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, night: Float) {
        val rr = 0.16f
        val wx = 0.36f
        wheel(cv, p, -wx * u, -rr * u, rr * u)
        wheel(cv, p, wx * u, -rr * u, rr * u)
        fill(p, body)
        poly(cv, p, path, u, -0.30f, -0.18f, -0.20f, -0.36f, 0.10f, -0.38f, 0.30f, -0.22f, 0.18f, -0.15f, -0.10f, -0.15f)
        poly(cv, p, path, u, -0.46f, -0.30f, -0.20f, -0.36f, -0.28f, -0.22f)
        stroke(p, 0.035f * u, 0xFF2A2D38.toInt())
        cv.drawLine(0.26f * u, -0.26f * u, 0.35f * u, -rr * u, p)
        stroke(p, 0.09f * u, 0xFF202530.toInt())
        cv.drawLine(-0.06f * u, -0.37f * u, 0.06f * u, -0.58f * u, p)
        p.strokeWidth = 0.045f * u
        cv.drawLine(0.05f * u, -0.54f * u, 0.25f * u, -0.40f * u, p)
        fill(p, 0xFFF2F2F2.toInt())
        cv.drawCircle(0.10f * u, -0.66f * u, 0.055f * u, p)
        p.color = lerpC(0xFFF3C0, 0xFFFFFF, night)
        cv.drawCircle(0.30f * u, -0.30f * u, 0.03f * u, p)
        glow(cv, p, path, u, night, 0.32f, -0.30f, -0.46f, -0.30f)
    }

    private fun bicycle(cv: Canvas, p: Paint, path: Path, u: Float, body: Int, night: Float) {
        val rr = 0.15f
        val wx = 0.36f
        stroke(p, 0.03f * u, 0xFF1E212B.toInt())
        cv.drawCircle(-wx * u, -rr * u, rr * u, p)
        cv.drawCircle(wx * u, -rr * u, rr * u, p)
        p.color = body
        cv.drawLine(-wx * u, -rr * u, -0.08f * u, -0.32f * u, p)
        cv.drawLine(-0.08f * u, -0.32f * u, 0.22f * u, -0.32f * u, p)
        cv.drawLine(0.22f * u, -0.32f * u, wx * u, -rr * u, p)
        cv.drawLine(-wx * u, -rr * u, 0.02f * u, -rr * u, p)
        cv.drawLine(0.02f * u, -rr * u, 0.22f * u, -0.32f * u, p)
        stroke(p, 0.06f * u, 0xFF2B3A55.toInt())
        cv.drawLine(-0.08f * u, -0.34f * u, 0.04f * u, -0.58f * u, p)
        p.strokeWidth = 0.035f * u
        cv.drawLine(0.04f * u, -0.55f * u, 0.22f * u, -0.34f * u, p)
        cv.drawLine(-0.08f * u, -0.34f * u, 0.04f * u, -0.20f * u, p)
        cv.drawLine(0.04f * u, -0.20f * u, 0.02f * u, -0.15f * u, p)
        fill(p, body)
        cv.drawCircle(0.07f * u, -0.66f * u, 0.05f * u, p)
        p.color = lerpC(0xFFF3C0, 0xFFFFFF, night)
        cv.drawCircle(0.24f * u, -0.30f * u, 0.022f * u, p)
        glow(cv, p, path, u, night, 0.26f, -0.30f, -0.40f, -0.20f)
    }
}
