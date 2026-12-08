package com.veyro.vpn.data.local

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec

@OptIn(ExperimentalStdlibApi::class)
internal class CredentialProtection(keySource: () -> SecretKey) {
    private val key by lazy(keySource)
    fun encrypt(value: String, context: String): String {
        require(!value.startsWith(PREFIX)) { "Credential is already protected" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        check(cipher.iv.size == NONCE_BYTES)
        cipher.updateAAD(context.toByteArray(Charsets.UTF_8))
        val plaintext = value.toByteArray(Charsets.UTF_8)
        try {
            return PREFIX + (cipher.iv + cipher.doFinal(plaintext)).toHexString()
        } finally {
            plaintext.fill(0)
        }
    }

    fun decrypt(value: String, context: String): String {
        require(value.startsWith(PREFIX)) { "Unencrypted credentials in protected storage" }
        val bytes = value.removePrefix(PREFIX).hexToByteArray()
        require(bytes.size >= NONCE_BYTES + 16) { "Invalid protected credential" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, NONCE_BYTES))
        cipher.updateAAD(context.toByteArray(Charsets.UTF_8))
        val plaintext = cipher.doFinal(bytes, NONCE_BYTES, bytes.size - NONCE_BYTES)
        return try {
            plaintext.toString(Charsets.UTF_8)
        } finally {
            plaintext.fill(0)
        }
    }

    companion object {
        private const val PREFIX = "rele:gcm:1:"
        private const val NONCE_BYTES = 12
    }
}

internal object CredentialKeys {
    private const val KEYSTORE = "AndroidKeyStore"
    private const val DATABASE_ALIAS = "rele-room-credentials-v1"
    private const val IDENTITY_ALIAS = "rele-device-identity-v1"
    val database = CredentialProtection { readKey(DATABASE_ALIAS) }
    val identity = CredentialProtection { readKey(IDENTITY_ALIAS) }

    fun prepareDatabaseKey() = createIfAbsent(DATABASE_ALIAS)
    fun prepareIdentityKey() = createIfAbsent(IDENTITY_ALIAS)

    fun databaseSecurityLevel(): Int = securityLevel(DATABASE_ALIAS)
    fun identitySecurityLevel(): Int = securityLevel(IDENTITY_ALIAS)

    private fun securityLevel(alias: String): Int {
        val key = readKey(alias)
        val info = SecretKeyFactory.getInstance(key.algorithm, KEYSTORE)
            .getKeySpec(key, KeyInfo::class.java) as KeyInfo
        return if (Build.VERSION.SDK_INT >= 31) info.securityLevel
        else if (info.isInsideSecureHardware) 1 else 0
    }

    @Synchronized
    private fun createIfAbsent(alias: String) {
        if (loadStore().containsAlias(alias)) return
        fun specification(strongBox: Boolean) =
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .apply { if (Build.VERSION.SDK_INT >= 28) setIsStrongBoxBacked(strongBox) }
                .build()
        if (Build.VERSION.SDK_INT < 28) {
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
                init(specification(false))
            }.generateKey()
            return
        }
        try {
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
                init(specification(true))
            }.generateKey()
        } catch (_: StrongBoxUnavailableException) {
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
                init(specification(false))
            }.generateKey()
        }
    }

    private fun readKey(alias: String): SecretKey =
        loadStore().getKey(alias, null) as? SecretKey ?: error("Credential key unavailable")

    private fun loadStore() = KeyStore.getInstance(KEYSTORE).apply { load(null) }
}
