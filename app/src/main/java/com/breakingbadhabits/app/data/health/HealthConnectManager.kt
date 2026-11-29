package com.breakingbadhabits.app.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.permission.HealthPermission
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
import com.breakingbadhabits.core.ExerciseKind
import com.breakingbadhabits.core.HealthDay
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.reflect.KClass

enum class HealthStatus { UNAVAILABLE, NEEDS_UPDATE, NEEDS_PERMISSION, CONNECTED }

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
    )

    private val _status = MutableStateFlow(HealthStatus.NEEDS_PERMISSION)
    val status: StateFlow<HealthStatus> = _status.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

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

    /** Pull the last [days] days (today included) into the database. */
    suspend fun sync(days: Long = 14): Boolean {
        if (refreshStatus() != HealthStatus.CONNECTED) return false
        val client = client() ?: return false
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val start = today.minusDays(days - 1)
        val startTime = start.atStartOfDay()
        val endTime = today.plusDays(1).atStartOfDay()
        val instantRange = TimeRangeFilter.between(startTime.atZone(zone).toInstant(), endTime.atZone(zone).toInstant())

        return runCatching {
            val byDay = (0 until days).associate { start.plusDays(it) to HealthDay(start.plusDays(it)) }.toMutableMap()

            fun has(type: KClass<out Record>) = HealthPermission.getReadPermission(type) in granted

            // Steps and calories: Health Connect de-duplicates overlapping sources itself when
            // aggregating, which reading raw records would not.
            val metrics = buildSet<AggregateMetric<*>> {
                if (has(StepsRecord::class)) add(StepsRecord.COUNT_TOTAL)
                if (has(NutritionRecord::class)) add(NutritionRecord.ENERGY_TOTAL)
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
                        caloriesIn = bucket.result[NutritionRecord.ENERGY_TOTAL]?.inKilocalories
                            ?.takeIf { it > 0.0 },
                    )
                }
            }

            if (has(NutritionRecord::class)) {
                val meals = client.readRecords(ReadRecordsRequest(NutritionRecord::class, instantRange)).records
                meals.groupBy { it.startTime.atZone(zone).toLocalDate() }.forEach { (date, records) ->
                    val current = byDay[date] ?: return@forEach
                    byDay[date] = current.copy(mealsLogged = countMeals(records, zone))
                }
            }

            if (has(WeightRecord::class)) {
                val weights = client.readRecords(ReadRecordsRequest(WeightRecord::class, instantRange)).records
                weights.groupBy { it.time.atZone(zone).toLocalDate() }.forEach { (date, records) ->
                    val current = byDay[date] ?: return@forEach
                    byDay[date] = current.copy(weightLb = records.maxBy { it.time }.weight.inPounds)
                }
            }

            if (has(ExerciseSessionRecord::class)) {
                val sessions = client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, instantRange)).records
                sessions.groupBy { it.startTime.atZone(zone).toLocalDate() }.forEach { (date, records) ->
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
            true
        }.getOrElse {
            _lastError.value = it.message ?: it.javaClass.simpleName
            false
        }
    }

    /**
     * Meals in a day. Cronometer files food under its diary groups, which arrive as meal types —
     * so distinct meal types are the meals. Records with no meal type are counted by the hour
     * they were eaten, so a burst of entries for one sitting counts once.
     */
    private fun countMeals(records: List<NutritionRecord>, zone: ZoneId): Int {
        val typed = records.filter { it.mealType != MealType.MEAL_TYPE_UNKNOWN }.map { it.mealType }.toSet()
        val untypedHours = records.filter { it.mealType == MealType.MEAL_TYPE_UNKNOWN }
            .map { it.startTime.atZone(zone).hour }.toSet()
        return typed.size + untypedHours.size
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
