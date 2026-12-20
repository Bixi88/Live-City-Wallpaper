package app.cityweather.city

/**
 * Eventi e stagioni specifici di Tokyo.
 *
 * Logica pura, separata dal disegno: riceve mese, giorno, giorno della
 * settimana nel formato di [java.util.Calendar] (domenica = 1, sabato = 7)
 * e ora locale. In questo modo Dubai e Salerno non cambiano comportamento e
 * il calendario si può verificare con test unitari.
 */
data class TokyoSeasonalState(
    val sakura: Boolean = false,
    val hanabi: Boolean = false,
    val hatsumode: Boolean = false,
    val illumination: Boolean = false,
    val autumnLeaves: Boolean = false
)

object TokyoEvents {

    fun resolve(month: Int, day: Int, dayOfWeek: Int, hour: Float): TokyoSeasonalState {
        val sakura = (month == 3 && day >= 25) || (month == 4 && day <= 10)

        // Sabato sera tra fine luglio e il primo sabato di agosto.
        val hanabi = dayOfWeek == 7 &&
            ((month == 7 && day >= 25) || (month == 8 && day <= 7)) &&
            hour >= 19f && hour < 22.5f

        val hatsumode = (month == 12 && day == 31 && hour >= 22f) ||
            (month == 1 && day in 1..3)

        // Illuminazioni invernali: da fine novembre a Natale, soprattutto la sera.
        val illumination = ((month == 11 && day >= 25) || (month == 12 && day <= 25)) &&
            (hour >= 16.5f || hour < 1f)

        val autumnLeaves = month == 11

        return TokyoSeasonalState(
            sakura = sakura,
            hanabi = hanabi,
            hatsumode = hatsumode,
            illumination = illumination,
            autumnLeaves = autumnLeaves
        )
    }
}
