package com.breakingbadhabits.app.data.snapshot

import com.breakingbadhabits.core.Habit
import com.breakingbadhabits.core.Ledger
import com.breakingbadhabits.core.Standing
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** This snapshot with the export's report of where you stand (core Standing) added. */
fun Snapshot.withStanding(ledger: Ledger, habits: List<Habit>): Snapshot =
    copy(computed = toJson(Standing.report(ledger, habits)))

/** Core's plain JSON values (maps, lists, strings, numbers, booleans, null) as a JsonElement. */
internal fun toJson(value: Any?): JsonElement = when (value) {
    null -> JsonNull
    is JsonElement -> value
    is String -> JsonPrimitive(value)
    is Boolean -> JsonPrimitive(value)
    is Number -> JsonPrimitive(value)
    is Map<*, *> -> JsonObject(value.entries.associate { (k, v) -> k.toString() to toJson(v) })
    is List<*> -> JsonArray(value.map(::toJson))
    else -> JsonPrimitive(value.toString())
}
