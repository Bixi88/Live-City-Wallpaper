package app.cityweather.effects

import kotlin.math.PI
import kotlin.math.cos

/** Calcoli astronomici semplici, senza dipendenze Android (testabili da soli). */
object Astronomy {

    /** Durata media di un ciclo lunare completo, in giorni. */
    const val SYNODIC_DAYS = 29.530588853

    /** Luna nuova nota: 6 gennaio 2000, 18:14 UTC. */
    private const val KNOWN_NEW_MOON_MS = 947_182_440_000L

    /**
     * Fase lunare 0..1 all'istante [epochMs]:
     * 0 = luna nuova, 0.25 = primo quarto, 0.5 = luna piena, 0.75 = ultimo quarto.
     */
    fun moonPhase(epochMs: Long): Float {
        val days = (epochMs - KNOWN_NEW_MOON_MS) / 86_400_000.0
        var phase = (days / SYNODIC_DAYS) % 1.0
        if (phase < 0.0) phase += 1.0
        return phase.toFloat()
    }

    /** Frazione illuminata del disco lunare, 0..1. */
    fun moonIllumination(phase: Float): Float =
        ((1.0 - cos(2.0 * PI * phase)) / 2.0).toFloat().coerceIn(0f, 1f)

    fun moonPhaseName(phase: Float): String {
        val p = ((phase % 1f) + 1f) % 1f
        return when {
            p < 0.03f || p >= 0.97f -> "Luna nuova"
            p < 0.22f -> "Falce crescente"
            p < 0.28f -> "Primo quarto"
            p < 0.47f -> "Gibbosa crescente"
            p < 0.53f -> "Luna piena"
            p < 0.72f -> "Gibbosa calante"
            p < 0.78f -> "Ultimo quarto"
            else -> "Falce calante"
        }
    }
}
