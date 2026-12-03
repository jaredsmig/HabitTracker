package com.breakingbadhabits.core

import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * What the two daily reminders say, and when they next fire. Pure, so the wording and the
 * "say nothing" cases are tested here rather than discovered on a lock screen.
 *
 * A reminder only ever carries quest counts. Budget and health figures never go into one.
 */
object Reminders {
    data class Message(val title: String, val body: String)

    const val DEFAULT_MORNING_MINUTES = 8 * 60
    const val DEFAULT_EVENING_MINUTES = 20 * 60

    /**
     * Quests still asking for something today: due, and neither skipped nor snoozed. A pause
     * day (sick, travelling) asks for nothing, so neither reminder speaks on one.
     */
    private fun open(day: DaySummary?): List<HabitDay> =
        if (day == null || day.paused) emptyList()
        else day.habits.filter { it.due && !it.skipped && !it.snoozed && !it.complete }

    private fun quests(n: Int) = if (n == 1) "1 quest" else "$n quests"

    /** Morning: today's quests are available. Nothing to do today means no notification. */
    fun morning(day: DaySummary?): Message? {
        val left = open(day).size
        if (left == 0) return null
        return Message("[SYSTEM] Daily quests available", "${quests(left)} today.")
    }

    /**
     * Evening: a warning before the day closes, sent only while something is still undone.
     * Heat is mentioned only when a miss tonight would actually add some; flexible quests
     * (N a week, one-offs, make-ups) can be left without penalty.
     */
    fun evening(day: DaySummary?): Message? {
        val left = open(day)
        if (left.isEmpty()) return null
        val atRisk = left.count { it.strict }
        val body = if (atRisk > 0) "Heat rises at midnight." else "No heat at stake tonight."
        return Message("[SYSTEM] ${quests(left.size)} left", body)
    }

    /**
     * Evening, with the stakes: the heat midnight would add and how many more quests keep the
     * level (or the banked shield). Reads the same numbers the replay will use tonight, so the
     * reminder can't promise something midnight won't do. Null when nothing is left.
     */
    fun evening(ledger: Ledger): Message? {
        val day = ledger.day(ledger.today)
        val left = open(day)
        if (left.isEmpty() || day == null) return null
        val title = "[SYSTEM] ${quests(left.size)} left"
        val share = day.doneShare
        val judged = day.heatJudged
        val safe = ledger.rules.safeShare
        // Occurrences still to finish to reach the safe line (no level lost tonight).
        val toSafe = if (share == null || judged == 0 || share >= safe - 1e-9) 0
            else kotlin.math.ceil((safe - share) * judged - 1e-9).toInt().coerceIn(1, left.size)
        val shieldCovers = toSafe > 0 && ledger.rules.shields && ledger.shields > 0
        val heat = ledger.pendingHeat
        val parts = mutableListOf<String>()
        when {
            shieldCovers -> parts += "Your shield covers tonight. Finish ${more(toSafe)} to keep it."
            toSafe > 0 -> parts += "Finish ${more(toSafe)} to lose no XP tonight."
        }
        if (heat > 0) parts.add(0, "+$heat heat at midnight, less with each one you finish.")
        if (parts.isEmpty()) parts += if (left.any { it.strict }) "No XP lost tonight." else "No heat at stake tonight."
        return Message(title, parts.joinToString(" "))
    }

    private fun more(n: Int) = if (n == 1) "1 more" else "$n more"

    /**
     * A reminder for the newer notification styles: plain words, plus the counts that draw the
     * ring and bar ([done] of [total] quests asked of you today). [classic] is the same reminder
     * in the old "[SYSTEM]" wording, for the Classic style. Counts only, like every reminder.
     */
    data class Card(
        val title: String,
        val body: String,
        val done: Int,
        val total: Int,
        /** Midnight would add heat: the notification is tinted as a warning. */
        val urgent: Boolean,
        val classic: Message,
    )

    /** Done today, among quests asked of you today (skipped and snoozed ones are left out). */
    private fun doneToday(day: DaySummary): Int =
        if (day.paused) 0 else day.habits.count { it.due && it.complete }

    /** Morning card: null exactly when [morning] would say nothing. */
    fun morningCard(day: DaySummary?): Card? {
        val classic = morning(day) ?: return null
        val left = open(day).size
        val done = doneToday(day!!)
        val body = if (done == 0) "Nothing checked off yet." else "$done of ${done + left} done already."
        return Card("${quests(left)} today", body, done, done + left, urgent = false, classic = classic)
    }

    /** Evening card, with the same stakes as [evening]: null exactly when it would say nothing. */
    fun eveningCard(ledger: Ledger, replay: Replay? = null): Card? {
        val classic = evening(ledger) ?: return null
        val day = ledger.day(ledger.today)!!
        val left = open(day).size
        val done = doneToday(day)
        val total = done + left
        val rise = (ledger.tonightHeat - day.heatAtStart).coerceAtLeast(0)
        val toCool = replay?.let { toKeepHeatDown(it, ledger) }
        val toSafe = toSafe(ledger)
        val xpLine = xpLine(ledger, toSafe)
        val (title, body) = when {
            // No replay to work it out from: the plain count.
            replay == null -> "${quests(left)} left today" to classic.body
            toCool == 0 -> "Heat won't rise tonight" to listOfNotNull(
                "${quests(left)} left.",
                xpLine ?: "No XP lost tonight either.",
            ).joinToString(" ")
            toCool != null -> "Finish ${more(toCool)} to keep heat down tonight" to listOfNotNull(
                "Otherwise heat goes up $rise at midnight.",
                if (xpLine != null && toSafe <= toCool && !shielded(ledger)) "That keeps your XP too." else xpLine,
            ).joinToString(" ")
            else -> "Heat goes up tonight" to
                "+$rise at midnight. Each quest you finish makes it less."
        }
        return Card(title, body, done, total, urgent = toCool != 0 && rise > 0, classic = classic)
    }

    /** More quests to reach the safe line (no XP lost tonight); 0 when already there. */
    private fun toSafe(ledger: Ledger): Int {
        val day = ledger.day(ledger.today) ?: return 0
        val share = day.doneShare
        val judged = day.heatJudged
        val safe = ledger.rules.safeShare
        return if (share == null || judged == 0 || share >= safe - 1e-9) 0
            else kotlin.math.ceil((safe - share) * judged - 1e-9).toInt().coerceIn(1, open(day).size.coerceAtLeast(1))
    }

    private fun shielded(ledger: Ledger) = ledger.rules.shields && ledger.shields > 0

    /** "Finish 2 more to lose no XP tonight.", the shield line, or null when no XP is at stake. */
    private fun xpLine(ledger: Ledger, toSafe: Int): String? = when {
        toSafe == 0 -> null
        shielded(ledger) -> "Your shield covers tonight's XP."
        else -> "Finish ${more(toSafe)} to lose no XP tonight."
    }

    /**
     * How many more of today's open quests you'd have to tick to keep heat from going up at
     * midnight: 0 when it won't anyway, null when ticking every hand quest still leaves it up
     * (something automatic is open). Worked out by replaying the day with quests ticked, so it
     * is the number midnight will actually use, cooling and shields included. Quests are ticked
     * in the order the day lists them; each counts once.
     */
    fun toKeepHeatDown(replay: Replay, base: Ledger): Int? {
        val day = base.day(base.today) ?: return null
        if (day.paused) return 0
        val start = day.heatAtStart
        if (base.tonightHeat <= start) return 0
        val hand = open(day).filter { it.habit.checkableByHand }
        fun coolWith(k: Int): Boolean {
            var r = replay
            for (row in hand.take(k)) {
                val date = row.lateFor ?: base.today
                r = r.withCount(row.habit.id, date, row.manual + (row.owed - row.progress).coerceAtLeast(1))
            }
            val l = runCatching { r.run() }.getOrNull() ?: return false
            val d = l.day(base.today) ?: return false
            return l.tonightHeat <= d.heatAtStart
        }
        if (hand.isEmpty() || !coolWith(hand.size)) return null
        // Fewer done never cools more, so the smallest count that works can be searched for.
        var lo = 1
        var hi = hand.size
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (coolWith(mid)) hi = mid else lo = mid + 1
        }
        return lo
    }

    // ------------------------------------------------------------------ nudge

    /** A quest counts as late this long after its usual time. */
    const val NUDGE_GRACE_MINUTES = 30

    /** How often the nudge looks again while nothing has been sent today. */
    const val NUDGE_EVERY_MINUTES = 30L

    /** A streak this long or longer is worth naming. */
    const val NUDGE_MIN_STREAK = 2

    /** A streak that midnight would break: fixed-schedule quests only, since flexible ones don't break daily. */
    private fun atRisk(h: HabitDay): Int = if (h.strict) h.streak else 0

    /**
     * The one quest worth a nudge right now, or null to stay quiet. Replaces the morning count.
     *
     *  1. Late: still open, and [nowMinute] is at least [NUDGE_GRACE_MINUTES] past its usual time
     *     ([usual], from [UsualTime]). The one highest on Today's list wins: the earliest usual
     *     time, or with [manualOrder] (you dragged your own order) the first in the day's order.
     *     "You're usually done by 7:40am. Your 4-day streak ends at midnight."
     *  2. Streak: from halfway between [startMinute] and [endMinute], an open fixed-schedule
     *     quest with no usual time yet and a streak of at least [NUDGE_MIN_STREAK] (the longest).
     *     A quest with a usual time is only ever named once it's late, never ahead of its time.
     *
     * Skipped, snoozed and done quests are never named, and a pause day says nothing.
     */
    fun nudge(
        ledger: Ledger,
        usual: Map<Long, Int>,
        nowMinute: Int,
        startMinute: Int,
        endMinute: Int,
        manualOrder: Boolean = false,
    ): Card? {
        val day = ledger.day(ledger.today) ?: return null
        val left = open(day)
        if (left.isEmpty()) return null
        val done = doneToday(day)
        val total = done + left.size
        val now = UsualTime.sortKey(clamp(nowMinute))

        val late = left
            .filter { h -> usual[h.habit.id]?.let { now >= UsualTime.sortKey(it) + NUDGE_GRACE_MINUTES } == true }
            .let { if (manualOrder) it else it.sortedBy { h -> UsualTime.sortKey(usual[h.habit.id]!!) } }
            .firstOrNull()
        if (late != null) {
            val streak = atRisk(late)
            val body = "You're usually done by ${UsualTime.format(usual[late.habit.id]!!)}." +
                if (streak >= NUDGE_MIN_STREAK) " Your $streak-day streak ends at midnight." else ""
            return nudgeCard(late, body, done, total, urgent = streak >= NUDGE_MIN_STREAK)
        }

        val half = (UsualTime.sortKey(clamp(startMinute)) + UsualTime.sortKey(clamp(endMinute))) / 2
        if (now < half) return null
        val streaky = left.filter { it.habit.id !in usual && atRisk(it) >= NUDGE_MIN_STREAK }
            .maxByOrNull { atRisk(it) } ?: return null
        val body = "${atRisk(streaky)}-day streak on the line. It ends at midnight if this stays open."
        return nudgeCard(streaky, body, done, total, urgent = true)
    }

    private fun nudgeCard(h: HabitDay, body: String, done: Int, total: Int, urgent: Boolean) = Card(
        title = "${h.habit.emoji} ${h.habit.name}".trim(),
        body = body, done = done, total = total, urgent = urgent,
        classic = Message("[SYSTEM] ${h.habit.name}", body),
    )

    /**
     * When the nudge should look next. Every [NUDGE_EVERY_MINUTES] between [startMinute] and
     * [endMinute] until one is sent; once one is sent (or the window has closed), tomorrow's start.
     */
    fun nudgeNextCheck(now: LocalDateTime, startMinute: Int, endMinute: Int, sentToday: Boolean): LocalDateTime {
        val s = clamp(startMinute)
        val start = now.toLocalDate().atTime(LocalTime.of(s / 60, s % 60))
        val e = clamp(endMinute).let { if (it <= s) 24 * 60 - 1 else it }
        val end = now.toLocalDate().atTime(LocalTime.of(e / 60, e % 60))
        return when {
            !sentToday && now.isBefore(start) -> start
            !sentToday && !now.plusMinutes(NUDGE_EVERY_MINUTES).isAfter(end) -> now.plusMinutes(NUDGE_EVERY_MINUTES)
            else -> start.plusDays(1)
        }
    }

    /** A made-up nudge for "Send a test notification" when nothing real is late. */
    val sampleNudge = Card(
        "🧾 Categorize spending", "You're usually done by 9:10am. Your 4-day streak ends at midnight.", 2, 7,
        urgent = true,
        classic = Message("[SYSTEM] Categorize spending", "You're usually done by 9:10am. Your 4-day streak ends at midnight."),
    )

    /** Made-up reminders for "Send a test notification" on a day with nothing left to remind about. */
    val sampleMorning = Card(
        "5 quests today", "2 of 7 done already.", 2, 7, urgent = false,
        classic = Message("[SYSTEM] Daily quests available", "5 quests today."),
    )
    val sampleEvening = Card(
        "Finish 3 more to keep heat down tonight", "Otherwise heat goes up 12 at midnight. That keeps your XP too.", 4, 9, urgent = true,
        classic = Message("[SYSTEM] 5 quests left", "+16 heat at midnight, less with each one you finish. Finish 2 more to lose no XP tonight."),
    )

    private fun clamp(minutesOfDay: Int) = minutesOfDay.coerceIn(0, 24 * 60 - 1)

    /** The next moment strictly after [now] when the clock reads [minutesOfDay]. */
    fun nextFire(now: LocalDateTime, minutesOfDay: Int): LocalDateTime {
        val m = clamp(minutesOfDay)
        val todayAt = now.toLocalDate().atTime(LocalTime.of(m / 60, m % 60))
        return if (todayAt.isAfter(now)) todayAt else todayAt.plusDays(1)
    }

    /** How long to wait from [now] until [nextFire]. Always positive, at most 24 hours. */
    fun delayMillis(now: LocalDateTime, minutesOfDay: Int): Long =
        Duration.between(now, nextFire(now, minutesOfDay)).toMillis().coerceAtLeast(1)

    /** "8:00 AM" for a settings row. */
    fun timeLabel(minutesOfDay: Int): String {
        val m = clamp(minutesOfDay)
        val h24 = m / 60
        val h12 = if (h24 % 12 == 0) 12 else h24 % 12
        return "%d:%02d %s".format(h12, m % 60, if (h24 < 12) "AM" else "PM")
    }
}
