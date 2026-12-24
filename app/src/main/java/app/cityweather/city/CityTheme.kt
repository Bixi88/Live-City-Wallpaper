package app.cityweather.city

/**
 * Descrizione di una città mostrata nello sfondo.
 *
 * Prima la città era un intero confrontato ovunque (`city == 1` per Salerno).
 * Ora ogni città dichiara le proprie caratteristiche e il renderer le legge
 * da qui: per aggiungere una terza città si crea un nuovo [CityTheme], lo si
 * registra in [CityThemes.all] e si scrive la sua funzione di disegno, senza
 * spargere nuovi confronti numerici nel resto del codice.
 *
 * [id] è il valore salvato nelle preferenze: quelli esistenti non vanno cambiati.
 */
sealed interface CityTheme {
    val id: Int
    val displayName: String
    val description: String

    /** Lungomare con mare, molo e barche. */
    val hasSea: Boolean

    /** Ferrovia sopraelevata con treno. */
    val hasRail: Boolean

    /** Pavimentazione da lungomare invece del livello sotto il viadotto. */
    val usesPaving: Boolean

    /** Lampioni con braccio curvo (Dubai) o lanterne dritte (Salerno). */
    val lampArmFactor: Float

    /** Ghirlande luminose tra i lampioni (Luci d'Artista a Salerno). */
    val hasArtistLights: Boolean

    /** Versione natalizia innevata della città. */
    val isChristmas: Boolean get() = false
}

object DubaiTheme : CityTheme {
    override val id = 0
    override val displayName = "Dubai"
    override val description = "Grattacieli, neon e ruota panoramica"
    override val hasSea = false
    override val hasRail = true
    override val usesPaving = false
    override val lampArmFactor = 0.054f
    override val hasArtistLights = false
}

object TokyoTheme : CityTheme {
    override val id = 2
    override val displayName = "Tokyo"
    override val description = "Neon, Fuji, Tokyo Tower e vicoli luminosi"
    override val hasSea = false
    override val hasRail = true
    override val usesPaving = false
    override val lampArmFactor = 0.03f
    override val hasArtistLights = false
}

object SalernoTheme : CityTheme {
    override val id = 1
    override val displayName = "Salerno"
    override val description = "Lungomare, mare, molo, Castello di Arechi, Duomo e Luci d'Artista"
    override val hasSea = true
    override val hasRail = false
    override val usesPaving = true
    override val lampArmFactor = 0f
    override val hasArtistLights = true
}

object SalernoNataleTheme : CityTheme {
    override val id = 3
    override val displayName = "Salerno Natalizia"
    override val description = "Salerno innevata: Luci d'Artista, pupazzi di neve, regali e slitta di Babbo Natale"
    override val hasSea = true
    override val hasRail = false
    override val usesPaving = true
    override val lampArmFactor = 0f
    override val hasArtistLights = true
    override val isChristmas = true
}

/** Registro delle città disponibili, nell'ordine mostrato nelle impostazioni. */
object CityThemes {
    val all: List<CityTheme> = listOf(DubaiTheme, SalernoTheme, TokyoTheme, SalernoNataleTheme)

    val NAMES: Array<String>
        get() = all.map { it.displayName }.toTypedArray()

    fun byId(id: Int): CityTheme = all.firstOrNull { it.id == id } ?: DubaiTheme
}
