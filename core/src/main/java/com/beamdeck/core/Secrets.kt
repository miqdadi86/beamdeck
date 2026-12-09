package com.beamdeck.core

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

/** PIN and session-token helpers shared by the hub and the receivers. */
object Secrets {

    private val random = SecureRandom()

    /** Six digit pairing code, e.g. `418302`. */
    fun newPin(): String = String.format("%06d", random.nextInt(1_000_000))

    /** URL-safe random token used as bearer credential after pairing. */
    fun newToken(): String {
        val bytes = ByteArray(24)
        random.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }

    fun newId(): String {
        val bytes = ByteArray(9)
        random.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }

    /** Constant-time comparison to avoid leaking a PIN through timing. */
    fun matches(expected: String?, provided: String?): Boolean {
        if (expected.isNullOrEmpty() || provided.isNullOrEmpty()) return false
        return MessageDigest.isEqual(normalizeDigits(expected).toByteArray(), normalizeDigits(provided).toByteArray())
    }

    private fun normalizeDigits(value: String): String = buildString(value.length) {
        value.forEach { char ->
            append(
                when (char) {
                    in '٠'..'٩' -> ('0'.code + (char.code - '٠'.code)).toChar()
                    in '۰'..'۹' -> ('0'.code + (char.code - '۰'.code)).toChar()
                    else -> char
                },
            )
        }
    }.filterNot(Char::isWhitespace)
}
