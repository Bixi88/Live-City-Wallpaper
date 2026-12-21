package app.cityweather.city

import kotlin.math.max

/**
 * Fasi del giro di Tokyo, in larghezze di schermo percorse dalla strada.
 *
 * Il giro alterna davvero città e baia, come Salerno: prima la città neon,
 * poi i grattacieli finiscono e si apre l'acqua con l'isola, infine la città
 * rientra dall'altro lato. Le coordinate x sono frazioni della larghezza
 * dello schermo; [bayLeft]..[bayRight] è l'intervallo occupato dalla baia.
 */
internal object TokyoPhases {
    const val CYCLE_WIDTHS = 16f
    const val CITY_END = 9f
    const val BAY_FULL_START = 11f
    const val BAY_END = 14f

    enum class Zone { CITY, TO_BAY, BAY, TO_CITY }

    data class State(
        val position: Float,
        val zone: Zone,
        val bayLeft: Float,
        val bayRight: Float,
        val bayAmount: Float
    ) {
        val cityAmount: Float get() = 1f - bayAmount

        /** Quanto un elemento urbano centrato in [x] (0..1) appartiene alla città. */
        fun cityVisibilityAt(x: Float): Float = when (zone) {
            Zone.CITY -> 1f
            Zone.BAY -> 0f
            Zone.TO_BAY, Zone.TO_CITY -> {
                val distance = when {
                    x < bayLeft -> bayLeft - x
                    x > bayRight -> x - bayRight
                    else -> -1f
                }
                if (distance < 0f) 0f else smoothStep(distance / TRANSITION_FEATHER)
            }
        }

        fun bayVisibilityAt(x: Float): Float = when (zone) {
            Zone.CITY -> 0f
            Zone.BAY -> 1f
            Zone.TO_BAY, Zone.TO_CITY -> 1f - cityVisibilityAt(x)
        }
    }

    private const val TRANSITION_FEATHER = 0.22f

    fun resolve(scrollWidths: Float): State {
        val pos = positiveMod(scrollWidths, CYCLE_WIDTHS)
        return when {
            pos < CITY_END -> State(pos, Zone.CITY, 1f, 1f, 0f)
            pos < BAY_FULL_START -> {
                val t = (pos - CITY_END) / (BAY_FULL_START - CITY_END)
                State(pos, Zone.TO_BAY, 1f - t, 1f, smoothStep(t))
            }
            pos < BAY_END -> State(pos, Zone.BAY, 0f, 1f, 1f)
            else -> {
                val t = (pos - BAY_END) / (CYCLE_WIDTHS - BAY_END)
                State(pos, Zone.TO_CITY, 0f, 1f - t, 1f - smoothStep(t))
            }
        }
    }

    /**
     * Centro dell'isola in frazioni di schermo. Entra da destra mentre la
     * città finisce, attraversa la baia ed esce a sinistra prima che i
     * grattacieli rientrino.
     */
    fun islandCenterX(state: State): Float {
        val travel = max(0f, state.position - CITY_END)
        return 1.22f - travel * 0.205f
    }

    private fun smoothStep(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun positiveMod(value: Float, modulus: Float): Float {
        val r = value % modulus
        return if (r < 0f) r + modulus else r
    }
}
