package app.cityweather.effects

/** Eventi stagionali automatici riconosciuti dallo sfondo. */
enum class SeasonalEvent {
    NONE,
    NEW_YEAR,
    CHRISTMAS,
    HALLOWEEN,
    VALENTINE,
    FERRAGOSTO
}

/**
 * Stato stagionale per un dato giorno e ora locale.
 *
 * [fireworkIntervalSec] è 0 quando non devono partire fuochi automatici.
 * [fireworkHues] contiene le tonalità HSV preferite per l'evento.
 * [meteorMultiplier] accelera le stelle cadenti durante gli sciami noti.
 */
data class SeasonalState(
    val event: SeasonalEvent = SeasonalEvent.NONE,
    val fireworkIntervalSec: Float = 0f,
    val fireworkHues: FloatArray = floatArrayOf(),
    val meteorMultiplier: Float = 1f
) {
    val hasAutomaticFireworks: Boolean get() = fireworkIntervalSec > 0f

    // FloatArray in una data class: equals/hashCode vanno definiti a mano.
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SeasonalState) return false
        return event == other.event &&
            fireworkIntervalSec == other.fireworkIntervalSec &&
            fireworkHues.contentEquals(other.fireworkHues) &&
            meteorMultiplier == other.meteorMultiplier
    }

    override fun hashCode(): Int {
        var result = event.hashCode()
        result = 31 * result + fireworkIntervalSec.hashCode()
        result = 31 * result + fireworkHues.contentHashCode()
        result = 31 * result + meteorMultiplier.hashCode()
        return result
    }
}

/**
 * Calendario degli eventi. Logica pura: riceve mese (1..12), giorno e ora
 * locale (0..24) e decide cosa mostrare. Il renderer si occupa solo di
 * disegnare, così aggiungere una ricorrenza significa toccare solo questo file.
 */
object SeasonalEvents {

    fun resolve(month: Int, day: Int, hour: Float): SeasonalState {
        val meteors = meteorMultiplier(month, day)
        return when {
            // Capodanno: dalla mezzanotte meno pochi minuti a venti minuti dopo.
            (month == 12 && day == 31 && hour >= 23.90f) ||
                (month == 1 && day == 1 && hour < 0.35f) ->
                SeasonalState(
                    SeasonalEvent.NEW_YEAR, 0.55f,
                    floatArrayOf(45f, 0f, 200f, 280f, 120f), meteors
                )

            // Vigilia e Natale: scintillii caldi e qualche fuoco la sera.
            (month == 12 && day == 24 && hour >= 17f) ||
                (month == 12 && day == 25 && (hour >= 17f || hour < 1f)) ->
                SeasonalState(
                    SeasonalEvent.CHRISTMAS, 2.8f,
                    floatArrayOf(45f, 0f, 120f), meteors
                )

            month == 10 && day == 31 && hour >= 17f ->
                SeasonalState(
                    SeasonalEvent.HALLOWEEN, 4.5f,
                    floatArrayOf(28f, 270f, 95f), meteors
                )

            month == 2 && day == 14 && hour >= 18f ->
                SeasonalState(
                    SeasonalEvent.VALENTINE, 3.5f,
                    floatArrayOf(340f, 0f, 320f), meteors
                )

            month == 8 && day == 15 && hour >= 21f ->
                SeasonalState(
                    SeasonalEvent.FERRAGOSTO, 1.3f,
                    floatArrayOf(45f, 200f, 340f, 120f), meteors
                )

            else -> SeasonalState(meteorMultiplier = meteors)
        }
    }

    /** Sciami meteorici principali: in quei giorni le stelle cadenti sono più frequenti. */
    fun meteorMultiplier(month: Int, day: Int): Float = when {
        month == 8 && day in 10..13 -> 6f    // Perseidi
        month == 12 && day in 12..14 -> 5f   // Geminidi
        month == 1 && day in 2..4 -> 4f      // Quadrantidi
        month == 4 && day in 21..22 -> 3f    // Liridi
        month == 10 && day in 20..21 -> 3f   // Orionidi
        else -> 1f
    }
}
