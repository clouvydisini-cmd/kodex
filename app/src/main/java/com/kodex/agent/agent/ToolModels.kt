package com.kodex.agent.agent

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

data class ToolSpec(
    val name: String,
    val description: String,
    val parameters: JsonObject
)

data class ToolCall(
    val name: String,
    val arguments: JsonObject
)

data class ToolExecutionResult(
    val success: Boolean,
    val output: String
)

sealed interface ToolParseResult {
    data object None : ToolParseResult
    data class Call(val call: ToolCall, val visibleText: String) : ToolParseResult
    data class Invalid(val error: String, val visibleText: String) : ToolParseResult
}

fun JsonObject.stringArg(key: String, default: String = ""): String {
    val element = this[key] ?: return default
    if (element is JsonNull) return default
    return runCatching { element.jsonPrimitive.contentOrNull }.getOrNull() ?: default
}

fun JsonObject.optStringArg(key: String): String? {
    val value = stringArg(key, "")
    return value.ifBlank { null }
}

fun JsonObject.intArg(key: String, default: Int): Int =
    stringArg(key, "").toIntOrNull() ?: default

fun JsonObject.boolArg(key: String, default: Boolean): Boolean {
    val element = this[key] ?: return default
    if (element is JsonNull) return default
    return runCatching {
        element.jsonPrimitive.booleanOrNull ?: element.jsonPrimitive.contentOrNull?.toBooleanStrictOrNull()
    }.getOrNull() ?: default
}

fun JsonObject.objArg(key: String): JsonObject? = this[key] as? JsonObject

fun JsonPrimitive.stringOrEmpty(): String = contentOrNull.orEmpty()

fun truncateOutput(text: String, max: Int = 24_000): String {
    if (text.length <= max) return text
    val head = text.take(max - 1500)
    val tail = text.takeLast(1200)
    return "$head\n\n... [output dipotong: ${text.length - head.length - tail.length} karakter] ...\n\n$tail"
}
