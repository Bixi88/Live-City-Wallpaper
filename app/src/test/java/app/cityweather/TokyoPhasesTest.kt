package app.cityweather

import app.cityweather.city.TokyoPhases
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Test del giro di Tokyo in coordinate del mondo: zone, edifici generati
 * solo dove la città esiste, profili di costa e controllo mare × f.
 */
class TokyoPhasesTest {

    @Test
    fun zoneAtRispettaIConfiniEdEPeriodica() {
        val eps = 0.0001f
        // Confini della tabella: appena prima e appena dopo ogni confine.
        assertEquals(TokyoPhases.Zone.SHINJUKU, TokyoPhases.zoneAt(0f))
        assertEquals(TokyoPhases.Zone.SHINJUKU, TokyoPhases.zoneAt(0.20f - eps))
        assertEquals(TokyoPhases.Zone.AKIHABARA, TokyoPhases.zoneAt(0.20f))
        assertEquals(TokyoPhases.Zone.AKIHABARA, TokyoPhases.zoneAt(0.34f - eps))
        assertEquals(TokyoPhases.Zone.OLD_TOWN, TokyoPhases.zoneAt(0.34f))
        assertEquals(TokyoPhases.Zone.OLD_TOWN, TokyoPhases.zoneAt(0.44f - eps))
        assertEquals(TokyoPhases.Zone.COAST_OUT, TokyoPhases.zoneAt(0.44f))
        assertEquals(TokyoPhases.Zone.COAST_OUT, TokyoPhases.zoneAt(0.50f - eps))
        assertEquals(TokyoPhases.Zone.SEA, TokyoPhases.zoneAt(0.50f))
        assertEquals(TokyoPhases.Zone.SEA, TokyoPhases.zoneAt(0.62f))
        assertEquals(TokyoPhases.Zone.SEA, TokyoPhases.zoneAt(0.74f - eps))
        assertEquals(TokyoPhases.Zone.COAST_IN, TokyoPhases.zoneAt(0.74f))
        assertEquals(TokyoPhases.Zone.COAST_IN, TokyoPhases.zoneAt(0.80f - eps))
        assertEquals(TokyoPhases.Zone.CITY_B, TokyoPhases.zoneAt(0.80f))
        assertEquals(TokyoPhases.Zone.CITY_B, TokyoPhases.zoneAt(1f - eps))

        // Periodicità: ph e ph+1 (e ph-1) danno la stessa zona.
        val samples = floatArrayOf(0f, 0.05f, 0.20f, 0.27f, 0.39f, 0.47f, 0.62f, 0.77f, 0.90f, 0.999f)
        for (ph in samples) {
            assertEquals(TokyoPhases.zoneAt(ph), TokyoPhases.zoneAt(ph + 1f))
            assertEquals(TokyoPhases.zoneAt(ph), TokyoPhases.zoneAt(ph - 1f))
            assertEquals(TokyoPhases.zoneAt(ph), TokyoPhases.zoneAt(ph + 7f))
        }
    }

    @Test
    fun nessunEdificioNelMareInNessunLivello() {
        for (level in 0..2) {
            val buildings = TokyoPhases.buildingsFor(level)
            assertTrue("livello $level vuoto", buildings.isNotEmpty())
            for (b in buildings) {
                assertTrue(
                    "edificio nel mare al livello $level, ph=${b.centerPh}",
                    TokyoPhases.zoneAt(b.centerPh) != TokyoPhases.Zone.SEA
                )
                assertEquals(b.zone, TokyoPhases.zoneAt(b.centerPh))
            }
        }
    }

    @Test
    fun costaConTendenzaNaturaleSenzaScalettaNePunte() {
        for (level in 0..2) {
            val buildings = TokyoPhases.buildingsFor(level)
            val out = buildings.filter { it.zone == TokyoPhases.Zone.COAST_OUT }
            val into = buildings.filter { it.zone == TokyoPhases.Zone.COAST_IN }
            assertTrue("costa uscita vuota al livello $level", out.size >= 3)
            assertTrue("costa entrata vuota al livello $level", into.size >= 3)
            // Niente salti bruschi, ma piccole variazioni locali ammesse:
            // la transizione è portuale e naturale, non una scaletta.
            for (coast in listOf(out, into)) {
                for (i in 1 until coast.size) {
                    assertTrue(
                        "salto in costa al livello $level",
                        abs(coast[i].height - coast[i - 1].height) <= 0.045f
                    )
                }
                // In costa solo corpi portuali, mai tetti a punta urbani.
                for (b in coast) {
                    assertTrue(
                        "tier non portuale in costa al livello $level: ${b.tier}",
                        b.tier in 4..9
                    )
                }
            }
            // Tendenza generale: uscita più alta all'inizio che alla fine,
            // entrata più bassa all'inizio che alla fine.
            assertTrue(
                "costa uscita senza tendenza a scendere al livello $level",
                out.first().height > out.last().height
            )
            assertTrue(
                "costa entrata senza tendenza a salire al livello $level",
                into.last().height > into.first().height
            )
            // Varietà portuale complessiva tra le due coste del livello.
            val tiers = (out + into).map { it.tier }.toSet()
            assertTrue("poca varietà portuale al livello $level: $tiers", tiers.size >= 3)
        }
        // Tetti a punta solo nel quartiere vecchio.
        for (level in 0..2) {
            for (b in TokyoPhases.buildingsFor(level)) {
                if (b.tier == 2) {
                    assertEquals(TokyoPhases.Zone.OLD_TOWN, b.zone)
                }
            }
        }
    }

    @Test
    fun larghezzaMarePerFattoreAlmenoUnoPuntoTre() {
        // Mare 0.24 × 44 = 10.56 larghezze; con far = 0.13 fa 1.3728.
        assertEquals(10.56f, TokyoPhases.SEA_WIDTHS, 0.001f)
        for (level in 0..2) {
            val f = TokyoPhases.factorFor(level)
            assertTrue(
                "mare*f troppo piccolo al livello $level: ${TokyoPhases.SEA_WIDTHS * f}",
                TokyoPhases.SEA_WIDTHS * f >= 1.3f
            )
        }
    }

    @Test
    fun generazioneDeterministicaConStessoSeed() {
        for (level in 0..2) {
            val first = TokyoPhases.generateLayer(level, 987654L)
            val second = TokyoPhases.generateLayer(level, 987654L)
            assertEquals(first, second)
            assertTrue(first.isNotEmpty())
        }
    }

    @Test
    fun seedEdificiSempreNonNegativiEIndiciValidi() {
        // Regressione crash: rnd.nextInt() può essere negativo e in Kotlin
        // (seed shr n) % size può dare un indice negativo per gli array di
        // insegne/colori in TokyoScene (ArrayIndexOutOfBoundsException).
        // Dimensioni degli array usati in disegno: colori insegna 7,
        // insegne verticali 12, cartelloni 8, colori distributori 4.
        val arraySizes = intArrayOf(7, 12, 8, 4)
        val shifts = intArrayOf(4, 5, 6, 7, 8, 9, 10, 13, 15)
        for (level in 0..2) {
            // Sia le liste reali della scena sia una generazione con altro seed.
            val lists = listOf(
                TokyoPhases.buildingsFor(level),
                TokyoPhases.generateLayer(level, 987654L)
            )
            for (buildings in lists) {
                assertTrue(buildings.isNotEmpty())
                for (b in buildings) {
                    assertTrue(
                        "seed negativo al livello $level: ${b.seed}",
                        b.seed >= 0
                    )
                    assertTrue(b.seed % 100 in 0..99)
                    assertTrue(b.seed % 6 in 0..5)
                    assertTrue(b.seed % 3 in 0..2)
                    for (shift in shifts) {
                        for (size in arraySizes) {
                            val index = (b.seed shr shift) % size
                            assertTrue(
                                "indice $index fuori da 0..${size - 1} " +
                                    "(livello $level, seed ${b.seed}, shift $shift)",
                                index in 0 until size
                            )
                        }
                    }
                    // Bevande del distributore: (seed + r * 4 + c) % 7.
                    for (r in 0 until 4) {
                        for (c in 0 until 4) {
                            assertTrue((b.seed + r * 4 + c) % 7 in 0..6)
                        }
                    }
                }
            }
        }
    }
}
