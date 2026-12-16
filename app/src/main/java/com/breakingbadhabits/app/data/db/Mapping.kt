package com.breakingbadhabits.app.data.db

import com.breakingbadhabits.app.util.GameClock
import com.breakingbadhabits.core.Checkin
import com.breakingbadhabits.core.DayMark
import com.breakingbadhabits.core.MarkKind
import com.breakingbadhabits.core.Milestone
import com.breakingbadhabits.core.MilestoneEntry
import com.breakingbadhabits.core.MilestoneMeasure
import com.breakingbadhabits.core.ExerciseKind
import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.HabitCodec
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.HealthDay
import com.breakingbadhabits.core.Supplements
import java.time.LocalDate

private fun date(iso: String): LocalDate = runCatching { LocalDate.parse(iso) }.getOrDefault(GameClock.today())

fun HabitEntity.toHabit(): Habit {
    val rule = HabitCodec.decodeAutoRule(autoRule)
    return toHabit(rule)
}

private fun HabitEntity.toHabit(rule: AutoRule) = Habit(
    id = id,
    name = name,
    emoji = emoji,
    schedule = HabitCodec.decodeSchedule(schedule),
    // The food diary is one check a day; old "3 meals" quests became it, so their 3 becomes 1.
    target = if (rule is AutoRule.FoodDiaryComplete) 1 else target.coerceAtLeast(1),
    stat = HabitCodec.decodeStat(stat),
    autoRule = rule,
    createdOn = date(createdOn),
    archived = archived,
    sortOrder = sortOrder,
    link = link,
    handToo = HabitCodec.decodeHandToo(autoRule),
    appGate = HabitCodec.decodeAppGate(autoRule),
    offWorkout = HabitCodec.decodeOffWorkout(autoRule),
    workoutQuestId = HabitCodec.decodeWorkoutQuestId(autoRule),
    dueOn = dueOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
)

fun Habit.toEntity() = HabitEntity(
    id = id,
    name = name,
    emoji = emoji,
    schedule = HabitCodec.encode(schedule),
    target = target,
    stat = stat.name,
    autoRule = HabitCodec.encodeAuto(autoRule, handToo, appGate, offWorkout, workoutQuestId),
    createdOn = createdOn.toString(),
    archived = archived,
    sortOrder = sortOrder,
    link = link?.takeIf { it.isNotBlank() },
    dueOn = dueOn?.toString(),
)

fun CheckinEntity.toCheckin() = Checkin(habitId, date(date), count)

fun HealthDayEntity.toHealthDay() = HealthDay(
    date = date(date),
    steps = steps,
    caloriesIn = caloriesIn,
    mealsLogged = mealsLogged,
    weightLb = weightLb,
    exercises = exercises.split(',').mapNotNull { n -> ExerciseKind.entries.firstOrNull { it.name == n } }.toSet(),
    exerciseMinutes = exerciseMinutes,
    activeCalories = activeCalories,
    supplementsAt = Supplements.decode(supplements),
)

fun HealthDay.toEntity(syncedAt: Long) = HealthDayEntity(
    date = date.toString(),
    steps = steps,
    caloriesIn = caloriesIn,
    mealsLogged = mealsLogged,
    weightLb = weightLb,
    exercises = exercises.joinToString(",") { it.name },
    exerciseMinutes = exerciseMinutes,
    syncedAt = syncedAt,
    activeCalories = activeCalories,
    supplements = Supplements.encode(supplementsAt),
)

fun DayMarkEntity.toMark(): DayMark? =
    MarkKind.entries.firstOrNull { it.name == kind }?.let { DayMark(habitId, date(date), it) }

/** Null for a row this build can't read (an unknown measure from a newer build): skip, don't crash. */
fun MilestoneEntity.toMilestone(): Milestone? {
    val kind = MilestoneMeasure.entries.firstOrNull { it.name == measure } ?: return null
    return Milestone(
        id = id, name = name, emoji = emoji, measure = kind,
        startValue = startValue, targetValue = targetValue,
        startDate = date(startDate), dueDate = date(dueDate),
        unit = unit, habitId = habitId, rewardXp = rewardXp, extendedFrom = extendedFrom,
    )
}

fun Milestone.toEntity() = MilestoneEntity(
    id = id, name = name, emoji = emoji, measure = measure.name, unit = unit,
    startValue = startValue, targetValue = targetValue,
    startDate = startDate.toString(), dueDate = dueDate.toString(),
    habitId = habitId, rewardXp = rewardXp, extendedFrom = extendedFrom,
)

fun MilestoneEntryEntity.toEntry() = MilestoneEntry(milestoneId, date(date), value)
