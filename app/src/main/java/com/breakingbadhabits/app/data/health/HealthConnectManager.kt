package com.breakingbadhabits.app.data.health

import com.breakingbadhabits.app.util.GameClock
import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.breakingbadhabits.app.data.db.BbhDatabase
import com.breakingbadhabits.app.data.db.toEntity
import com.breakingbadhabits.app.data.db.toHealthDay
import com.breakingbadhabits.core.AutoRule
import com.breakingbadhabits.core.ExerciseKind
import com.breakingbadhabits.core.HabitCodec
import com.breakingbadhabits.core.HealthDay
import com.breakingbadhabits.core.NutritionEntry
import com.breakingbadhabits.core.Supplements
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.reflect.KClass

enum class HealthStatus { UNAVAILABLE, NEEDS_UPDATE, NEEDS_PERMISSION, CONNECTED }

/** Whether Health Connect can be read while the app is closed (needed for background sync). */
enum class BackgroundAccess { UNSUPPORTED, NOT_GRANTED, GRANTED }

/** One nutrition record exactly as Health Connect handed it over, for the food log in Settings. */
data class FoodEntry(
    val time: java.time.LocalTime,
    val mealType: String,
    val name: String?,
    val kcal: Double?,
    /** Package of the app that wrote it. */
    val source: String,
) {
    val asEntry: NutritionEntry get() = NutritionEntry(time.hour * 60 + time.minute, name, kcal)
}

/** What the last sync saw, so the Vitals screen can say exactly what happened. */
data class SyncReport(
    val at: Long,
    val days: Int,
    /** Data type → granted? (Steps, Food, Weight, Workouts) */
    val granted: Map<String, Boolean>,
    /** Data type → number of days that had any of it. */
    val found: Map<String, Int>,
    val error: String? = null,
)

/**
 * Reads steps, food (Cronometer writes its diary into Health Connect as nutrition records),
 * weight and workouts, sums them per day, and stores the days in Room. Read-only: nothing is ever
 * written to Health Connect.
 *
 * Every failure is quiet. A sync that can't run leaves the last good numbers in place; the game
 * must never stop working because Health Connect is having a bad day.
 */
@Singleton
class HealthConnectManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: BbhDatabase,
) {
    val permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(NutritionRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
    )

    /** Asked for separately from the data types: it only matters for the background sync. */
    val backgroundPermission: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

    private val _background = MutableStateFlow(BackgroundAccess.UNSUPPORTED)
    val background: StateFlow<BackgroundAccess> = _background.asStateFlow()

    /**
     * Background reading is a newer Health Connect feature, so availability is checked before
     * the permission is ever asked for. Any failure reads as "unsupported", which simply leaves
     * syncing to the times the app is open.
     */
    suspend fun refreshBackgroundAccess(): BackgroundAccess {
        val client = client()
        val access = if (client == null) BackgroundAccess.UNSUPPORTED else runCatching {
            val available = client.features.getFeatureStatus(
                HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND
            ) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
            when {
                !available -> BackgroundAccess.UNSUPPORTED
                backgroundPermission in client.permissionController.getGrantedPermissions() -> BackgroundAccess.GRANTED
                else -> BackgroundAccess.NOT_GRANTED
            }
        }.getOrDefault(BackgroundAccess.UNSUPPORTED)
        _background.value = access
        return access
    }

    private val _status = MutableStateFlow(HealthStatus.NEEDS_PERMISSION)
    val status: StateFlow<HealthStatus> = _status.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _todayFood = MutableStateFlow<List<FoodEntry>>(emptyList())
    /** Today's raw nutrition records from the last sync: shows how the source app reports meals. */
    val todayFood: StateFlow<List<FoodEntry>> = _todayFood.asStateFlow()

    private val _recentNames = MutableStateFlow<List<String>>(emptyList())
    /**
     * Entry names from the synced days, most recent first: one-tap suggestions for the vitamin
     * quest's name. Memory only, like [todayFood]; never stored.
     */
    val recentNames: StateFlow<List<String>> = _recentNames.asStateFlow()

    private val _report = MutableStateFlow<SyncReport?>(null)
    val report: StateFlow<SyncReport?> = _report.asStateFlow()

    /** Opens Health Connect's own screen, where this app's access can be changed. */
    fun settingsIntent(): android.content.Intent =
        android.content.Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)

    fun permissionContract() = PermissionController.createRequestPermissionResultContract()

    private fun client(): HealthConnectClient? =
        if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE)
            runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull()
        else null

    suspend fun refreshStatus(): HealthStatus {
        val sdk = HealthConnectClient.getSdkStatus(context)
        val status = when {
            sdk == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthStatus.NEEDS_UPDATE
            sdk != HealthConnectClient.SDK_AVAILABLE -> HealthStatus.UNAVAILABLE
            else -> {
                val granted = runCatching {
                    client()?.permissionController?.getGrantedPermissions().orEmpty()
                }.getOrDefault(emptySet())
                if (granted.containsAll(permissions)) HealthStatus.CONNECTED
                // Partial grants still sync what they can.
                else if (granted.any { it in permissions }) HealthStatus.CONNECTED
                else HealthStatus.NEEDS_PERMISSION
            }
        }
        _status.value = status
        return status
    }

    private val oneAtATime = Mutex()

    /**
     * Pull the last [days] days (today included) into the database. One at a time: of two reads
     * side by side, the older one could finish last and put back a day without its newest entry.
     */
    suspend fun sync(days: Long = 14): Boolean = oneAtATime.withLock { pull(days) }

    /**
     * Every nutrition record in [range]. Health Connect hands records over a page at a time (1,000,
     * oldest first), so a single read of a very full two weeks would leave out the newest.
     */
    private suspend fun allNutrition(client: HealthConnectClient, range: TimeRangeFilter): List<NutritionRecord> {
        val all = mutableListOf<NutritionRecord>()
        var token: String? = null
        do {
            val page = client.readRecords(ReadRecordsRequest(NutritionRecord::class, range, pageToken = token))
            all += page.records
            token = page.pageToken
        } while (!token.isNullOrEmpty()) // some versions end with "" rather than null
        return all
    }

    private suspend fun pull(days: Long): Boolean {
        val status = refreshStatus()
        if (status != HealthStatus.CONNECTED) {
            _report.value = SyncReport(System.currentTimeMillis(), days.toInt(), emptyMap(), emptyMap(),
                error = when (status) {
                    HealthStatus.NEEDS_PERMISSION -> "No permissions granted yet"
                    HealthStatus.NEEDS_UPDATE -> "Health Connect needs an update"
                    else -> "Health Connect isn't available"
                })
            return false
        }
        val client = client() ?: return false
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        val grantedByType = mapOf(
            "Steps" to (HealthPermission.getReadPermission(StepsRecord::class) in granted),
            "Food" to (HealthPermission.getReadPermission(NutritionRecord::class) in granted),
            "Weight" to (HealthPermission.getReadPermission(WeightRecord::class) in granted),
            "Workouts" to (HealthPermission.getReadPermission(ExerciseSessionRecord::class) in granted),
            "Activity burn" to (HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) in granted),
        )
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val start = today.minusDays(days - 1)
        // Days end at the hour set in Settings (4am by default), so a 1am snack counts for the
        // night before: every day here runs from that hour to the same hour next day.
        val startTime = GameClock.startOf(start)
        val endTime = GameClock.startOf(today.plusDays(1))
        val instantRange = TimeRangeFilter.between(startTime.atZone(zone).toInstant(), endTime.atZone(zone).toInstant())
        // Nutrition is read from the first day's 12:00am: an entry keeps the calendar day
        // Cronometer filed it under (its stamp's date), whatever the day end.
        val nutritionRange = TimeRangeFilter.between(start.atStartOfDay(zone).toInstant(), endTime.atZone(zone).toInstant())

        return runCatching {
            val byDay = (0 until days).associate { start.plusDays(it) to HealthDay(start.plusDays(it)) }.toMutableMap()

            fun has(type: KClass<out Record>) = HealthPermission.getReadPermission(type) in granted

            // Steps and calories: Health Connect de-duplicates overlapping sources itself when
            // aggregating, which reading raw records would not.
            val metrics = buildSet<AggregateMetric<*>> {
                if (has(StepsRecord::class)) add(StepsRecord.COUNT_TOTAL)
                if (has(ActiveCaloriesBurnedRecord::class)) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            }
            if (metrics.isNotEmpty()) {
                client.aggregateGroupByPeriod(
                    AggregateGroupByPeriodRequest(
                        metrics = metrics,
                        timeRangeFilter = TimeRangeFilter.between(startTime, endTime),
                        timeRangeSlicer = Period.ofDays(1),
                    )
                ).forEach { bucket ->
                    val date = bucket.startTime.toLocalDate()
                    val current = byDay[date] ?: return@forEach
                    byDay[date] = current.copy(
                        steps = bucket.result[StepsRecord.COUNT_TOTAL],
                        activeCalories = bucket.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]
                            ?.inKilocalories?.takeIf { it > 0.0 },
                    )
                }
            }

            if (has(NutritionRecord::class)) {
                val meals = allNutrition(client, nutritionRange)
                _todayFood.value = meals
                    .filter { GameClock.nutritionDateOf(it.startTime, zone) == GameClock.today() }
                    .sortedBy { it.startTime }
                    .map { r ->
                        FoodEntry(
                            time = r.startTime.atZone(zone).toLocalTime(),
                            mealType = mealLabel(r.mealType),
                            name = r.name,
                            kcal = r.energy?.inKilocalories,
                            source = r.metadata.dataOrigin.packageName,
                        )
                    }
                fun entry(r: NutritionRecord): NutritionEntry {
                    val t = r.startTime.atZone(zone).toLocalTime()
                    return NutritionEntry(t.hour * 60 + t.minute, r.name, r.energy?.inKilocalories)
                }
                _recentNames.value = Supplements.nameSuggestions(meals.map { GameClock.nutritionDateOf(it.startTime, zone) to entry(it) })
                // The vitamin quests: only whether each matched and when is kept, never the names.
                val watched = runCatching {
                    db.habits().all().map { HabitCodec.decodeAutoRule(it.autoRule) }
                        .filterIsInstance<AutoRule.SupplementLogged>()
                }.getOrDefault(emptyList())
                val watchedKeys = watched.map { it.key }.toSet()
                val stored = db.healthDays().all().associate { it.date to it.toHealthDay().supplementsAt }
                val byDate = meals.groupBy { GameClock.nutritionDateOf(it.startTime, zone) }
                byDay.keys.toList().forEach { date ->
                    val records = byDate[date].orEmpty()
                    val current = byDay.getValue(date)
                    byDay[date] = current.copy(
                        // Summed here, not aggregated by Health Connect, so calories follow
                        // Cronometer's diary day like the entries above.
                        caloriesIn = records.sumOf { it.energy?.inKilocalories ?: 0.0 }.takeIf { it > 0.0 },
                        mealsLogged = foodEntries(records),
                        supplementsAt = Supplements.merge(
                            stored[date.toString()], Supplements.firstMatches(records.map(::entry), watched),
                            watchedKeys, hadEntries = records.isNotEmpty(),
                        ),
                    )
                }
            }

            if (has(WeightRecord::class)) {
                val weights = client.readRecords(ReadRecordsRequest(WeightRecord::class, instantRange)).records
                weights.groupBy { GameClock.dateOf(it.time, zone) }.forEach { (date, records) ->
                    val current = byDay[date] ?: return@forEach
                    byDay[date] = current.copy(weightLb = records.maxBy { it.time }.weight.inPounds)
                }
            }

            if (has(ExerciseSessionRecord::class)) {
                val sessions = client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, instantRange)).records
                sessions.groupBy { GameClock.dateOf(it.startTime, zone) }.forEach { (date, records) ->
                    val current = byDay[date] ?: return@forEach
                    byDay[date] = current.copy(
                        exercises = records.map { kindOf(it.exerciseType) }.toSet(),
                        exerciseMinutes = records.sumOf {
                            java.time.Duration.between(it.startTime, it.endTime).toMinutes().coerceAtLeast(0)
                        },
                    )
                }
            }

            val now = Instant.now().toEpochMilli()
            db.healthDays().upsertAll(byDay.values.map { it.toEntity(now) })
            _lastError.value = null
            val values = byDay.values
            _report.value = SyncReport(
                at = now, days = days.toInt(), granted = grantedByType,
                found = mapOf(
                    "Steps" to values.count { (it.steps ?: 0) > 0 },
                    "Food" to values.count { it.caloriesIn != null || it.mealsLogged > 0 },
                    "Weight" to values.count { it.weightLb != null },
                    "Workouts" to values.count { it.exercises.isNotEmpty() },
                    "Activity burn" to values.count { it.activeCalories != null },
                ),
            )
            true
        }.getOrElse {
            val message = it.message ?: it.javaClass.simpleName
            _lastError.value = message
            _report.value = SyncReport(System.currentTimeMillis(), days.toInt(), grantedByType, emptyMap(), error = message)
            false
        }
    }

    /**
     * Food records with calories: zero-kcal records (a vitamin, a supplement) aren't food. Not a
     * meal count: Cronometer sends no meal names to Health Connect and its times aren't reliable
     * (a whole day can be logged at once), so the app doesn't guess meals.
     */
    private fun foodEntries(records: List<NutritionRecord>): Int =
        records.count { (it.energy?.inKilocalories ?: 0.0) > 0.0 }

    /** The record's meal type as Health Connect gave it, for the raw food list. */
    private fun mealLabel(type: Int): String = when (type) {
        MealType.MEAL_TYPE_BREAKFAST -> "Breakfast"
        MealType.MEAL_TYPE_LUNCH -> "Lunch"
        MealType.MEAL_TYPE_DINNER -> "Dinner"
        MealType.MEAL_TYPE_SNACK -> "Snack"
        else -> "No meal label"
    }

    private fun kindOf(type: Int): ExerciseKind = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> ExerciseKind.WALKING
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> ExerciseKind.WALKING
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> ExerciseKind.RUNNING
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> ExerciseKind.YOGA
        ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> ExerciseKind.PILATES
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> ExerciseKind.STRENGTH
        ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS -> ExerciseKind.CALISTHENICS
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> ExerciseKind.HIIT
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> ExerciseKind.CYCLING
        else -> ExerciseKind.OTHER
    }
}
