package com.eta.aquilowidget.cloud

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic and request-signing helpers ported directly from aiot_probe.py
 * for the 3irobotix AIoT cloud protocol.
 */
object AquiloCrypto {
    private const val ALPHANUM = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    private val secureRandom = SecureRandom()

    fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return digest.toHexString()
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.toHexString()
    }

    /**
     * AES-128 key derived as the 16 ASCII characters md5(tenantId)[8:24].
     */
    fun aesKey(tenantId: String): ByteArray {
        return md5Hex(tenantId).substring(8, 24).toByteArray(Charsets.UTF_8)
    }

    /**
     * AES-128-ECB encryption with PKCS7/PKCS5 padding, returning Base64 without line wraps.
     */
    fun encrypt(tenantId: String, plainText: String): String {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        val keySpec = SecretKeySpec(aesKey(tenantId), "AES")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec)
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(encrypted)
    }

    /**
     * AES-128-ECB decryption with PKCS7/PKCS5 padding from Base64 ciphertext.
     */
    fun decrypt(tenantId: String, base64CipherText: String): String {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        val keySpec = SecretKeySpec(aesKey(tenantId), "AES")
        cipher.init(Cipher.DECRYPT_MODE, keySpec)
        val decoded = Base64.getDecoder().decode(base64CipherText.trim())
        val decrypted = cipher.doFinal(decoded)
        return String(decrypted, Charsets.UTF_8)
    }

    /**
     * Exact port of aiot_probe.py `_sign_data(body)`:
     * Keys and values concatenated in body insertion order.
     * - null -> "null"
     * - String -> raw value
     * - Map / List / Boolean -> compact JSON (no spaces)
     * - Number / other -> toString()
     */
    fun signData(body: Map<String, Any?>): String {
        val sb = StringBuilder()
        for ((key, value) in body) {
            sb.append(key)
            when (value) {
                null -> sb.append("null")
                is String -> sb.append(value)
                is Map<*, *>, is List<*>, is Boolean -> sb.append(toCompactJson(value))
                else -> sb.append(value.toString())
            }
        }
        return sb.toString()
    }

    /**
     * Computes the `sign` header: md5(auth + ts + nonce + data).
     */
    fun signHeader(auth: String, tsSeconds: String, nonce: String, data: String): String {
        return md5Hex(auth + tsSeconds + nonce + data)
    }

    /**
     * Deterministic, order-preserving compact JSON serializer (no whitespace).
     */
    fun toCompactJson(value: Any?): String {
        val sb = StringBuilder()
        appendJson(sb, value)
        return sb.toString()
    }

    private fun appendJson(sb: StringBuilder, value: Any?) {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(if (value) "true" else "false")
            is Number -> sb.append(value.toString())
            is String -> appendEscapedString(sb, value)
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, v) in value) {
                    if (!first) sb.append(',')
                    first = false
                    appendEscapedString(sb, k.toString())
                    sb.append(':')
                    appendJson(sb, v)
                }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('[')
                var first = true
                for (item in value) {
                    if (!first) sb.append(',')
                    first = false
                    appendJson(sb, item)
                }
                sb.append(']')
            }
            else -> appendEscapedString(sb, value.toString())
        }
    }

    private fun appendEscapedString(sb: StringBuilder, value: String) {
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format("\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    fun randomAlphaNum(length: Int): String {
        val chars = CharArray(length)
        for (i in 0 until length) {
            chars[i] = ALPHANUM[secureRandom.nextInt(ALPHANUM.length)]
        }
        return String(chars)
    }

    fun randomHex64(): String {
        val bytes = ByteArray(8)
        secureRandom.nextBytes(bytes)
        return bytes.toHexString()
    }

    private fun ByteArray.toHexString(): String {
        val out = StringBuilder(size * 2)
        for (b in this) {
            val v = b.toInt() and 0xFF
            out.append(HEX_CHARS[v ushr 4])
            out.append(HEX_CHARS[v and 0x0F])
        }
        return out.toString()
    }

    private const val HEX_CHARS = "0123456789abcdef"
}
