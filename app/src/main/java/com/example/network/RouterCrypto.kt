package com.example.network

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure JVM cryptographic utilities for Egyptian ISP router login handshakes:
 * - ZTE H188A (V2.0.1EG1T14_TE) / H168N V3.5: SHA-256(password + token)
 * - Older ZTE / TP-Link variants: MD5(password + token)
 * - Huawei DG8045 / HG630 V2 / HG633 / DN8245V: SCRAM-SHA256 (PBKDF2 + HMAC-SHA256 + XOR)
 * - Huawei HG531 / HTTP Basic: Base64 / SHA-256
 */
object RouterCrypto {

    private val secureRandom = SecureRandom()

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.toHex()
    }

    fun sha256Bytes(input: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(input)

    fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.toHex()
    }

    fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    fun pbkdf2HmacSha256(password: String, salt: ByteArray, iterations: Int, keyLengthBytes: Int = 32): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations.coerceAtLeast(1), keyLengthBytes * 8)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    fun xorBytes(a: ByteArray, b: ByteArray): ByteArray {
        val len = minOf(a.size, b.size)
        return ByteArray(len) { i -> (a[i].toInt() xor b[i].toInt()).toByte() }
    }

    fun randomHex(byteCount: Int = 32): String {
        val bytes = ByteArray(byteCount)
        secureRandom.nextBytes(bytes)
        return bytes.toHex()
    }

    fun base64Encode(input: String): String {
        val bytes = input.toByteArray(StandardCharsets.UTF_8)
        return try {
            Base64.getEncoder().encodeToString(bytes)
        } catch (_: Throwable) {
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        }
    }

    /**
     * Computes Huawei SCRAM-SHA256 clientproof hex string.
     * Supports both standard Huawei DG8045/HG630V2/DN8245V (hex salt, PBKDF2 key length 32)
     * and newer firmware variants.
     */
    fun computeHuaweiScramClientProof(
        password: String,
        saltHex: String,
        iterations: Int,
        firstNonce: String,
        serverNonce: String
    ): String {
        val salt = hexToBytes(saltHex)
        val saltedPassword = pbkdf2HmacSha256(password, salt, iterations, 32)
        val clientKey = hmacSha256("Client Key".toByteArray(StandardCharsets.UTF_8), saltedPassword)
        val storedKey = sha256Bytes(clientKey)
        val authMessage = "$firstNonce,$serverNonce,$serverNonce"
        val clientSignature = hmacSha256(authMessage.toByteArray(StandardCharsets.UTF_8), storedKey)
        val clientProof = xorBytes(clientKey, clientSignature)
        return clientProof.toHex()
    }

    /**
     * Alternate Huawei SCRAM key/message order used by some HG630 V2 / HG633 firmware builds.
     */
    fun computeHuaweiScramClientProofAlt(
        password: String,
        saltHex: String,
        iterations: Int,
        firstNonce: String,
        serverNonce: String
    ): String {
        val salt = hexToBytes(saltHex)
        val saltedPassword = pbkdf2HmacSha256(password, salt, iterations, 32)
        val clientKey = hmacSha256(saltedPassword, "Client Key".toByteArray(StandardCharsets.UTF_8))
        val storedKey = sha256Bytes(clientKey)
        val authMessage = "$firstNonce,$serverNonce,$serverNonce"
        val clientSignature = hmacSha256(storedKey, authMessage.toByteArray(StandardCharsets.UTF_8))
        val clientProof = xorBytes(clientKey, clientSignature)
        return clientProof.toHex()
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim().lowercase().replace(":", "").replace("-", "").replace(" ", "")
        if (clean.isEmpty() || clean.length % 2 != 0) return ByteArray(0)
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun ByteArray.toHex(): String {
        val chars = "0123456789abcdef"
        val out = CharArray(size * 2)
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            out[i * 2] = chars[v ushr 4]
            out[i * 2 + 1] = chars[v and 0x0F]
        }
        return String(out)
    }
}
