package app.cityweather.city

import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * Giro di Tokyo in coordinate del mondo, con lo stesso metodo di Salerno.
 *
 * Il giro è lungo [TOKYO_LOOP] larghezze di schermo percorse dalla strada.
 * Ogni zona è una frazione `ph` del giro (0..1): gli edifici vengono
 * generati una sola volta, con seed fissi, solo nelle zone in cui la città
 * esiste. Nella zona mare non viene generato nessun edificio, in nessun
 * livello. Altezza, larghezza e opacità di un edificio non dipendono mai
 * da dove si trova sullo schermo: esiste nel mondo e basta.
 */
internal object TokyoPhases {

    /** Lunghezza del giro in larghezze di schermo alla velocità della strada. */
    const val TOKYO_LOOP = 44f

    /**
     * Offset iniziale in larghezze di strada: la scena parte in piena
     * Shinjuku (ph = 0.05), non a un confine di zona.
     */
    const val START_WIDTHS = 2.2f

    // Fattori di parallasse vicini tra loro: così il tratto di mare resta
    // vuoto in tutti i livelli mentre passa l'isola.
    const val FAR_F = 0.13f
    const val MID_F = 0.16f
    const val NEAR_F = 0.20f

    // Confini delle zone, frazioni del giro.
    const val SHINJUKU_END = 0.20f
    const val AKIHABARA_END = 0.34f
    const val OLD_TOWN_END = 0.44f
    const val COAST_OUT_END = 0.50f
    const val SEA_END = 0.74f
    const val COAST_IN_END = 0.80f

    /** Centro dell'isola, in mezzo alla zona mare. */
    const val ISLAND_PH = 0.62f

    /** Larghezza del mare in larghezze di strada: 0.24 × 44 = 10.56. */
    val SEA_WIDTHS: Float get() = (SEA_END - COAST_OUT_END) * TOKYO_LOOP

    enum class Zone {
        SHINJUKU, AKIHABARA, OLD_TOWN, COAST_OUT, SEA, COAST_IN, CITY_B;

        val isCity: Boolean
            get() = this == SHINJUKU || this == AKIHABARA || this == OLD_TOWN || this == CITY_B
        val isCoast: Boolean get() = this == COAST_OUT || this == COAST_IN
        val isSea: Boolean get() = this == SEA

        /** Lungomare con ringhiera e lampioni: costa e mare, mai città. */
        val isWaterfront: Boolean get() = isCoast || isSea
    }

    /** Normalizza una frazione del giro in 0..1, anche per valori negativi. */
    fun normalize(ph: Float): Float {
        var r = ph % 1f
        if (r < 0f) r += 1f
        // Arrotonda l'errore float sui confini: 7.20 deve dare 0.20 esatto.
        r = round(r * 1_000_000f) / 1_000_000f
        return if (r >= 1f) r - 1f else r
    }

    /** Zona del mondo a cui appartiene la frazione di giro [ph]. */
    fun zoneAt(ph: Float): Zone {
        val p = normalize(ph)
        return when {
            p < SHINJUKU_END -> Zone.SHINJUKU
            p < AKIHABARA_END -> Zone.AKIHABARA
            p < OLD_TOWN_END -> Zone.OLD_TOWN
            p < COAST_OUT_END -> Zone.COAST_OUT
            p < SEA_END -> Zone.SEA
            p < COAST_IN_END -> Zone.COAST_IN
            else -> Zone.CITY_B
        }
    }

    /** Frazione del giro raggiunta dopo [roadWidths] larghezze di strada. */
    fun phaseAtRoadWidths(roadWidths: Float): Float =
        normalize((roadWidths + START_WIDTHS) / TOKYO_LOOP)

    /** Fattore di parallasse del livello: 0 = far, 1 = mid, 2 = near. */
    fun factorFor(level: Int): Float = when (level) {
        0 -> FAR_F
        1 -> MID_F
        else -> NEAR_F
    }

    /**
     * Un edificio del mondo. [centerPh] è la sua posizione fissa nel giro,
     * [width] è in larghezze di schermo, [height] in frazioni dell'altezza
     * dello schermo. [tier] 0..3 sono i tetti urbani (2 a punta solo nel
     * quartiere vecchio), in costa 4 magazzino, 5 gru, 6 container,
     * 7 silos, 8 capannone curvo e 9 ufficio portuale. [seed] è sempre
     * non negativo: in
     * disegno viene usato con `%` per scegliere insegne e colori, e in
     * Kotlin il resto di un numero negativo può essere negativo.
     */
    data class Building(
        val centerPh: Float,
        val width: Float,
        val height: Float,
        val tier: Int,
        val zone: Zone,
        val seed: Int
    )

    // Liste generate una volta sola, come salNear/salMid di Salerno:
    // niente allocazioni nel ciclo di disegno.
    val farBuildings: List<Building> by lazy { generateLayer(0, 3101L) }
    val midBuildings: List<Building> by lazy { generateLayer(1, 4202L) }
    val nearBuildings: List<Building> by lazy { generateLayer(2, 5303L) }

    fun buildingsFor(level: Int): List<Building> = when (level) {
        0 -> farBuildings
        1 -> midBuildings
        else -> nearBuildings
    }

    /**
     * Genera gli edifici di un livello in coordinate del mondo.
     *
     * Per ogni zona urbana e di costa si riempie il tratto corrispondente
     * del giro del livello (lungo `TOKYO_LOOP × f` larghezze); nella zona
     * mare non si genera nulla. Nelle coste l'altezza segue un profilo
     * graduale deciso qui, alla generazione, in base al `ph` dell'edificio.
     */
    fun generateLayer(level: Int, seed: Long): List<Building> {
        val f = factorFor(level)
        val rnd = java.util.Random(seed)
        val out = ArrayList<Building>()
        // Zona, inizio, fine: il mare è assente di proposito.
        generateZone(out, rnd, level, f, Zone.SHINJUKU, 0f, SHINJUKU_END)
        generateZone(out, rnd, level, f, Zone.AKIHABARA, SHINJUKU_END, AKIHABARA_END)
        generateZone(out, rnd, level, f, Zone.OLD_TOWN, AKIHABARA_END, OLD_TOWN_END)
        generateZone(out, rnd, level, f, Zone.COAST_OUT, OLD_TOWN_END, COAST_OUT_END)
        generateZone(out, rnd, level, f, Zone.COAST_IN, SEA_END, COAST_IN_END)
        generateZone(out, rnd, level, f, Zone.CITY_B, COAST_IN_END, 1f)
        return out
    }

    private fun generateZone(
        out: ArrayList<Building>,
        rnd: java.util.Random,
        level: Int,
        f: Float,
        zone: Zone,
        phA: Float,
        phB: Float
    ) {
        val loopLayer = TOKYO_LOOP * f
        val start = phA * loopLayer
        val end = phB * loopLayer
        val zoneBuildings = ArrayList<Building>()
        var x = start
        while (x < end) {
            val w = widthFor(level, zone, rnd)
            if (x + w > end) break
            val centerPh = (x + w * 0.5f) / loopLayer
            val h = heightFor(level, zone, centerPh, rnd)
            val tier = tierFor(zone, centerPh, rnd)
            // Seed sempre non negativo (bit di segno azzerato): stessa
            // sequenza casuale e stessa geometria, ma gli indici derivati
            // con `%` in TokyoScene restano dentro gli array.
            zoneBuildings.add(Building(centerPh, w, h, tier, zone, rnd.nextInt() and 0x7fffffff))
            // In città edifici fitti; in costa spazi vuoti irregolari tra
            // magazzini, container e capannoni, così la transizione non
            // sembra una fila continua che scende a scaletta.
            x += if (zone.isCoast) {
                w * (1.02f + 0.24f * rnd.nextFloat())
            } else {
                w * (0.97f + 0.06f * rnd.nextFloat())
            }
        }
        if (zone.isCoast) enforceCoastProfile(zoneBuildings, zone)
        out.addAll(zoneBuildings)
    }

    private fun widthFor(level: Int, zone: Zone, rnd: java.util.Random): Float {
        val (wMin, wMax) = when {
            // In costa corpi portuali più larghi e bassi dei palazzi:
            // magazzini e capannoni non devono sembrare torri tagliate.
            zone.isCoast && level == 0 -> 0.060f to 0.090f
            zone.isCoast && level == 1 -> 0.065f to 0.100f
            zone.isCoast -> 0.080f to 0.120f
            level == 0 -> 0.055f to 0.095f
            level == 1 -> 0.060f to 0.100f
            else -> 0.075f to 0.125f
        }
        return wMin + rnd.nextFloat() * (wMax - wMin)
    }

    /**
     * Altezza fissa alla generazione. In città è casuale nella fascia della
     * zona; in costa e in Città B segue un profilo graduale (scende verso
     * il mare, risale rientrando) con una piccola variazione.
     */
    private fun heightFor(
        level: Int,
        zone: Zone,
        centerPh: Float,
        rnd: java.util.Random
    ): Float {
        // Fasce [min, max] per livello nelle zone urbane piene.
        val cityRange: Pair<Float, Float> = when (zone) {
            Zone.SHINJUKU -> when (level) {
                0 -> 0.30f to 0.52f
                1 -> 0.26f to 0.44f
                else -> 0.20f to 0.34f
            }
            Zone.AKIHABARA -> when (level) {
                0 -> 0.24f to 0.40f
                1 -> 0.22f to 0.36f
                else -> 0.18f to 0.30f
            }
            Zone.OLD_TOWN -> when (level) {
                0 -> 0.14f to 0.26f
                1 -> 0.12f to 0.22f
                else -> 0.10f to 0.19f
            }
            else -> 0f to 0f
        }
        if (zone.isCity && zone != Zone.CITY_B) {
            return cityRange.first + rnd.nextFloat() * (cityRange.second - cityRange.first)
        }
        // Profilo graduale: valore centrale alla posizione dell'edificio.
        val (from, to, phA, phB) = when (zone) {
            Zone.COAST_OUT -> Profile(
                when (level) { 0 -> 0.20f; 1 -> 0.17f; else -> 0.14f },
                when (level) { 0 -> 0.060f; 1 -> 0.050f; else -> 0.045f },
                OLD_TOWN_END, COAST_OUT_END
            )
            Zone.COAST_IN -> Profile(
                when (level) { 0 -> 0.060f; 1 -> 0.050f; else -> 0.045f },
                when (level) { 0 -> 0.22f; 1 -> 0.19f; else -> 0.16f },
                SEA_END, COAST_IN_END
            )
            else -> Profile( // CITY_B: bassi all'inizio, grattacieli alla fine.
                when (level) { 0 -> 0.24f; 1 -> 0.21f; else -> 0.17f },
                when (level) { 0 -> 0.46f; 1 -> 0.40f; else -> 0.31f },
                COAST_IN_END, 1f
            )
        }
        val t = ((centerPh - phA) / (phB - phA)).coerceIn(0f, 1f)
        val profile = from + (to - from) * t
        // Variazione naturale in costa: la tendenza scende o sale, ma i
        // singoli corpi portuali non formano gradini regolari.
        val jitter = if (zone.isCoast) 0.038f else 0.07f
        return max(0.035f, profile + (rnd.nextFloat() - 0.5f) * jitter)
    }

    private data class Profile(val from: Float, val to: Float, val phA: Float, val phB: Float)

    private fun tierFor(zone: Zone, centerPh: Float, rnd: java.util.Random): Int {
        if (!zone.isCoast) {
            // Tetti a punta solo nel quartiere vecchio e non sempre:
            // Shinjuku, Akihabara e Città B restano tetti piani/variati.
            return if (zone == Zone.OLD_TOWN && rnd.nextInt(3) == 0) {
                2
            } else {
                when (rnd.nextInt(3)) {
                    0 -> 0
                    1 -> 1
                    else -> 3
                }
            }
        }
        // Porto vero, non palazzi appuntiti: vicino alla città uffici e
        // magazzini, verso l'acqua container, silos, capannoni e gru.
        // t va da 0 lato città a 1 lato mare in entrambe le coste.
        val t = if (zone == Zone.COAST_OUT) {
            (centerPh - OLD_TOWN_END) / (COAST_OUT_END - OLD_TOWN_END)
        } else {
            1f - (centerPh - SEA_END) / (COAST_IN_END - SEA_END)
        }.coerceIn(0f, 1f)
        val roll = rnd.nextInt(100)
        return when {
            t < 0.30f && roll < 42 -> 9 // ufficio portuale basso
            t < 0.55f && roll < 58 -> 4 // magazzino a shed
            roll < 24 -> 6 // container impilati
            roll < 44 -> 8 // capannone con tetto curvo
            roll < 62 -> 7 // silos cilindrici
            roll < 78 -> 4 // magazzino
            else -> 5 // gru
        }
    }

    /**
     * Tiene leggibile la tendenza della costa senza imporre una scaletta
     * monotona: sono permesse piccole risalite locali, ma non salti bruschi
     * tra vicini. Lavora solo alla generazione: al disegno le altezze sono
     * già fisse nel mondo.
     */
    private fun enforceCoastProfile(buildings: ArrayList<Building>, zone: Zone) {
        for (i in 1 until buildings.size) {
            val prev = buildings[i - 1].height
            var h = buildings[i].height
            // Inviluppo morbido della tendenza: in uscita niente torri
            // tardive, in entrata niente palazzi alti appena usciti dal mare.
            val t = i.toFloat() / max(1, buildings.size - 1)
            h = if (zone == Zone.COAST_OUT) {
                min(h, 0.20f - 0.115f * t)
            } else {
                min(h, 0.085f + 0.125f * t)
            }
            // Poi limita il salto rispetto al vicino, lasciando la
            // variazione naturale senza scalini bruschi.
            h = h.coerceIn(prev - 0.040f, prev + 0.040f)
            h = max(0.035f, h)
            if (h != buildings[i].height) {
                buildings[i] = buildings[i].copy(height = h)
            }
        }
    }
}
