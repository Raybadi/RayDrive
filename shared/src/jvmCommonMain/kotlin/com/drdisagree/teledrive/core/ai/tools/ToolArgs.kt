package com.drdisagree.teledrive.core.ai.tools

import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/** Models send numbers as text and single values where a list belongs, so reading is lenient. */
class ToolArgs(private val json: JsonObject) {

    fun text(key: String): String? =
        (json[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }

    fun need(key: String): String = text(key) ?: throw ToolException("Missing \"$key\".")

    fun number(key: String): Double? =
        (json[key] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }

    fun flag(key: String): Boolean? =
        (json[key] as? JsonPrimitive)?.let { it.booleanOrNull ?: it.contentOrNull?.toBooleanStrictOrNull() }

    fun texts(key: String): List<String> = when (val value = json[key]) {
        is JsonArray -> value.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
        is JsonPrimitive -> listOfNotNull(value.contentOrNull?.trim())
        else -> emptyList()
    }.filter { it.isNotEmpty() && it != "null" }

    fun child(key: String): ToolArgs? = (json[key] as? JsonObject)?.let(::ToolArgs)

    fun children(key: String): List<ToolArgs> =
        (json[key] as? JsonArray)?.filterIsInstance<JsonObject>()?.map(::ToolArgs).orEmpty()

    fun raw(key: String): JsonObject? = json[key] as? JsonObject

    fun day(key: String): Long? = text(key)?.let { value ->
        val day = runCatching { LocalDate.parse(value.take(ISO_DAY)) }.getOrNull()
            ?: throw ToolException("\"$key\" must be a date like 2026-01-31.")
        day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    val isEmpty: Boolean get() = json.isEmpty()

    private companion object {
        const val ISO_DAY = 10
    }
}
