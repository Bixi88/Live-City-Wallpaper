package app.cityweather

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.Path
import android.graphics.RectF
import android.util.Base64

/**
 * "Beast" (Lotus Exige S2) dalla foto di reference: l'auto NON è vettorializzata ma è la foto stessa, ritagliata dallo sfondo
 * (bordo decontaminato dal bianco, bordo interno leggermente scuro per integrarla nella scena), quindi identica all'originale.
 * Coordinate: gx()/gy() portano i pixel della foto originale (1344x756) in unità u: origine al centro della vettura, a terra;
 * fronte verso +x; y negativa = alto.
 * I cerchioni sono due dischi ritagliati dalla foto e fatti ruotare al posto delle ruote statiche: ogni disco è ritagliato esattamente
 * attorno al centro reale del cerchione (misurato su anello esterno, bordo interno, mozzo e bulloni) e la foto ha le ruote statiche
 * cancellate, quindi il cerchione gira senza ballare e senza "fantasmi" sotto.
 * Il colore si cambia ricolorando solo le tinte arancio della carrozzeria (vetri, gomme, cerchioni e fanali restano com'erano),
 * con una rampa ombra / tinta piena / riflesso per colori pieni e brillanti.
 */
object BeastPhoto {
    const val S = 1140f         // lunghezza dell'auto in pixel della foto (muso - coda)
    const val CX = 671f
    const val GY = 575f         // linea di terra
    const val BX0 = 99f         // riquadro della foto ritagliata (pixel originali)
    const val BY0 = 197f
    const val BX1 = 1244f
    const val BY1 = 577f
    fun gx(px: Float) = (px - CX) / S
    fun gy(py: Float) = (py - GY) / S

    val rearX = gx(305f)          // centro del cerchione posteriore
    val rearY = gy(482f)
    val rearR = 93f / S          // raggio gomma
    val frontX = gx(1055f)        // centro del cerchione anteriore
    val frontY = gy(482f)
    val frontR = 93f / S
    const val RIM_HALF = 68f / S   // mezzo lato del quadrato dei cerchioni
    val fx = gx(1170f)           // faro anteriore
    val fy = gy(365f)
    val rx = gx(140f)            // fanale posteriore
    val ry = gy(330f)
    val nose = gx(1241f)         // punto più avanzato del muso

    val bodyRect = RectF(gx(BX0), gy(BY0), gx(BX1), gy(BY1))

    private const val D_SIL = "616.8,198.3,672.8,199.5,738.9,208.4,749.1,212.3,749.1,227.5,906.9,308.8,917.0,307.6,937.4,312.7,962.8,327.9,973.0,330.4,1023.9,331.7,1100.2,340.6,1104.1,344.4,1139.7,357.1,1230.0,423.2,1232.5,433.4,1224.9,448.6,1227.5,484.2,1237.6,489.3,1240.2,494.4,1238.9,519.8,1228.7,523.6,1157.5,532.5,1132.0,532.5,1119.3,523.6,1109.1,522.4,1083.7,552.9,1063.3,564.3,1043.0,570.6,1012.5,570.6,992.1,565.6,937.4,535.1,924.7,523.6,920.9,538.9,915.8,538.9,909.4,528.7,904.3,527.4,420.9,530.0,415.8,528.7,414.5,523.6,395.4,538.9,380.2,544.0,344.5,565.6,303.8,571.9,283.5,569.4,263.1,561.7,242.8,547.8,221.1,521.1,216.0,518.5,205.9,518.5,202.1,522.4,191.9,521.1,141.0,508.4,132.1,500.7,124.4,485.5,119.4,465.2,134.6,465.2,133.3,460.1,119.4,452.5,118.1,447.4,119.4,437.2,127.0,429.6,127.0,424.5,118.1,410.5,114.3,374.9,114.3,359.7,123.2,339.3,124.4,329.2,123.2,313.9,116.8,298.7,121.9,289.8,127.0,288.5,142.3,288.5,167.7,294.9,167.7,289.8,152.4,269.4,142.3,268.2,133.3,261.8,116.8,238.9,102.8,228.8,101.5,223.7,106.6,221.1,132.1,221.1,177.9,231.3,186.8,226.2,242.8,238.9,251.7,245.3,255.5,260.5,252.9,265.6,247.8,268.2,217.3,269.4,235.1,282.2,326.7,249.1,438.7,219.9,555.7,202.1"

    val sil: Path by lazy {
        val path = Path()
        val n = D_SIL.split(',')
        var i = 0
        while (i + 1 < n.size) {
            val x = gx(n[i].toFloat())
            val y = gy(n[i + 1].toFloat())
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            i += 2
        }
        path.close()
        path
    }

    private val D_BODY = arrayOf(
        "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",
    )

    private val D_RIM_REAR = arrayOf(
        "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",
    )

    private val D_RIM_FRONT = arrayOf(
        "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",
    )

    private fun decode(parts: Array<String>): Bitmap {
        val bytes = Base64.decode(parts.joinToString(""), Base64.DEFAULT)
        val o = BitmapFactory.Options()
        o.inScaled = false
        o.inPreferredConfig = Bitmap.Config.ARGB_8888
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    }

    val rimRear: Bitmap by lazy { decode(D_RIM_REAR) }
    val rimFront: Bitmap by lazy { decode(D_RIM_FRONT) }

    private val src: Bitmap by lazy { decode(D_BODY) }
    private val pix: IntArray by lazy {
        val a = IntArray(src.width * src.height)
        src.getPixels(a, 0, src.width, 0, 0, src.width, src.height)
        a
    }

    /** Peso 0..1 di ogni pixel come "vernice arancio della carrozzeria" (tinta arancio satura): solo questi pixel vengono ricolorati. */
    private val wgt: FloatArray by lazy {
        val a = pix
        val hsv = FloatArray(3)
        FloatArray(a.size) { i ->
            val px = a[i]
            if ((px ushr 24) == 0) 0f else {
                Color.colorToHSV(px, hsv)
                val h = hsv[0]
                val s = hsv[1]
                ((h - 4f) / 6f).coerceIn(0f, 1f) * ((43f - h) / 8f).coerceIn(0f, 1f) * ((s - 0.25f) / 0.20f).coerceIn(0f, 1f)
            }
        }
    }

    private var cur: Bitmap? = null
    private var curFor = -1

    /** Rampa 0..255 (valore della foto -> colore) per il colore scelto: ombra, fiancata, tinta piena, riflesso. */
    private fun ramp(c: Int): IntArray {
        val hsv = FloatArray(3)
        Color.colorToHSV(c or Gfx.OPAQUE, hsv)
        val th = hsv[0]
        val ts = hsv[1]
        val tv = hsv[2]
        val t = floatArrayOf(Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
        val st = Array(4) { FloatArray(3) }
        if (ts > 0.2f) {
            // colore pieno: ombre della stessa tinta (un po' più calde per giallo/arancio, così non diventano oliva)
            val warm = th > 29f && th < 72f
            val hh = if (warm) th - 9f else th
            fun sh(kd: Float, sb: Float, o: FloatArray) {
                val col = Color.HSVToColor(floatArrayOf(hh, (ts * sb).coerceAtMost(1f), tv * kd))
                o[0] = Color.red(col) / 255f
                o[1] = Color.green(col) / 255f
                o[2] = Color.blue(col) / 255f
            }
            sh(0.12f, 1.00f, st[0])
            sh(0.56f, 1.10f, st[1])
            for (i in 0..2) {
                st[2][i] = t[i]
                st[3][i] = t[i] + (1f - t[i]) * 0.45f
            }
        } else if (tv < 0.3f) {
            // nero: base profonda con riflessi grigi
            for (i in 0..2) {
                st[0][i] = t[i] * 0.4f
                st[1][i] = t[i]
                st[2][i] = (t[i] + 0.10f).coerceAtMost(1f)
                st[3][i] = (t[i] + 0.55f).coerceAtMost(1f)
            }
        } else {
            // bianco e argento: tono chiaro anche nelle zone d'ombra
            for (i in 0..2) {
                st[0][i] = t[i] * 0.30f
                st[1][i] = t[i] * 0.74f
                st[2][i] = t[i]
                st[3][i] = t[i] + (1f - t[i]) * 0.65f
            }
        }
        val xs = floatArrayOf(0.08f * 255f, 0.28f * 255f, 0.58f * 255f, 0.84f * 255f)
        val lut = IntArray(256)
        for (v in 0..255) {
            val x = v.toFloat().coerceIn(xs[0], xs[3])
            var k = 0
            while (k < 2 && x > xs[k + 1]) k++
            val f = ((x - xs[k]) / (xs[k + 1] - xs[k])).coerceIn(0f, 1f)
            val r = ((st[k][0] + (st[k + 1][0] - st[k][0]) * f) * 255f + 0.5f).toInt().coerceIn(0, 255)
            val g = ((st[k][1] + (st[k + 1][1] - st[k][1]) * f) * 255f + 0.5f).toInt().coerceIn(0, 255)
            val bl = ((st[k][2] + (st[k + 1][2] - st[k][2]) * f) * 255f + 0.5f).toInt().coerceIn(0, 255)
            lut[v] = Color.rgb(r, g, bl)
        }
        return lut
    }

    /** Foto dell'auto ricolorata con `rgb` (0xRRGGBB); l'ultima versione viene tenuta in cache. */
    fun body(rgb: Int): Bitmap {
        val c = rgb and 0xFFFFFF
        val b0 = cur
        if (b0 != null && curFor == c) return b0
        val w = src.width
        val h = src.height
        val b = b0 ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val lut = ramp(c)
        val a = pix
        val ww = wgt
        val out = IntArray(a.size)
        for (i in a.indices) {
            val px = a[i]
            val wt = ww[i]
            if (wt <= 0f) {
                out[i] = px
                continue
            }
            val pr = (px shr 16) and 255
            val pg = (px shr 8) and 255
            val pb = px and 255
            val v = if (pr > pg) (if (pr > pb) pr else pb) else (if (pg > pb) pg else pb)
            val nc = lut[v]
            val r = (pr * (1f - wt) + ((nc shr 16) and 255) * wt).toInt()
            val g = (pg * (1f - wt) + ((nc shr 8) and 255) * wt).toInt()
            val bl = (pb * (1f - wt) + (nc and 255) * wt).toInt()
            out[i] = (px and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or bl
        }
        b.setPixels(out, 0, w, 0, 0, w, h)
        cur = b
        curFor = c
        return b
    }

    private val nightFilters = arrayOfNulls<LightingColorFilter>(33)

    /** Filtro notte (stesso scurimento delle altre auto: -40% di luminosità e un velo blu). */
    fun nightFilter(nt: Float): LightingColorFilter {
        val i = (nt.coerceIn(0f, 1f) * 32f + 0.5f).toInt()
        val f0 = nightFilters[i]
        if (f0 != null) return f0
        val t = i / 32f
        val m = ((1f - 0.40f * t) * (1f - 0.12f * t) * 255f).toInt().coerceIn(0, 255)
        val mul = (m shl 16) or (m shl 8) or m
        val add = ((51 * 0.12f * t).toInt() shl 16) or ((64 * 0.12f * t).toInt() shl 8) or (106 * 0.12f * t).toInt()
        val f = LightingColorFilter(mul, add)
        nightFilters[i] = f
        return f
    }
}
