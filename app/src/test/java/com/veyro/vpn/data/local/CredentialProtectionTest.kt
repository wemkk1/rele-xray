package com.veyro.vpn.data.local

import javax.crypto.KeyGenerator
import org.junit.Assert.*
import org.junit.Test

class CredentialProtectionTest {
    private fun newProtection() = CredentialProtection {
        KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }

    @Test fun encryptsWithFreshNonceAndRoundTripsUnicode() {
        val crypto = newProtection()
        val secret = "sample-credential/пароль"
        val context = "servers/uuid/id"
        val values = (1..64).map { crypto.encrypt(secret, context) }
        assertEquals(64, values.map { it.substringAfterLast(':').take(24) }.toSet().size)
        values.forEach { assertEquals(secret, crypto.decrypt(it, context)) }
    }

    @Test fun rejectsTamperingWrongFieldWrongKeyAndPlaintext() {
        val crypto = newProtection()
        val encrypted = crypto.encrypt("credential", "servers/uuid/id")
        val tampered = encrypted.dropLast(1) + if (encrypted.last() == '0') "1" else "0"
        assertThrows(IllegalArgumentException::class.java) { crypto.decrypt("plaintext", "servers/uuid/id") }
        assertThrows(javax.crypto.AEADBadTagException::class.java) { crypto.decrypt(tampered, "servers/uuid/id") }
        assertThrows(javax.crypto.AEADBadTagException::class.java) { crypto.decrypt(encrypted, "servers/rawUri/id") }
        assertThrows(javax.crypto.AEADBadTagException::class.java) { newProtection().decrypt(encrypted, "servers/uuid/id") }
        assertThrows(IllegalStateException::class.java) {
            CredentialProtection { error("Key unavailable") }.decrypt(encrypted, "servers/uuid/id")
        }
    }
}
