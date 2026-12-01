package com.bloombrew.core

import kotlin.math.roundToInt

enum class Roast(val label: String) {
    LIGHT("light"), MEDIUM_LIGHT("medium-light"), MEDIUM("medium"), MEDIUM_DARK("medium-dark"), DARK("dark");

    companion object {
        fun parse(text: String): Roast {
            val t = Names.normalize(text)
            return when {
                t.isEmpty() -> MEDIUM_LIGHT // specialty default: most single origins sold today
                "extra light" in t || "nordic" in t || "ultra light" in t -> LIGHT
                ("medium light" in t) || ("light medium" in t) || "city" == t -> MEDIUM_LIGHT
                ("medium dark" in t) || ("full city" in t) || ("dark medium" in t) -> MEDIUM_DARK
                "light" in t || "filter" in t -> LIGHT
                "dark" in t || "french" in t || "italian" in t || "vienna" in t -> DARK
                "medium" in t || "espresso" in t -> MEDIUM
                else -> MEDIUM_LIGHT
            }
        }
    }
}

enum class Process(val label: String) {
    WASHED("washed"), NATURAL("natural"), HONEY("honey"), ANAEROBIC("anaerobic / experimental"),
    WET_HULLED("wet-hulled"), UNKNOWN("unknown");

    companion object {
        fun parse(text: String): Process {
            val t = Names.normalize(text)
            return when {
                t.isEmpty() -> UNKNOWN
                "anaerobic" in t || "carbonic" in t || "co ferment" in t || "coferment" in t ||
                    "infused" in t || "thermal shock" in t || "yeast" in t || "koji" in t -> ANAEROBIC
                "wet hulled" in t || "giling" in t -> WET_HULLED
                "honey" in t || "pulped natural" in t -> HONEY
                "natural" in t || "dry" in t -> NATURAL
                "washed" in t || "wet" in t || "fully" in t -> WASHED
                else -> UNKNOWN
            }
        }
    }
}

data class CoffeeFacts(
    val roastLevel: Roast = Roast.MEDIUM_LIGHT,
    val process: Process = Process.UNKNOWN,
    val altitudeMasl: Int? = null,
    val isDecaf: Boolean = false,
    val origin: String = "",
    val variety: String = "",
    val tastingNotes: String = "",
)

/**
 * Bloom's own rules: an instant, explainable starting profile from what's on the bag.
 *
 * This is the same reasoning Claude is asked to start from (see `docs/PROFILE_SCIENCE.md`), boiled
 * down so the phone can do it with no network and no AI. The levers, in order of effect:
 *
 *  1. **Roast → temperature.** Lighter roasts are denser and less soluble, so they need hotter
 *     water to reach a sweet 19–22% extraction; darker roasts are porous and dissolve fast, so
 *     cooler water keeps bitterness and ash down.
 *  2. **Density → temperature.** High-grown coffee (and dense varieties) is harder to extract: a
 *     little hotter. Low-grown and decaf (porous after processing) a little cooler.
 *  3. **Process → temperature and agitation.** Naturals and anaerobic lots are already loud and
 *     extract readily; a touch cooler and gentler keeps them clean instead of boozy.
 *  4. **Ratio.** Light coffees get more water (1:16.5–17) for clarity; dark ones less (1:15.5)
 *     for body without over-extraction.
 *  5. **Bloom.** 2–3x the coffee's weight in water for 30–45 s lets CO₂ escape so the rest of the
 *     water can reach the grounds. Fresher and darker coffee gasses more: longer bloom.
 *  6. **Pulses.** More, shorter pulses add agitation (more extraction, more clarity) for dense
 *     light roasts; fewer pulses and falling temperatures for dark roasts.
 *
 * For espresso, the same logic sets temperature, ratio (light → longer 1:2.3–2.5, dark → 1:1.8–2)
 * and the pressure curve: lighter roasts get a longer low-pressure soak and a softer peak so the
 * puck saturates evenly; darker roasts get a short soak and a declining "lever" curve.
 */
object Designer {

    data class Design<T>(val profile: T, val why: String)

    /** Base brew temperature in °C for each roast level. */
    private fun baseTemp(roast: Roast) = when (roast) {
        Roast.LIGHT -> 95.5
        Roast.MEDIUM_LIGHT -> 94.0
        Roast.MEDIUM -> 92.5
        Roast.MEDIUM_DARK -> 90.0
        Roast.DARK -> 87.5
    }

    /** Temperature nudges for density (altitude), decaf, and process. Returns °C and reasons. */
    private fun nudges(f: CoffeeFacts): Pair<Double, List<String>> {
        var d = 0.0
        val why = mutableListOf<String>()
        f.altitudeMasl?.let { alt ->
            when {
                alt >= 2000 -> { d += 1.0; why += "grown very high (${alt} m), so dense: +1°" }
                alt >= 1700 -> { d += 0.5; why += "high-grown (${alt} m): +0.5°" }
                alt in 1..1200 -> { d -= 0.5; why += "low-grown (${alt} m), softer bean: −0.5°" }
            }
        }
        val variety = Names.normalize(f.variety + " " + f.origin)
        if (listOf("gesha", "geisha", "sl28", "sl34", "sl 28", "sl 34", "kenya", "ethiopia").any { it in variety } && !f.isDecaf) {
            d += 0.5; why += "dense, aromatic variety or origin: +0.5° to open up florals and acidity"
        }
        when (f.process) {
            Process.NATURAL -> { d -= 0.5; why += "natural process extracts easily: −0.5° to keep fruit clean" }
            Process.ANAEROBIC -> { d -= 1.0; why += "anaerobic/experimental ferment: −1° so it doesn't turn boozy" }
            Process.HONEY -> { d -= 0.5; why += "honey process, sweet and soluble: −0.5°" }
            Process.WET_HULLED -> { d -= 0.5; why += "wet-hulled, earthy and soluble: −0.5°" }
            else -> Unit
        }
        if (f.isDecaf) { d -= 1.5; why += "decaf is porous after decaffeination: −1.5°" }
        return d to why
    }

    fun aiden(title: String, f: CoffeeFacts): Design<AidenProfile> {
        val (delta, reasons) = nudges(f)
        val temp = (baseTemp(f.roastLevel) + delta).coerceIn(84.0, 98.0)
        val ratio = when (f.roastLevel) {
            Roast.LIGHT -> 17.0
            Roast.MEDIUM_LIGHT -> 16.5
            Roast.MEDIUM -> 16.0
            Roast.MEDIUM_DARK -> 15.5
            Roast.DARK -> 15.5
        } + if (f.process == Process.ANAEROBIC || f.process == Process.NATURAL) 0.5 else 0.0
        val bloomRatio = if (f.roastLevel <= Roast.MEDIUM_LIGHT) 2.5 else 2.0
        val bloomSeconds = when {
            f.roastLevel >= Roast.MEDIUM_DARK -> 45 // more CO₂ in darker roasts
            f.isDecaf -> 30
            else -> 40
        }
        // Light: rising temperatures across pulses (extract the dense core late).
        // Dark: falling temperatures (stop pulling bitter compounds at the end).
        val (pulses, interval, ssTemps) = when (f.roastLevel) {
            Roast.LIGHT -> Triple(4, 15, listOf(temp, temp + 0.5, temp + 0.5, temp + 1.0))
            Roast.MEDIUM_LIGHT -> Triple(3, 20, listOf(temp, temp, temp + 0.5))
            Roast.MEDIUM -> Triple(3, 25, listOf(temp, temp, temp))
            Roast.MEDIUM_DARK -> Triple(2, 30, listOf(temp, temp - 1.0))
            Roast.DARK -> Triple(2, 30, listOf(temp, temp - 1.5))
        }
        val batchTemps = listOf(temp, temp + if (f.roastLevel <= Roast.MEDIUM_LIGHT) 0.5 else -0.5)
        val profile = AidenProfile(
            title = title,
            ratio = ratio,
            bloomEnabled = true,
            bloomRatio = bloomRatio,
            bloomDuration = bloomSeconds,
            bloomTemperature = temp + if (f.roastLevel <= Roast.MEDIUM_LIGHT) 0.5 else 0.0,
            ssPulsesEnabled = true,
            ssPulsesNumber = pulses,
            ssPulsesInterval = interval,
            ssPulseTemperatures = ssTemps,
            batchPulsesEnabled = true,
            batchPulsesNumber = 2,
            batchPulsesInterval = 30,
            batchPulseTemperatures = batchTemps,
        ).sanitized()
        val why = buildString {
            append("${f.roastLevel.label.replaceFirstChar { it.uppercase() }} roast starts at ${fmt(baseTemp(f.roastLevel))}°")
            if (reasons.isNotEmpty()) append("; ").append(reasons.joinToString("; "))
            append(". Ratio 1:${fmt(profile.ratio)}, bloom ${fmt(profile.bloomRatio)}x for ${profile.bloomDuration}s, ")
            append(if (f.roastLevel <= Roast.MEDIUM_LIGHT) "rising pulse temperatures to pull sweetness from a dense bean."
            else "falling pulse temperatures to keep the finish clean.")
        }
        return Design(profile, why)
    }

    fun espresso(title: String, roaster: String?, f: CoffeeFacts): Design<EspressoProfile> {
        val (delta, reasons) = nudges(f)
        val temp = (baseTemp(f.roastLevel) - 1.0 + delta).coerceIn(86.0, 94.0)
        val light = f.roastLevel <= Roast.MEDIUM_LIGHT
        val profile = when (f.roastLevel) {
            Roast.LIGHT, Roast.MEDIUM_LIGHT -> EspressoProfile(
                title = title, roasterName = roaster, dose = 18.0,
                ratio = if (f.roastLevel == Roast.LIGHT) 2.5 else 2.3,
                temperature = temp, grindSize = 1.5,
                preInfusionEnabled = true, preInfusionFillFlowRate = 4.0, preInfusionHoldPressure = 3.0,
                preInfusionDuration = if (f.roastLevel == Roast.LIGHT) 10.0 else 8.0,
                infusion = listOf(InfusionStage(8.0, 7.0), InfusionStage(16.0, 8.0)),
                rampDownEnabled = true, rampDownEndPressure = 6.0, rampDownDuration = 6.0,
            )
            Roast.MEDIUM -> EspressoProfile(
                title = title, roasterName = roaster, dose = 18.0, ratio = 2.0, temperature = temp, grindSize = 2.0,
                preInfusionEnabled = true, preInfusionFillFlowRate = 4.5, preInfusionHoldPressure = 3.0, preInfusionDuration = 6.0,
                infusion = listOf(InfusionStage(24.0, 9.0)),
                rampDownEnabled = true, rampDownEndPressure = 6.0, rampDownDuration = 5.0,
            )
            Roast.MEDIUM_DARK, Roast.DARK -> EspressoProfile(
                title = title, roasterName = roaster, dose = 18.5,
                ratio = if (f.roastLevel == Roast.DARK) 1.8 else 2.0,
                temperature = temp, grindSize = 2.5, decliningTemp = "on",
                preInfusionEnabled = true, preInfusionFillFlowRate = 4.5, preInfusionHoldPressure = 2.5, preInfusionDuration = 4.0,
                infusion = listOf(InfusionStage(8.0, 9.0), InfusionStage(12.0, 7.0)),
                rampDownEnabled = true, rampDownEndPressure = 5.0, rampDownDuration = 6.0,
            )
        }.sanitized()
        val why = buildString {
            append("${fmt(profile.dose)} g in, ${fmt(profile.yieldGrams.roundTo1())} g out (1:${fmt(profile.ratio)}) at ${fmt(profile.temperature)}°")
            if (reasons.isNotEmpty()) append("; ").append(reasons.joinToString("; "))
            append(". ")
            append(
                if (light) "A long ${fmt(profile.preInfusionDuration ?: 0.0)}s soak at ${fmt(profile.preInfusionHoldPressure ?: 0.0)} bar saturates a dense light-roast puck evenly, then a softer 7–8 bar peak and a longer ratio for clarity instead of sourness."
                else if (f.roastLevel == Roast.MEDIUM) "Classic 9 bar after a short soak, easing off at the end to avoid a bitter tail."
                else "Short soak, a 9 bar peak, then a lever-style decline and falling temperature so a soluble dark roast stays syrupy, not ashy."
            )
        }
        return Design(profile, why)
    }

    private fun Double.roundTo1() = (this * 10).roundToInt() / 10.0
}
