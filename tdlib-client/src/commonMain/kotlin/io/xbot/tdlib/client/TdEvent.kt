package io.xbot.tdlib.client

import io.xbot.tdlib.api.TdJson
import io.xbot.tdlib.api.TdObject
import io.xbot.tdlib.api.anyObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlin.jvm.JvmInline

// TDLib appends "@extra" and "@client_id" to an event (td/telegram/ClientJson.cpp): they are read off its end.
@JvmInline
internal value class TdEvent(private val json: String) {
    val extra: Long?
        get() {
            val end = json.lastIndexOf(TRAILING_CLIENT_ID).takeIf { it >= 0 } ?: (json.length - 1)
            val at = json.indexOf(TRAILING_EXTRA, (end - TRAILING_EXTRA.length - MAX_LONG_LENGTH).coerceAtLeast(0))
            return if (at < 0 || at >= end) null else json.substring(at + TRAILING_EXTRA.length, end).toLongOrNull()
        }

    val clientId: Int?
        get() {
            val at = json.lastIndexOf(TRAILING_CLIENT_ID)
            return if (at < 0) null else json.substring(at + TRAILING_CLIENT_ID.length, json.length - 1).toIntOrNull()
        }

    // TDLib writes "@type" first.
    val type: String get() = json.substringAfter("\"@type\":\"", "").substringBefore('"')

    val parsedExtra: Long? get() = parsed(EXTRA)?.longOrNull

    val parsedClientId: Int? get() = parsed(CLIENT_ID)?.intOrNull

    fun decode(): TdObject = TdJson.decodeFromString(anyObject, json)

    private fun parsed(field: String): JsonPrimitive? =
        TdJson.parseToJsonElement(json).jsonObject[field] as? JsonPrimitive
}

internal fun String.withExtra(extra: Long): String = "${dropLast(1)}$TRAILING_EXTRA$extra}"

private const val EXTRA = "@extra"
private const val CLIENT_ID = "@client_id"
private const val TRAILING_EXTRA = ",\"$EXTRA\":"
private const val TRAILING_CLIENT_ID = ",\"$CLIENT_ID\":"
private const val MAX_LONG_LENGTH = 20
