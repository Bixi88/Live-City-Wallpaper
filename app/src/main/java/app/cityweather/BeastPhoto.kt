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
 * Le ruote della foto sono cancellate (passaruota scuro): le disegna Cars.wheelBeast come cerchi perfetti con razze che
 * ruotano attorno al mozzo, perché nell'immagine le ruote sono leggermente ellittiche e un disco ritagliato girerebbe storto.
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

    val rearX = gx(308f)          // centro del cerchione posteriore
    val rearY = gy(481f)
    val rearR = 92f / S          // raggio gomma
    val frontX = gx(1053f)        // centro del cerchione anteriore
    val frontY = gy(481f)
    val frontR = 92f / S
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



    private fun decode(parts: Array<String>): Bitmap {
        val bytes = Base64.decode(parts.joinToString(""), Base64.DEFAULT)
        val o = BitmapFactory.Options()
        o.inScaled = false
        o.inPreferredConfig = Bitmap.Config.ARGB_8888
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    }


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

    /**
     * Foto dell'auto ricolorata con `rgb` (0xRRGGBB); l'ultima versione viene tenuta in cache.
     * La vernice arancio viene ruotata in tinta HSV conservando saturazione e luminosità originali (ombre e riflessi
     * restano quelli della foto, i colori restano pieni: arancio vivo, rosso rosso e non rosa).
     * Nero e bianco/argento sono casi speciali: desaturano la vernice e ne comprimono la luminosità in basso/alto.
     */
    fun body(rgb: Int): Bitmap {
        val c = rgb and 0xFFFFFF
        val b0 = cur
        if (b0 != null && curFor == c) return b0
        val w = src.width
        val h = src.height
        val b = b0 ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val thsv = FloatArray(3)
        Color.colorToHSV(c or Gfx.OPAQUE, thsv)
        val th = thsv[0]
        val ts = thsv[1]
        val tv = thsv[2]
        val hsv = FloatArray(3)
        val a = pix
        val ww = wgt
        val out = IntArray(a.size)
        for (i in a.indices) {
            val px = a[i]
            var wt = ww[i]
            if (wt <= 0f) {
                out[i] = px
                continue
            }
            Color.colorToHSV(px, hsv)
            if (ts > 0.2f) {
                // colore pieno: stessa saturazione/luminosità della foto, tinta del colore scelto
                hsv[0] = th
                hsv[1] = (hsv[1] * (ts / 0.95f)).coerceIn(0f, 1f)
                hsv[2] = (hsv[2] * (0.82f + 0.18f * tv)).coerceIn(0f, 1f)
            } else if (tv < 0.3f) {
                // nero vero: desatura e schiaccia la luminosità in basso, lasciando solo le ombre
                wt = (wt * 1.7f).coerceAtMost(1f)
                hsv[1] *= 0.05f
                hsv[2] = 0.02f + 0.16f * hsv[2] * hsv[2]
            } else {
                // bianco e argento: desatura e alza la luminosità
                wt = (wt * 1.7f).coerceAtMost(1f)
                hsv[1] *= 0.07f
                hsv[2] = ((0.30f + 0.70f * tv) * 0.45f + 0.58f * hsv[2]).coerceIn(0f, 1f)
            }
            val nc = Color.HSVToColor(hsv)
            val pr = (px shr 16) and 255
            val pg = (px shr 8) and 255
            val pb = px and 255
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
