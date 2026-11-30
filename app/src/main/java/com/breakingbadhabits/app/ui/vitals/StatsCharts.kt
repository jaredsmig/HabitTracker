package com.breakingbadhabits.app.ui.vitals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.breakingbadhabits.app.ui.components.EmptyState
import com.breakingbadhabits.app.ui.components.SystemPanel
import com.breakingbadhabits.app.ui.theme.Bbh
import com.breakingbadhabits.app.ui.theme.BbhType
import com.breakingbadhabits.app.ui.theme.Space
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.TargetKind
import com.breakingbadhabits.core.TrendBar
import com.breakingbadhabits.core.TrendPeriod
import com.breakingbadhabits.core.Trends
import com.breakingbadhabits.core.WeightChange
import com.breakingbadhabits.core.XpBar
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong
import com.breakingbadhabits.app.ui.components.InfoTip
import androidx.compose.ui.Alignment

// ---- formatting, in the app's usual style: "8,412", "198.2"

private val dayFormat = DateTimeFormatter.ofPattern("EEE, MMM d")
private val shortFormat = DateTimeFormatter.ofPattern("MMM d")

private fun whole(v: Double): String = "%,d".format(v.roundToLong())
private fun lb(v: Double): String = "%.1f".format(v)

/** "Tue, Nov 24" for one day, "Nov 18 – Nov 24" for a run of days. */
private fun span(from: LocalDate, to: LocalDate): String =
    if (from == to) from.format(dayFormat) else "${from.format(shortFormat)} – ${to.format(shortFormat)}"

/** One date per slot under a chart ([ChartFrame] picks which to show). */
private fun dateLabels(dates: List<LocalDate>): List<String> = dates.map { it.format(shortFormat) }

private fun periodWords(period: TrendPeriod): String = when (period) {
    TrendPeriod.WEEK -> "in the last 7 days"
    TrendPeriod.MONTH -> "in the last 30 days"
    TrendPeriod.QUARTER -> "in the last 3 months"
}

/** "−3.2 lb in 27 days". */
private fun changeText(c: WeightChange): String {
    val days = if (c.days == 1) "1 day" else "${c.days} days"
    val d = c.deltaLb
    return when {
        abs(d) < 0.05 -> "No change in $days"
        d < 0 -> "−${lb(-d)} lb in $days"
        else -> "+${lb(d)} lb in $days"
    }
}

@Composable
private fun ChartEmpty(emoji: String, title: String, body: String) {
    EmptyState(emoji = emoji, title = title, body = body)
}

// ---- weight

/** Each weigh-in as a dot, the 7-day average as a line, and the change over the period. */
@Composable
internal fun WeightChart(ui: StatsUi) {
    SystemPanel(Modifier.fillMaxWidth(), title = "WEIGHT") {
        val seen = (ui.weights + ui.average).filterNotNull()
        if (ui.weights.none { it != null } || seen.isEmpty()) {
            ChartEmpty("⚖️", "No weigh-ins ${periodWords(ui.period)}",
                "Step on a scale that writes to Health Connect and your trend shows up here.")
        } else {
            val change = ui.weightChange
            if (change != null) {
                Text(changeText(change), style = BbhType.Title, color = Bbh.Primary)
                Text("From ${lb(change.fromLb)} lb on ${change.from.format(shortFormat)} to ${lb(change.toLb)} lb on " +
                    change.to.format(shortFormat), style = BbhType.Caption, color = Bbh.Muted)
            }
            var selected by remember(ui.period) { mutableStateOf<Int?>(null) }
            Readout(selected?.let { i ->
                val date = ui.dates.getOrNull(i) ?: return@let null
                val w = ui.weights.getOrNull(i)?.let { "${lb(it)} lb" } ?: "no weigh-in"
                val avg = ui.average.getOrNull(i)?.let { " · 7-day average ${lb(it)}" } ?: ""
                "${date.format(dayFormat)} · $w$avg"
            })
            // Whole pounds at the top and bottom, at least two apart, so the labels stay tidy.
            var lo = floor(seen.min())
            var hi = ceil(seen.max())
            if (hi - lo < 2) { lo -= 1; hi = lo + 2 }
            val range = hi - lo
            fun scale(v: Double?) = v?.let { ((it - lo) / range).toFloat() }
            val reveal = rememberChartReveal(ui.period)
            ChartFrame(
                left = listOf(lb(hi), lb(lo)),
                labels = dateLabels(ui.dates),
            ) { m ->
                ChartCanvas(
                    ChartSeries(
                        count = ui.dates.size,
                        points = ui.weights.map { scale(it) }, pointColor = Bbh.Muted,
                        line = ui.average.map { scale(it) }, lineColor = Bbh.Primary,
                    ),
                    selected, { selected = it }, { reveal.value }, m,
                )
            }
            Legend("Each dot is a weigh-in. The line is the 7-day average, which smooths out day-to-day swings. " +
                "Tap the chart to read a day.") {
                LegendItem(Bbh.Muted, "Weigh-in", dot = true)
                LegendItem(Bbh.Primary, "7-day average", line = true)
            }
        }
    }
}

// ---- steps, calories, active time, activity burn

/**
 * A measured target as bars, one per day (or per 7 days over three months), each day's goal or
 * limit drawn across its bar. Hit days are green; over-limit days red; calorie days without a
 * complete food diary faded.
 */
@Composable
internal fun TargetChart(kind: TargetKind, title: String, bars: List<TrendBar>, period: TrendPeriod, emptyBody: String) {
    SystemPanel(Modifier.fillMaxWidth(), title = title) {
        val logged = bars.filter { it.value != null }
        if (logged.isEmpty()) {
            ChartEmpty(if (kind.atMost) "🍽️" else "👟", "No ${kind.label.lowercase()} data ${periodWords(period)}", emptyBody)
        } else {
            val unit = kind.unit
            val dataDays = bars.sumOf { it.dataDays }
            val hitDays = bars.sumOf { it.hitDays }
            val average = logged.sumOf { it.value!! * it.dataDays } / dataDays.coerceAtLeast(1)
            val anyGoal = bars.any { it.goal != null }
            val summary = buildString {
                append("Average ${whole(average)} $unit a day")
                if (anyGoal) {
                    append(if (kind.atMost) " · under the limit on $hitDays of $dataDays days"
                    else " · goal hit on $hitDays of $dataDays days")
                }
            }
            Text(summary, style = BbhType.BodySmall, color = Bbh.Muted)

            var selected by remember(period) { mutableStateOf<Int?>(null) }
            Readout(selected?.let { i -> bars.getOrNull(i)?.let { barReadout(kind, it) } })

            val top = Trends.niceCeil(bars.maxOf { maxOf(it.value ?: 0.0, it.goal ?: 0.0) })
            val reveal = rememberChartReveal(period)
            val success = Bbh.Success
            val danger = Bbh.Danger
            val normal = Bbh.Primary
            ChartFrame(
                left = listOf(whole(top), "0"),
                labels = dateLabels(bars.map { it.from }),
            ) { m ->
                ChartCanvas(
                    ChartSeries(
                        count = bars.size,
                        bars = bars.map { b -> b.value?.let { (it / top).toFloat() } },
                        barColors = bars.map { colorOf(it, success, danger, normal) },
                        faded = bars.map { it.dimmed },
                        ticks = bars.map { b -> b.goal?.let { (it / top).toFloat() } },
                        tickColor = Bbh.Text,
                    ),
                    selected, { selected = it }, { reveal.value }, m,
                )
            }
            Legend(
                listOfNotNull(
                    "Each bar is a day's ${kind.label.lowercase()}; over three months, each bar is a 7-day average.",
                    if (anyGoal) "The tick across a bar is that day's ${if (kind.atMost) "limit" else "goal"}." else null,
                    if (kind.atMost && anyGoal) "Green: under the limit. Red: over it." else null,
                    if (!kind.atMost && anyGoal) "Green: goal hit." else null,
                    if (bars.any { it.dimmed }) "Faded: the food diary wasn't marked complete that day." else null,
                    "Tap a bar to read it.",
                ).joinToString(" "),
            ) {
                if (kind.atMost && !anyGoal) {
                    // Show only: no limit was set on any of these days, so nothing to be under.
                    LegendItem(normal, "Logged")
                } else if (kind.atMost) {
                    LegendItem(success, "Under the limit")
                    LegendItem(danger, "Over the limit")
                } else {
                    LegendItem(success, "Goal hit")
                    LegendItem(normal, "Short of it")
                }
                if (anyGoal) LegendItem(Bbh.Text, if (kind.atMost) "Limit" else "Goal", line = true)
                if (bars.any { it.dimmed }) LegendItem(normal.copy(alpha = .32f), "Food diary not complete")
            }
        }
    }
}

private fun colorOf(b: TrendBar, success: Color, danger: Color, normal: Color): Color = when {
    b.over -> danger
    b.hit -> success
    else -> normal
}

private fun barReadout(kind: TargetKind, b: TrendBar): String {
    val unit = kind.unit
    val head = span(b.from, b.to)
    val value = b.value ?: return "$head · no data"
    val word = if (kind.atMost) "limit" else "goal"
    return if (b.days == 1) {
        buildString {
            append("$head · ${whole(value)} $unit")
            b.goal?.let { append(" · $word ${whole(it)}") }
            when {
                b.over -> append(" · over")
                b.hit -> append(if (kind.atMost) " · under ✓" else " · hit ✓")
            }
            if (b.dimmed) append(" · diary not complete")
        }
    } else {
        buildString {
            append("$head · ${whole(value)} $unit a day on average")
            if (b.goal != null) {
                append(if (kind.atMost) " · under the limit ${b.hitDays} of ${b.dataDays} days"
                else " · goal hit ${b.hitDays} of ${b.dataDays} days")
            }
            if (b.dimDays > 0) append(" · diary not complete on ${b.dimDays}")
        }
    }
}

// ---- XP and heat: two charts, each with one scale

/** "+56", "+1.2k": a bar's XP, short enough to sit over a narrow bar. */
private fun xpLabel(xp: Long): String = when {
    xp >= 10_000 -> "+${xp / 1000}k"
    xp >= 1_000 -> "+%.1fk".format(xp / 1000.0)
    else -> "+$xp"
}

/** XP earned as bars on one scale, each labelled with its figure; level-ups marked. */
@Composable
internal fun XpChart(bars: List<XpBar>, period: TrendPeriod) {
    SystemPanel(Modifier.fillMaxWidth(), title = "XP") {
        if (bars.isEmpty()) {
            ChartEmpty("⚗️", "No XP ${periodWords(period)}", "Check off quests on Today and your XP shows up here.")
        } else {
            val earned = bars.sumOf { it.xp }
            val ups = bars.mapNotNull { it.levelUp }
            Text(
                "+${whole(earned.toDouble())} XP ${periodWords(period)}" +
                    when (ups.size) {
                        0 -> ""
                        1 -> " · reached level ${ups.single()}"
                        else -> " · ${ups.size} level-ups, now level ${ups.max()}"
                    },
                style = BbhType.BodySmall, color = Bbh.Muted,
            )
            var selected by remember(period) { mutableStateOf<Int?>(null) }
            Readout(selected?.let { i ->
                val b = bars.getOrNull(i) ?: return@let null
                buildString {
                    append("${span(b.from, b.to)} · +${whole(b.xp.toDouble())} XP")
                    b.levelUp?.let { append(" · reached level $it") }
                }
            })
            val top = Trends.niceCeil(bars.maxOf { it.xp }.toDouble())
            val reveal = rememberChartReveal(period)
            ChartFrame(
                left = listOf(whole(top), "0"),
                labels = dateLabels(bars.map { it.from }),
            ) { m ->
                ChartCanvas(
                    ChartSeries(
                        count = bars.size,
                        bars = bars.map { (it.xp / top).toFloat() },
                        barColors = bars.map { Bbh.Primary },
                        barLabels = bars.map { xpLabel(it.xp) },
                        marks = bars.map { it.levelUp != null },
                        markColor = Bbh.Warning,
                    ),
                    selected, { selected = it }, { reveal.value }, m,
                )
            }
            Legend(
                "Each bar is the XP a day earned, after any heat tax and with milestone payouts in" +
                    (if (period.bucketDays > 1) "; over three months, each bar adds up 7 days" else "") +
                    ". XP lost to a weak day isn't taken off here: the score audit on the Player tab shows it. " +
                    "Tap a bar to read it.",
            ) {
                LegendItem(Bbh.Primary, if (period.bucketDays > 1) "XP earned each week" else "XP earned each day")
                if (ups.isNotEmpty()) LegendItem(Bbh.Warning, "Level up", dot = true)
            }
        }
    }
}

/** Heat at the end of each day, 0 to [Ledger.HEAT_MAX], as a line with a dot on every day. */
@Composable
internal fun HeatChart(bars: List<XpBar>, period: TrendPeriod) {
    SystemPanel(Modifier.fillMaxWidth(), title = "HEAT") {
        val points = bars.filter { it.heat != null }
        if (points.isEmpty()) {
            ChartEmpty("🌡️", "No heat ${periodWords(period)}", "Heat shows up here once you've had a day on the game.")
        } else {
            val now = points.last().heat!!
            val peak = points.maxOf { it.heat!! }
            Text("Heat $now now · highest $peak ${periodWords(period)}", style = BbhType.BodySmall, color = Bbh.Muted)
            var selected by remember(period) { mutableStateOf<Int?>(null) }
            Readout(selected?.let { i ->
                val b = bars.getOrNull(i) ?: return@let null
                val heat = b.heat ?: return@let "${span(b.from, b.to)} · no heat yet"
                "${span(b.from, b.to)} · heat $heat" + if (b.days > 1) " at the end" else ""
            }, hint = "Tap a point to see its numbers.")
            val heatMax = Ledger.HEAT_MAX.toFloat()
            val reveal = rememberChartReveal(period)
            val scaled = bars.map { b -> b.heat?.let { it / heatMax } }
            ChartFrame(
                left = listOf("${Ledger.HEAT_MAX}", "0"),
                labels = dateLabels(bars.map { it.from }),
            ) { m ->
                ChartCanvas(
                    ChartSeries(
                        count = bars.size,
                        line = scaled, lineColor = Bbh.Danger,
                        points = scaled, pointColor = Bbh.Danger,
                    ),
                    selected, { selected = it }, { reveal.value }, m,
                )
            }
            Legend(
                "Heat as each day ended" + (if (period.bucketDays > 1) " (each point ends a 7-day run)" else "") +
                    ", from 0 to ${Ledger.HEAT_MAX}. Misses and skips add heat; good days cool it. " +
                    "Higher heat taxes the XP you earn. Tap a point to read it.",
            ) {
                LegendItem(Bbh.Danger, "Heat at the end of the day (0–${Ledger.HEAT_MAX})", line = true)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(info: String? = null, content: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        content()
        if (info != null) InfoTip(info, Modifier.align(Alignment.CenterVertically), title = "Reading this chart")
    }
}
