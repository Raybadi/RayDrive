package com.drdisagree.teledrive.core.ai.tools

import com.drdisagree.teledrive.core.ai.AiToolSpec
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Only the plain parts of JSON Schema, which every provider accepts. */
internal class ToolSchema {

    private val fields = linkedMapOf<String, JsonObject>()
    private val required = mutableListOf<String>()

    fun text(name: String, about: String, need: Boolean = false) = add(name, need) {
        put("type", "string")
        put("description", about)
    }

    fun choice(name: String, about: String, values: List<String>, need: Boolean = false) = add(name, need) {
        put("type", "string")
        put("description", about)
        put("enum", JsonArray(values.map(::JsonPrimitive)))
    }

    fun number(name: String, about: String, need: Boolean = false) = add(name, need) {
        put("type", "number")
        put("description", about)
    }

    fun flag(name: String, about: String, need: Boolean = false) = add(name, need) {
        put("type", "boolean")
        put("description", about)
    }

    fun texts(name: String, about: String, need: Boolean = false, values: List<String>? = null) = add(name, need) {
        put("type", "array")
        put("description", about)
        put("items", buildJsonObject {
            put("type", "string")
            if (values != null) put("enum", JsonArray(values.map(::JsonPrimitive)))
        })
    }

    fun child(name: String, about: String, need: Boolean = false, fill: ToolSchema.() -> Unit) = add(name, need) {
        ToolSchema().apply(fill).build().forEach { (key, value) -> put(key, value) }
        put("description", about)
    }

    fun children(name: String, about: String, need: Boolean = false, fill: ToolSchema.() -> Unit) = add(name, need) {
        put("type", "array")
        put("description", about)
        put("items", ToolSchema().apply(fill).build())
    }

    fun build(): JsonObject = buildJsonObject {
        put("type", "object")
        put("properties", JsonObject(fields))
        if (required.isNotEmpty()) put("required", JsonArray(required.map(::JsonPrimitive)))
    }

    private fun add(name: String, need: Boolean, fill: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) {
        fields[name] = buildJsonObject(fill)
        if (need) required += name
    }
}

internal fun tool(
    name: String,
    about: String,
    schema: ToolSchema.() -> Unit = {},
    prepare: suspend (ToolArgs) -> Prepared
) = AppTool(AiToolSpec(name, about, ToolSchema().apply(schema).build()), prepare)
