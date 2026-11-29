package com.walletto.mt.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityManagerTest {

    @Test
    fun `PIN hashing uses salted PBKDF2 and verifies accurately`() {
        val hashed = SecurityManager.hashPin("4829")
        assertTrue(SecurityManager.verifyPin("4829", hashed.hashBase64, hashed.saltBase64))
        assertFalse(SecurityManager.verifyPin("0000", hashed.hashBase64, hashed.saltBase64))
    }

    @Test
    fun `backup AES-256-GCM encryption roundtrip and wrong passphrase rejection`() {
        val original = """{"app":"Walletto_mt","schemaVersion":1,"data":{"wallets":[]}}"""
        val encrypted = SecurityManager.encryptBackup(original, "WallettoSecret#2026")
        assertTrue(SecurityManager.isEncryptedBackup(encrypted))

        val decrypted = SecurityManager.decryptBackup(encrypted, "WallettoSecret#2026")
        assertNotNull(decrypted)
        assertEquals(original, decrypted)

        val wrong = SecurityManager.decryptBackup(encrypted, "WrongPassphrase")
        assertNull(wrong)
    }

    @Test
    fun `sha256 checksum is deterministic`() {
        val a = SecurityManager.sha256Hex("walletto_data")
        val b = SecurityManager.sha256Hex("walletto_data")
        assertEquals(64, a.length)
        assertEquals(a, b)
    }
}
