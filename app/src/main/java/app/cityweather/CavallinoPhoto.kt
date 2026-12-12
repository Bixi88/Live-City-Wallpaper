package app.cityweather

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.Path
import android.graphics.RectF
import android.util.Base64

/**
 * "Cavallino" (Ferrari F40) dalla foto di reference: l'auto NON è vettorializzata ma è la foto stessa, ritagliata dallo sfondo
 * (bordo decontaminato dal bianco, bordo interno leggermente scuro per integrarla nella scena), quindi identica all'originale.
 * Coordinate: gx()/gy() portano i pixel della foto originale (1344x756) in unità u: origine al centro della vettura, a terra;
 * fronte verso +x; y negativa = alto.
 * Le ruote della foto sono cancellate (passaruota scuro): le disegna Cars.wheelCav come cerchi perfetti con razze che
 * ruotano attorno al mozzo, perché nell'immagine le ruote sono leggermente ellittiche e un disco ritagliato girerebbe storto.
 * Il colore si cambia ricolorando solo le tinte rosse della carrozzeria (vetri, gomme, cerchioni e fanali restano com'erano),
 * con una rampa ombra / tinta piena / riflesso per colori pieni e brillanti.
 */
object CavallinoPhoto {
    const val S = 1172f         // lunghezza dell'auto in pixel della foto (muso - coda)
    const val CX = 670f
    const val GY = 537f         // linea di terra
    const val BX0 = 82f         // riquadro della foto ritagliata (pixel originali)
    const val BY0 = 216f
    const val BX1 = 1258f
    const val BY1 = 539f
    fun gx(px: Float) = (px - CX) / S
    fun gy(py: Float) = (py - GY) / S

    val rearX = gx(313f)          // centro del cerchione posteriore
    val rearY = gy(455f)
    val rearR = 82f / S          // raggio gomma
    val frontX = gx(998f)         // centro del cerchione anteriore
    val frontY = gy(455f)
    val frontR = 82f / S
    val fx = gx(1225f)           // faro anteriore
    val fy = gy(385f)
    val rx = gx(95f)             // fanale posteriore
    val ry = gy(360f)
    val nose = gx(1256f)         // punto più avanzato del muso

    val bodyRect = RectF(gx(BX0), gy(BY0), gx(BX1), gy(BY1))

    private const val D_SIL = "588.0,217.0,663.0,218.0,723.0,226.0,887.0,297.0,912.0,302.0,932.0,302.0,967.0,314.0,1042.0,330.0,1097.0,347.0,1142.0,365.0,1191.0,390.0,1215.0,405.0,1239.0,425.0,1242.0,429.0,1247.0,479.0,1257.0,490.0,1255.0,495.0,1251.0,499.0,1236.0,502.0,1136.0,508.0,1106.0,508.0,1097.0,503.0,1087.0,502.0,1058.0,525.0,1033.0,535.0,1013.0,539.0,983.0,539.0,963.0,535.0,938.0,525.0,921.0,513.0,906.0,497.0,896.0,498.0,888.0,505.0,878.0,507.0,493.0,505.0,433.0,511.0,420.0,503.0,405.0,502.0,385.0,519.0,350.0,535.0,300.0,539.0,280.0,536.0,255.0,527.0,232.0,512.0,211.0,488.0,191.0,494.0,106.0,473.0,97.0,466.0,94.0,451.0,86.0,341.0,88.0,261.0,91.0,236.0,94.0,232.0,159.0,229.0,209.0,233.0,218.0,240.0,243.0,282.0,478.0,226.0"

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
        "ecAAAAAAAA==",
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

    /** Peso 0..1 di ogni pixel come "vernice rossa della carrozzeria" (tinta arancio satura): solo questi pixel vengono ricolorati. */
    private val wgt: FloatArray by lazy {
        val a = pix
        val hsv = FloatArray(3)
        FloatArray(a.size) { i ->
            val px = a[i]
            if ((px ushr 24) == 0) 0f else {
                Color.colorToHSV(px, hsv)
                val h = hsv[0]
                val s = hsv[1]
                maxOf(((h - 342f) / 8f).coerceIn(0f, 1f), ((16f - h) / 8f).coerceIn(0f, 1f)) * ((s - 0.30f) / 0.20f).coerceIn(0f, 1f)
            }
        }
    }

    private var cur: Bitmap? = null
    private var curFor = -1

    /**
     * Foto dell'auto ricolorata con `rgb` (0xRRGGBB); l'ultima versione viene tenuta in cache.
     * La vernice rossa viene ruotata in tinta HSV conservando saturazione e luminosità originali (ombre e riflessi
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
