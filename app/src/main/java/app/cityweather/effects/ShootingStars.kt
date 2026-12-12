package app.cityweather.effects

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import app.cityweather.Gfx.OPAQUE
import app.cityweather.Gfx.withA
import kotlin.math.max

/**
 * Stelle cadenti occasionali nelle notti abbastanza limpide.
 *
 * Una alla volta, con intervalli casuali; durante gli sciami meteorici
 * ([meteorMultiplier] > 1) gli intervalli si accorciano. Lo stato è tenuto
 * qui dentro: il renderer chiama solo [draw] a ogni frame.
 */
class ShootingStars(seed: Long = 97L) {

    private val random = java.util.Random(seed)
    private var nextAt = -1f
    private var startAt = -10f
    private var duration = 1f
    private var x0 = 0f
    private var y0 = 0f
    private var vx = 0f
    private var vy = 0f

    fun draw(
        cv: Canvas,
        p: Paint,
        width: Float,
        skyBottom: Float,
        t: Float,
        night: Float,
        cover: Float,
        quality: Float,
        meteorMultiplier: Float,
        dens: Float
    ) {
        val visibility = night * (1f - cover * 1.35f) * (0.45f + 0.55f * quality)
        if (nextAt < 0f) nextAt = t + nextInterval(meteorMultiplier)

        if (t >= nextAt) {
            if (visibility > 0.25f) {
                spawn(width, skyBottom, t)
            }
            nextAt = t + if (visibility > 0.25f) nextInterval(meteorMultiplier) else 6f
        }

        val age = t - startAt
        if (age < 0f || age > duration || visibility <= 0.03f) return

        val k = age / duration
        val fade = (1f - k) * minOf(1f, k * 6f) * visibility
        val hx = x0 + vx * age
        val hy = y0 + vy * age
        val tail = 0.16f + 0.10f * (1f - k)
        val tx = hx - vx * tail
        val ty = hy - vy * tail

        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = max(1.2f, 2.2f * dens)
        p.color = OPAQUE
        p.shader = LinearGradient(
            tx, ty, hx, hy,
            withA(0xBFD8FF, 0f), withA(0xFFFFFF, 0.95f * fade),
            Shader.TileMode.CLAMP
        )
        cv.drawLine(tx, ty, hx, hy, p)
        p.shader = null
        p.style = Paint.Style.FILL
        p.color = withA(0xFFFFFF, fade)
        cv.drawCircle(hx, hy, max(1.4f, 2.6f * dens), p)
    }

    private fun spawn(width: Float, skyBottom: Float, t: Float) {
        startAt = t
        duration = 0.75f + random.nextFloat() * 0.55f
        val leftToRight = random.nextBoolean()
        x0 = width * (if (leftToRight) 0.08f + random.nextFloat() * 0.45f
                      else 0.47f + random.nextFloat() * 0.45f)
        y0 = skyBottom * (0.06f + random.nextFloat() * 0.30f)
        val speed = width * (0.42f + random.nextFloat() * 0.30f)
        vx = if (leftToRight) speed else -speed
        vy = speed * (0.34f + random.nextFloat() * 0.22f)
    }

    private fun nextInterval(meteorMultiplier: Float): Float {
        val base = 16f + random.nextFloat() * 30f
        return max(3.5f, base / meteorMultiplier.coerceAtLeast(1f))
    }
}
