package com.veyro.vpn.data.local

import javax.crypto.AEADBadTagException
import org.junit.Assert.*
import org.junit.Test

class ProtectedServerBackupTest {
    @Test fun encryptsAndAuthenticatesPortableBackup() {
        val password = "correct test password".toCharArray()
        val secret = """[{"uuid":"sensitive test value"}]"""
        val file = ProtectedServerBackup.encrypt(secret, password)
        assertFalse(file.contains("sensitive test value"))
        assertEquals(secret, ProtectedServerBackup.decrypt(file, password))
        assertThrows(AEADBadTagException::class.java) {
            ProtectedServerBackup.decrypt(file, "incorrect test password".toCharArray())
        }
        val badFile = file.dropLast(1) + if (file.last() == '0') "1" else "0"
        assertThrows(AEADBadTagException::class.java) { ProtectedServerBackup.decrypt(badFile, password) }
    }
}
