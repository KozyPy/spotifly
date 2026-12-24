package com.spotifly.app.util

import java.util.Locale

fun formatMs(ms: Long): String {
    val safe = if (ms < 0) 0 else ms
    val totalSeconds = (safe / 1000L).toInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

fun decodeHtmlEntities(input: String): String {
    if (!input.contains('&')) return input
    var result = input

    val numeric = Regex("&#(x?)([0-9a-fA-F]+);")
    result = numeric.replace(result) { match ->
        val radix = if (match.groupValues[1].isEmpty()) 10 else 16
        val code = match.groupValues[2].toIntOrNull(radix)
        if (code != null && code > 0 && code <= 0x10FFFF) {
            String(Character.toChars(code))
        } else {
            match.value
        }
    }

    val named = mapOf(
        "quot" to "\"",
        "apos" to "'",
        "amp" to "&",
        "lt" to "<",
        "gt" to ">",
        "nbsp" to " "
    )
    val namedRegex = Regex("&([a-zA-Z]+);")
    result = namedRegex.replace(result) { match ->
        named[match.groupValues[1].lowercase(Locale.US)] ?: match.value
    }
    return result.replace(Regex("<[^>]+>"), "").trim()
}
