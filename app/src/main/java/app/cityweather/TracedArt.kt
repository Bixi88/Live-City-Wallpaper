package app.cityweather

import android.graphics.Path

/**
 * Auto vettorializzate da un'illustrazione (sagoma + zone di colore): vedi CavallinoArt e BeastArt.
 * Tutte le coordinate sono in unità u, origine al centro della vettura, a terra; fronte verso +x.
 * kind dei livelli: 0 = carrozzeria (si scurisce di notte), 1 = vetri/riflessi chiari, 2 = scuri/neutri.
 */
interface TracedArt {
    val sil: Path
    val layers: Array<Path>
    val silRgb: Int
    val layerRgb: IntArray
    val layerKind: IntArray
    val fx: Float      // faro anteriore
    val fy: Float
    val rx: Float      // fanale posteriore
    val ry: Float
    val nose: Float    // punto più avanzato del muso
    val rearX: Float   // ruote: centro e raggio della gomma (u)
    val rearY: Float
    val rearR: Float
    val frontX: Float
    val frontY: Float
    val frontR: Float
}
