package com.bloombrew.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * A brew profile for the Fellow Aiden, in the exact shape Fellow's server takes on create
 * (`POST /v1/devices/{id}/profiles`). Temperatures are °C.
 *
 * Ranges are the ones the server enforces (from the community `fellow-aiden` client's validator):
 * ratio 14–20 in 0.5 steps, bloom ratio 1–3 in 0.5 steps, bloom 1–120 s, temperatures 50–99 °C in
 * 0.5 steps, 1–10 pulses, 5–60 s between pulses, title ≤ 50 characters from a small alphabet.
 * [sanitized] snaps any profile into those ranges, so whatever Claude writes is always sendable.
 */
@Serializable
data class AidenProfile(
    val profileType: Int = 0,
    val title: String,
    val ratio: Double,
    val bloomEnabled: Boolean = true,
    val bloomRatio: Double = 2.0,
    val bloomDuration: Int = 30,
    val bloomTemperature: Double,
    val ssPulsesEnabled: Boolean = true,
    val ssPulsesNumber: Int = 3,
    val ssPulsesInterval: Int = 20,
    val ssPulseTemperatures: List<Double>,
    val batchPulsesEnabled: Boolean = true,
    val batchPulsesNumber: Int = 2,
    val batchPulsesInterval: Int = 30,
    val batchPulseTemperatures: List<Double>,
) {
    fun sanitized(): AidenProfile {
        val ss = ssPulsesNumber.coerceIn(1, 10)
        val batch = batchPulsesNumber.coerceIn(1, 10)
        return copy(
            profileType = 0,
            title = FellowText.title(title),
            ratio = Steps.snap(ratio, 14.0, 20.0, 0.5),
            bloomRatio = Steps.snap(bloomRatio, 1.0, 3.0, 0.5),
            bloomDuration = bloomDuration.coerceIn(1, 120),
            bloomTemperature = Steps.snap(bloomTemperature, 50.0, 99.0, 0.5),
            ssPulsesNumber = ss,
            ssPulsesInterval = ssPulsesInterval.coerceIn(5, 60),
            ssPulseTemperatures = fitTemps(ssPulseTemperatures, ss, bloomTemperature),
            batchPulsesNumber = batch,
            batchPulsesInterval = batchPulsesInterval.coerceIn(5, 60),
            batchPulseTemperatures = fitTemps(batchPulseTemperatures, batch, bloomTemperature),
        )
    }

    /** Fellow wants exactly one temperature per pulse; pad with the last one, or trim. */
    private fun fitTemps(temps: List<Double>, count: Int, fallback: Double): List<Double> {
        val base = temps.ifEmpty { listOf(fallback) }
        return (0 until count).map { i -> Steps.snap(base.getOrElse(i) { base.last() }, 50.0, 99.0, 0.5) }
    }

    /** A one-line human summary, e.g. "1:16.5 · bloom 2x 40 s at 95° · 3 pulses 95–96°". */
    fun summary(): String {
        val temps = ssPulseTemperatures
        val range = if (temps.isEmpty()) "" else {
            val lo = temps.min(); val hi = temps.max()
            if (lo == hi) " at ${fmt(lo)}°" else " ${fmt(temps.first())}→${fmt(temps.last())}°"
        }
        val bloom = if (bloomEnabled) "bloom ${fmt(bloomRatio)}x ${bloomDuration}s at ${fmt(bloomTemperature)}° · " else ""
        return "1:${fmt(ratio)} · $bloom$ssPulsesNumber pulses every ${ssPulsesInterval}s$range"
    }
}

/** One pressure stage of an espresso shot. */
@Serializable
data class InfusionStage(val duration: Double, val pressure: Double)

/**
 * A shot profile for the Fellow Espresso Series 1 (Fellow's internal name is "Solo"), in the
 * shape `POST /v2/solo/devices/{id}/profiles` takes. Pre-infusion → pressure stages → optional
 * ramp-down. Server limits: temperature 50–94 °C, dose 6–30 g, ratio ≤ 5, pressures ≤ 9 bar,
 * stage ≤ 120 s, grindSize ≤ 10 (advisory only: the machine has no grinder).
 */
@Serializable
data class EspressoProfile(
    val title: String,
    val roasterName: String? = null,
    val notes: String? = null,
    val grindSize: Double = 2.0,
    val dose: Double = 18.0,
    val ratio: Double = 2.0,
    val temperature: Double = 93.0,
    val transition: String = "smooth",
    val adaptive: Boolean = false,
    val decliningTemp: String = "off",
    val preInfusionEnabled: Boolean = true,
    val preInfusionFillFlowRate: Double? = 4.5,
    val preInfusionHoldPressure: Double? = 3.0,
    val preInfusionDuration: Double? = 5.0,
    val infusion: List<InfusionStage> = listOf(InfusionStage(25.0, 9.0)),
    val rampDownEnabled: Boolean = false,
    val rampDownEndPressure: Double = 6.0,
    val rampDownDuration: Double = 5.0,
    val folder: String = "custom",
) {
    fun sanitized(): EspressoProfile {
        val stages = infusion.ifEmpty { listOf(InfusionStage(25.0, 9.0)) }.take(10).map {
            InfusionStage(Steps.snap(it.duration, 1.0, 120.0, 1.0), Steps.snap(it.pressure, 1.0, 9.0, 0.5))
        }
        return copy(
            title = FellowText.title(title),
            roasterName = roasterName?.take(60),
            notes = notes?.take(500),
            grindSize = Steps.snap(grindSize, 0.0, 10.0, 0.1),
            dose = Steps.snap(dose, 6.0, 30.0, 0.5),
            ratio = Steps.snap(ratio, 1.0, 5.0, 0.1),
            temperature = Steps.snap(temperature, 50.0, 94.0, 0.5),
            transition = if (transition.isBlank()) "smooth" else transition,
            decliningTemp = if (decliningTemp == "on") "on" else "off",
            // With pre-infusion off, Fellow wants these three as null (or it resets them).
            preInfusionFillFlowRate = if (preInfusionEnabled) Steps.snap(preInfusionFillFlowRate ?: 4.5, 0.5, 10.0, 0.5) else null,
            preInfusionHoldPressure = if (preInfusionEnabled) Steps.snap(preInfusionHoldPressure ?: 3.0, 0.5, 9.0, 0.5) else null,
            preInfusionDuration = if (preInfusionEnabled) Steps.snap(preInfusionDuration ?: 5.0, 1.0, 60.0, 1.0) else null,
            infusion = stages,
            rampDownEndPressure = Steps.snap(rampDownEndPressure, 1.0, 9.0, 0.5),
            rampDownDuration = Steps.snap(rampDownDuration, 1.0, 60.0, 1.0),
            folder = "custom",
        )
    }

    val yieldGrams: Double get() = dose * ratio

    fun summary(): String {
        val pre = if (preInfusionEnabled) "pre ${fmt(preInfusionHoldPressure ?: 0.0)} bar ${fmt(preInfusionDuration ?: 0.0)}s · " else ""
        val stages = infusion.joinToString(" → ") { "${fmt(it.pressure)} bar ${fmt(it.duration)}s" }
        val ramp = if (rampDownEnabled) " · ramp to ${fmt(rampDownEndPressure)} bar" else ""
        return "${fmt(dose)} g in → ${fmt(yieldGrams)} g out · ${fmt(temperature)}° · $pre$stages$ramp"
    }
}

/** Fellow's title rules: ≤ 50 characters from A–Z a–z 0–9 space and !@#$%&*-+?/.,:)( */
object FellowText {
    private val allowed = Regex("""[A-Za-z0-9 !@#$%&*\-+?/.,:)(]""")
    private val accents = mapOf(
        'á' to 'a', 'à' to 'a', 'â' to 'a', 'ä' to 'a', 'ã' to 'a', 'é' to 'e', 'è' to 'e', 'ê' to 'e',
        'ë' to 'e', 'í' to 'i', 'ì' to 'i', 'î' to 'i', 'ï' to 'i', 'ó' to 'o', 'ò' to 'o', 'ô' to 'o',
        'ö' to 'o', 'õ' to 'o', 'ú' to 'u', 'ù' to 'u', 'û' to 'u', 'ü' to 'u', 'ñ' to 'n', 'ç' to 'c',
        'Á' to 'A', 'É' to 'E', 'Í' to 'I', 'Ó' to 'O', 'Ú' to 'U', 'Ñ' to 'N',
    )

    /** Accents folded, curly quotes and dashes made plain, anything else Fellow refuses dropped. */
    fun ascii(raw: String): String = raw.map { accents[it] ?: it }
        .map { c -> if (c == '\'' || c == '’' || c == '–' || c == '—' || c == '|') '-' else c }
        .filter { allowed.matches(it.toString()) }
        .joinToString("")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun title(raw: String): String = ascii(raw).take(50).trim().ifEmpty { "Bloom profile" }
}

object Steps {
    /** Clamp to [lo, hi] and round to the nearest [step]. */
    fun snap(value: Double, lo: Double, hi: Double, step: Double): Double {
        val v = if (value.isNaN()) lo else value.coerceIn(lo, hi)
        val snapped = (v / step).roundToInt() * step
        // Round away floating noise (0.30000000000000004 → 0.3).
        return (snapped * 100).roundToInt() / 100.0
    }
}

internal fun fmt(d: Double): String = if (d == d.toLong().toDouble()) d.toLong().toString() else d.toString()

/** Which machine a profile is for. Names match the inbox files. */
@Serializable
enum class Machine {
    @SerialName("aiden") AIDEN,
    @SerialName("espresso") ESPRESSO,
}
