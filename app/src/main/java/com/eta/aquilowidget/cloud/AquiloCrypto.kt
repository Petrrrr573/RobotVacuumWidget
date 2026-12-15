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

    /**
     * Derives the AES-128 key for decrypting cloud-stored 3irobotix map files:
     * 1. subKey = (macWithoutColonsLower + productId)[0..15]
     * 2. keyB64 = Base64(AES-128-ECB(subKey, "$sn+$productId+$sn"))
     * 3. mapKey = md5Hex(keyB64)[8..23]
     */
    fun mapAesKey(sn: String, mac: String, productId: String): ByteArray {
        val cleanMac = mac.replace(":", "").replace("-", "").lowercase()
        val subKeyStr = (cleanMac + productId).padEnd(16, '0').substring(0, 16)
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(subKeyStr.toByteArray(Charsets.UTF_8), "AES"))
        val plain = "$sn+$productId+$sn".toByteArray(Charsets.UTF_8)
        val encrypted = cipher.doFinal(plain)
        val b64 = Base64.getEncoder().encodeToString(encrypted)
        return md5Hex(b64).substring(8, 24).toByteArray(Charsets.UTF_8)
    }

    /**
     * Decrypts a Base64-encoded AES-128-ECB map file downloaded from AWS/OSS storage,
     * converts the hex string to raw bytes, and inflates zlib if compressed.
     */
    fun decryptMap(sn: String, mac: String, productId: String, rawBytes: ByteArray): ByteArray {
        val trimmed = String(rawBytes, Charsets.UTF_8).trim()
        val key = mapAesKey(sn, mac, productId)
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"))
        val decoded = Base64.getDecoder().decode(trimmed)
        val decryptedStr = String(cipher.doFinal(decoded), Charsets.UTF_8).trim()
        val hexBytes = hexToBytes(decryptedStr)
        return try {
            inflateZlib(hexBytes)
        } catch (_: Exception) {
            hexBytes
        }
    }

    /**
     * Decompresses one or more concatenated QuickLZ level-1 frames (used by MQTT `upload_by_mapid`
     * binary map replies). Returns the input unchanged if it is not a valid QuickLZ stream.
     */
    fun decompressQuickLz(source: ByteArray): ByteArray {
        if (source.size < 9) return source
        val out = java.io.ByteArrayOutputStream()
        var offset = 0
        var frames = 0
        while (offset < source.size) {
            val header = source[offset].toInt() and 0xFF
            val isLongHeader = (header and 0x02) != 0
            val headerLen = if (isLongHeader) 9 else 3
            if (offset + headerLen > source.size) {
                return if (frames > 0) out.toByteArray() else source
            }
            val sizeCompressed: Int
            val sizeDecompressed: Int
            if (isLongHeader) {
                sizeCompressed = readLeInt32(source, offset + 1)
                sizeDecompressed = readLeInt32(source, offset + 5)
            } else {
                sizeCompressed = source[offset + 1].toInt() and 0xFF
                sizeDecompressed = source[offset + 2].toInt() and 0xFF
            }
            if (sizeCompressed <= headerLen ||
                offset + sizeCompressed > source.size ||
                sizeDecompressed <= 0 ||
                sizeDecompressed > 16 * 1024 * 1024
            ) {
                return if (frames > 0) out.toByteArray() else source
            }
            val isCompressed = (header and 0x01) != 0
            if (!isCompressed) {
                val copyLen = sizeDecompressed.coerceAtMost(source.size - offset - headerLen)
                out.write(source, offset + headerLen, copyLen)
            } else {
                val frameOut = decompressQuickLzLevel1Frame(
                    source = source,
                    srcStart = offset + headerLen,
                    srcEnd = offset + sizeCompressed,
                    destSize = sizeDecompressed,
                )
                out.write(frameOut)
            }
            offset += sizeCompressed
            frames++
        }
        return out.toByteArray()
    }

    private fun decompressQuickLzLevel1Frame(
        source: ByteArray,
        srcStart: Int,
        srcEnd: Int,
        destSize: Int,
    ): ByteArray {
        val dst = ByteArray(destSize)
        var src = srcStart
        var dstPos = 0
        var cwordVal = 1L
        val hashTable = IntArray(4096)
        var lastHashed = -1
        val lastMatchStart = destSize - 6 - 4 - 1

        while (dstPos < destSize && src < srcEnd) {
            if (cwordVal == 1L) {
                if (src + 4 > srcEnd) break
                cwordVal = (readLeInt32(source, src).toLong() and 0xFFFFFFFFL)
                src += 4
            }
            val fetch = if (src + 3 <= srcEnd) {
                (source[src].toInt() and 0xFF) or
                    ((source[src + 1].toInt() and 0xFF) shl 8) or
                    ((source[src + 2].toInt() and 0xFF) shl 16)
            } else if (src < srcEnd) {
                source[src].toInt() and 0xFF
            } else {
                0
            }

            if ((cwordVal and 1L) == 1L) {
                cwordVal = cwordVal ushr 1
                val hash = (fetch ushr 4) and 0xFFF
                val offset = hashTable[hash]
                val matchLen: Int
                if ((fetch and 0x0F) != 0) {
                    matchLen = (fetch and 0x0F) + 2
                    src += 2
                } else {
                    if (src + 2 >= srcEnd) break
                    matchLen = source[src + 2].toInt() and 0xFF
                    src += 3
                }
                if (matchLen <= 0 || offset < 0 || offset >= dstPos) break
                for (i in 0 until matchLen) {
                    if (dstPos >= destSize) break
                    dst[dstPos] = dst[offset + i]
                    dstPos++
                }
                while (lastHashed < dstPos - matchLen && lastHashed + 3 < destSize) {
                    lastHashed++
                    val v = (dst[lastHashed].toInt() and 0xFF) or
                        ((dst[lastHashed + 1].toInt() and 0xFF) shl 8) or
                        ((dst[lastHashed + 2].toInt() and 0xFF) shl 16)
                    val h = ((v ushr 12) xor v) and 0xFFF
                    hashTable[h] = lastHashed
                }
                lastHashed = dstPos - 1
            } else {
                if (dstPos <= lastMatchStart) {
                    dst[dstPos++] = source[src++]
                    cwordVal = cwordVal ushr 1
                    while (lastHashed < dstPos - 3 && lastHashed + 3 < destSize) {
                        lastHashed++
                        val v = (dst[lastHashed].toInt() and 0xFF) or
                            ((dst[lastHashed + 1].toInt() and 0xFF) shl 8) or
                            ((dst[lastHashed + 2].toInt() and 0xFF) shl 16)
                        val h = ((v ushr 12) xor v) and 0xFFF
                        hashTable[h] = lastHashed
                    }
                } else {
                    while (dstPos < destSize && src < srcEnd) {
                        if (cwordVal == 1L) {
                            src += 4
                            cwordVal = 0x80000000L
                        }
                        if (src >= srcEnd) break
                        dst[dstPos++] = source[src++]
                        cwordVal = cwordVal ushr 1
                    }
                    break
                }
            }
        }
        return if (dstPos == destSize) dst else dst.copyOf(dstPos)
    }

    private fun readLeInt32(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        val len = clean.length / 2
        val out = ByteArray(len)
        for (i in 0 until len) {
            val hi = Character.digit(clean[i * 2], 16)
            val lo = Character.digit(clean[i * 2 + 1], 16)
            if (hi < 0 || lo < 0) throw IllegalArgumentException("Invalid hex string")
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    private fun inflateZlib(compressed: ByteArray): ByteArray {
        val inflater = java.util.zip.Inflater()
        return try {
            inflater.setInput(compressed)
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(buf)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                }
                out.write(buf, 0, count)
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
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
