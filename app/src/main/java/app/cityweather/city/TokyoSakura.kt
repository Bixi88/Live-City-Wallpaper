package app.cityweather.city

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import app.cityweather.Gfx.lerpC
import app.cityweather.Gfx.withA
import app.cityweather.SceneRenderer

// Ciliegi sempre in fiore: indipendenti dalla stagione.
// Posizioni (ph): rari a Shinjuku/Akihabara, fitti a Hozomon e sul lungomare.
private val SAKURA_PH = floatArrayOf(
    0.045f, 0.155f, 0.235f, 0.295f, 0.335f, 0.355f, 0.371f,
    0.408f, 0.422f, 0.435f, 0.447f, 0.461f, 0.475f, 0.489f, 0.499f
)
private const val SAKURA_BW = 560
private const val SAKURA_BH = 420
private val sakuraPaint = Paint(Paint.FILTER_BITMAP_FLAG)
private var sakuraDay: Array<Bitmap>? = null
private var sakuraNight: Array<Bitmap>? = null

private fun buildSakura(variant: Int, lit: Boolean): Bitmap {
    val bmp = Bitmap.createBitmap(SAKURA_BW, SAKURA_BH, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    // Stesso seme per giorno e notte: la forma coincide nella dissolvenza.
    val r = java.util.Random(7100L + variant)
    p.color = 0xFF3A2628.toInt()
    p.strokeCap = Paint.Cap.ROUND
    p.strokeWidth = 24f
    c.drawLine(280f, 418f, 270f + variant * 9f, 270f, p)
    p.strokeWidth = 12f
    c.drawLine(275f, 310f, 140f - variant * 12f, 210f, p)
    c.drawLine(275f, 290f, 420f + variant * 12f, 190f, p)
    c.drawLine(272f, 280f, 260f + variant * 25f, 110f, p)
    val tones = if (lit) intArrayOf(0xD98BB0, 0xFFC4DC, 0xFFF0F6) else intArrayOf(0xC9648A, 0xEE9BB8, 0xFFD3E0)
    for (tone in 0 until 3) {
        for (k in 0 until 34) {
            val a = r.nextFloat() * 6.2832f
            val d = kotlin.math.sqrt(r.nextFloat())
            val cx = 280f + kotlin.math.cos(a) * d * 225f
            // Di notte la luce arriva dal basso, di giorno dall'alto.
            val shift = (tone - 1) * (if (lit) 16f else -16f)
            val cy = 160f + kotlin.math.sin(a) * d * 105f + shift
            p.color = withA(tones[tone], 0.90f)
            for (j in 0 until 30 - tone * 7) {
                c.drawCircle(
                    cx + (r.nextFloat() - 0.5f) * 90f,
                    cy + (r.nextFloat() - 0.5f) * 62f,
                    4f + r.nextFloat() * (8f - tone * 1.5f), p
                )
            }
        }
    }
    return bmp
}

/** Un albero con la base del tronco in (x, base). */
internal fun SceneRenderer.tokyoDrawCherry(cv: Canvas, x: Float, base: Float, w: Float, variant: Int) {
    val day = sakuraDay ?: Array(3) { buildSakura(it, false) }.also { sakuraDay = it }
    val lit = sakuraNight ?: Array(3) { buildSakura(it, true) }.also { sakuraNight = it }
    val h = w * SAKURA_BH / SAKURA_BW
    rf.set(x - w * 0.5f, base - h, x + w * 0.5f, base)
    sakuraPaint.alpha = 255
    cv.drawBitmap(day[variant], null, rf, sakuraPaint)
    if (night > 0.02f) {
        sakuraPaint.alpha = (night.coerceIn(0f, 1f) * 255f).toInt()
        cv.drawBitmap(lit[variant], null, rf, sakuraPaint)
    }
}

/** Fila sul marciapiede e sul lungomare, con la parallasse degli arredi. */
internal fun SceneRenderer.tokyoDrawCherryRow(cv: Canvas) {
    for (i in SAKURA_PH.indices) {
        val ph = SAKURA_PH[i]
        val x = tokyoScreenX(ph, 0.30f)
        val coast = ph >= TokyoPhases.OLD_TOWN_END
        val dense = ph > 0.32f
        val w = W * (if (coast) 0.30f else if (dense) 0.36f else 0.28f)
        if (x < -w || x > W + w) continue
        val v = i % 3
        if (coast) {
            val bank = baseY - H * 0.045f
            // Riflesso: stessa chioma capovolta e schiacciata sull'acqua.
            cv.save()
            cv.scale(1f, -0.42f, x, bank)
            tokyoDrawCherry(cv, x, bank, w, v)
            cv.restore()
            p.shader = null
            p.color = withA(lerpC(0x3E6A48, 0x1E3438, night), 1f)
            rf.set(x - W * 0.10f, bank - H * 0.004f, x + W * 0.10f, bank + H * 0.005f)
            cv.drawOval(rf, p)
            tokyoDrawCherry(cv, x, bank, w, v)
        } else {
            tokyoDrawCherry(cv, x, roadY + H * 0.004f, w, v)
        }
        if (dense && night > 0.06f) {
            val base = if (coast) baseY - H * 0.045f else roadY
            tokyoSoftGlow(cv, x, base - w * 0.22f, w * 0.48f, 0xFFB0D0, 0.22f * night)
            tokyoSoftGlow(cv, x, base, w * 0.20f, 0xFFE0B0, 0.35f * night)
        }
    }
}
