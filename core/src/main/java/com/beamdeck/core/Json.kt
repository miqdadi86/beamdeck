package com.beamdeck.core

import org.json.JSONArray
import org.json.JSONObject

/** Builds a JSON object, keeping explicit nulls as `JSONObject.NULL`. */
fun jsonObject(vararg pairs: Pair<String, Any?>): JSONObject = JSONObject().apply {
    for ((key, value) in pairs) {
        put(key, value ?: JSONObject.NULL)
    }
}

fun jsonArray(items: Iterable<Any?>): JSONArray = JSONArray().apply {
    for (item in items) put(item)
}

fun JSONObject.string(key: String, fallback: String = ""): String {
    if (!has(key) || isNull(key)) return fallback
    return optString(key, fallback)
}

fun JSONObject.long(key: String, fallback: Long = 0L): Long {
    if (!has(key) || isNull(key)) return fallback
    return optLong(key, fallback)
}

fun JSONObject.int(key: String, fallback: Int = 0): Int {
    if (!has(key) || isNull(key)) return fallback
    return optInt(key, fallback)
}

fun JSONObject.double(key: String, fallback: Double = 0.0): Double {
    if (!has(key) || isNull(key)) return fallback
    return optDouble(key, fallback)
}

fun JSONObject.bool(key: String, fallback: Boolean = false): Boolean {
    if (!has(key) || isNull(key)) return fallback
    return optBoolean(key, fallback)
}

fun JSONObject.obj(key: String): JSONObject? {
    if (!has(key) || isNull(key)) return null
    return optJSONObject(key)
}

fun parseJsonOrNull(raw: String?): JSONObject? = try {
    if (raw.isNullOrBlank()) null else JSONObject(raw)
} catch (_: Exception) {
    null
}
