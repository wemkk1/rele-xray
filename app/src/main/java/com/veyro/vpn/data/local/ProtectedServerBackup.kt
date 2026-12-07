package com.veyro.vpn.data.local

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal object ProtectedServerBackup {
    const val PREFIX = "RELE-BACKUP-1\n"
    const val MAX_BYTES = 1_048_576
    const val MIN_PASSWORD = 12
    const val MAX_PASSWORD = 128
    private const val SALT_BYTES = 16
    private const val ITERATIONS = 600_000
    private const val CONTEXT = "Rele server backup v1"

    fun encrypt(json: String, password: CharArray): String {
        require(password.size in MIN_PASSWORD..MAX_PASSWORD)
        require(json.length <= MAX_BYTES / 2)
        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        val encrypted = CredentialProtection { derive(password, salt) }.encrypt(json, CONTEXT)
        return (PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(salt) + "\n" + encrypted)
            .also { require(it.length <= MAX_BYTES) { "Backup exceeds size limit" } }
    }

    fun decrypt(file: String, password: CharArray): String {
        require(file.length <= MAX_BYTES && file.startsWith(PREFIX))
        require(password.size in MIN_PASSWORD..MAX_PASSWORD)
        val parts = file.removePrefix(PREFIX).split('\n', limit = 2)
        require(parts.size == 2 && parts[0].length == 22)
        val salt = Base64.getUrlDecoder().decode(parts[0])
        require(salt.size == SALT_BYTES)
        return CredentialProtection { derive(password, salt) }.decrypt(parts[1], CONTEXT)
    }

    private fun derive(password: CharArray, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return try {
                SecretKeySpec(bytes, "AES")
            } finally {
                bytes.fill(0)
            }
        } finally {
            spec.clearPassword()
        }
    }
}
