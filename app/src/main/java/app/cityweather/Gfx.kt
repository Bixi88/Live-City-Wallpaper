package app.cityweather

import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode

object Gfx {
    val ADD = PorterDuffXfermode(PorterDuff.Mode.ADD)
    const val OPAQUE: Int = -0x1000000

    fun lerpC(a: Int, b: Int, t: Float): Int {
        val k = if (t < 0f) 0f else if (t > 1f) 1f else t
        val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt()
        val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt()
        val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt()
        return Color.rgb(r, g, bl)
    }

    fun gray(c: Int): Int {
        val l = (0.3f * Color.red(c) + 0.59f * Color.green(c) + 0.11f * Color.blue(c)).toInt()
        return Color.rgb(l, l, l)
    }

    fun withA(c: Int, a: Float): Int {
        val k = if (a < 0f) 0f else if (a > 1f) 1f else a
        return Color.argb((k * 255f).toInt(), Color.red(c), Color.green(c), Color.blue(c))
    }

    fun shade(c: Int, k: Float): Int {
        val r = (Color.red(c) * k).toInt().coerceIn(0, 255)
        val g = (Color.green(c) * k).toInt().coerceIn(0, 255)
        val b = (Color.blue(c) * k).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    fun op(v: Int): Int = Color.rgb(Color.red(v), Color.green(v), Color.blue(v))

    fun fmod(a: Float, m: Float): Float {
        val r = a % m
        return if (r < 0f) r + m else r
    }
}
