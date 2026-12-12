package app.cityweather.effects

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import app.cityweather.Gfx.OPAQUE
import app.cityweather.Gfx.withA
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * Disegna la Luna con la fase reale: falce, quarti, gibbosa e piena.
 *
 * Convenzione dell'emisfero nord: nella fase crescente la parte illuminata è
 * a destra, in quella calante a sinistra. Il terminatore è un semiellisse
 * la cui larghezza segue il coseno della fase.
 */
object MoonRenderer {

    fun draw(
        cv: Canvas,
        p: Paint,
        path: Path,
        rf: RectF,
        cx: Float,
        cy: Float,
        radius: Float,
        phase: Float,
        alpha: Float,
        warmTint: Boolean = false
    ) {
        if (alpha <= 0.01f || radius <= 0f) return
        val ph = ((phase % 1f) + 1f) % 1f
        val illumination = Astronomy.moonIllumination(ph)

        // Alone: più luminoso verso la luna piena.
        p.style = Paint.Style.FILL
        p.color = OPAQUE
        val glowColor = if (warmTint) 0xFFB070 else 0xBFD0FF
        val glowRadius = radius * 3.6f
        p.shader = RadialGradient(
            cx, cy, glowRadius,
            withA(glowColor, alpha * (0.05f + 0.20f * illumination)),
            withA(glowColor, 0f), Shader.TileMode.CLAMP
        )
        cv.drawCircle(cx, cy, glowRadius, p)
        p.shader = null

        // Disco in ombra appena visibile (luce cinerea), poi la parte illuminata.
        p.color = withA(0x565A72, alpha * 0.45f)
        cv.drawCircle(cx, cy, radius, p)

        val litPath = litRegion(path, rf, cx, cy, radius, ph)
        val litColor = if (warmTint) 0xF0C9A0 else 0xC9CCDA
        p.color = withA(litColor, alpha)
        cv.drawPath(litPath, p)

        // Crateri solo sulla parte illuminata.
        if (illumination > 0.18f) {
            cv.save()
            cv.clipPath(litPath)
            p.color = withA(0x7C7E94, alpha * 0.38f)
            cv.drawCircle(cx - radius * 0.27f, cy - radius * 0.18f, radius * 0.18f, p)
            cv.drawCircle(cx + radius * 0.22f, cy + radius * 0.24f, radius * 0.14f, p)
            cv.drawCircle(cx + radius * 0.05f, cy - radius * 0.42f, radius * 0.10f, p)
            cv.restore()
        }
        p.shader = null
    }

    /**
     * Percorso della regione illuminata: semicerchio esterno sul lato giusto
     * più semiellisse del terminatore che torna dal basso verso l'alto.
     */
    private fun litRegion(
        path: Path,
        rf: RectF,
        cx: Float,
        cy: Float,
        r: Float,
        phase: Float
    ): Path {
        val waxing = phase < 0.5f
        val terminatorRx = (r * abs(cos(2.0 * PI * phase))).toFloat().coerceAtLeast(0.01f)
        path.reset()
        // Semicerchio esterno: crescente a destra, calante a sinistra.
        rf.set(cx - r, cy - r, cx + r, cy + r)
        path.arcTo(rf, -90f, if (waxing) 180f else -180f, true)
        // Terminatore dal basso verso l'alto. Il segno dello sweep decide se
        // l'ellisse sporge verso il lato illuminato (falce) o verso l'ombra
        // (gibbosa).
        val crescent = phase < 0.25f || phase > 0.75f
        val sweep = when {
            waxing && crescent -> -180f
            waxing -> 180f
            crescent -> 180f
            else -> -180f
        }
        rf.set(cx - terminatorRx, cy - r, cx + terminatorRx, cy + r)
        path.arcTo(rf, 90f, sweep, false)
        path.close()
        return path
    }
}
