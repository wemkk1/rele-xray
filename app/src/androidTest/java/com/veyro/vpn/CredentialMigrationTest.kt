package com.veyro.vpn

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.veyro.vpn.data.local.CredentialKeys
import com.veyro.vpn.data.local.checkpointCredentialWal
import com.veyro.vpn.data.local.migrateCredentials
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CredentialMigrationTest {
    @Test fun bundledXrayStartsAndStopsWithAnInMemoryConfig() {
        val core = com.veyro.vpn.xray.LibXrayManager
        try {
            core.runXray("""{"log":{"loglevel":"none"},"outbounds":[{"protocol":"freedom","tag":"direct"}]}""")
            assertTrue(core.isRunning())
        } finally {
            core.stopXray()
        }
        assertFalse(core.isRunning())
    }

    @Test fun migratedDatabaseAndCheckpointedWalDoNotContainTestCredential() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = java.io.File.createTempFile("migration-wal-", ".db", context.cacheDir)
        val secret = "rele-migration-test-credential-marker"
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(file.absolutePath)
            .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE subscriptions (id TEXT PRIMARY KEY, name TEXT, url TEXT, profileWebPageUrl TEXT, supportUrl TEXT)")
                    db.execSQL("CREATE TABLE servers (id TEXT PRIMARY KEY, uuid TEXT, rawUri TEXT, rawXrayJson TEXT, obfsPassword TEXT, shortId TEXT, path TEXT, spiderX TEXT, xhttpExtraJson TEXT, balancerJson TEXT)")
                    db.execSQL("INSERT INTO subscriptions (id, name, url) VALUES ('s', 'Test', ?)",
                        arrayOf("https://example.org/$secret"))
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()
        try {
            FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
                helper.setWriteAheadLoggingEnabled(true)
                val db = helper.writableDatabase
                db.beginTransaction()
                try {
                    migrateCredentials(db)
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                val wal = java.io.File(file.absolutePath + "-wal")
                assertTrue(wal.readText(Charsets.ISO_8859_1).contains(secret))
                assertTrue(checkpointCredentialWal(db))
                for (candidate in listOf(file, wal, java.io.File(file.absolutePath + "-journal"))) {
                    if (candidate.exists()) assertFalse(candidate.readText(Charsets.ISO_8859_1).contains(secret))
                }
            }
        } finally {
            android.database.sqlite.SQLiteDatabase.deleteDatabase(file)
        }
    }

    @Test fun keystoreRejectsTamperingAndDuplicateProtection() {
        CredentialKeys.prepareDatabaseKey()
        CredentialKeys.prepareIdentityKey()
        val protected = CredentialKeys.database.encrypt("test credential", "servers/uuid/test")
        assertEquals("test credential", CredentialKeys.database.decrypt(protected, "servers/uuid/test"))
        assertTrue(runCatching { CredentialKeys.database.decrypt(protected, "servers/uuid/other") }.isFailure)
        val tampered = protected.dropLast(1) + if (protected.last() == '0') '1' else '0'
        assertTrue(runCatching { CredentialKeys.database.decrypt(tampered, "servers/uuid/test") }.isFailure)
        assertTrue(runCatching { CredentialKeys.database.encrypt(protected, "servers/uuid/test") }.isFailure)
        val result = android.os.Bundle().apply {
            putString("keystore", "Room=${CredentialKeys.databaseSecurityLevel()}, HWID=${CredentialKeys.identitySecurityLevel()}")
        }
        InstrumentationRegistry.getInstrumentation().sendStatus(2, result)
    }

    @Test fun failedUpgradeRollsBackAndSuccessfulRetryPreservesMetadata() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE subscriptions (id TEXT PRIMARY KEY, name TEXT, url TEXT, profileWebPageUrl TEXT, supportUrl TEXT)")
                    db.execSQL("CREATE TABLE servers (id TEXT PRIMARY KEY, subscriptionId TEXT, sortOrder INTEGER, uuid TEXT, rawUri TEXT, rawXrayJson TEXT, obfsPassword TEXT, shortId TEXT, path TEXT, spiderX TEXT, xhttpExtraJson TEXT, balancerJson TEXT)")
                    db.execSQL("INSERT INTO subscriptions (id, name, url) VALUES ('sub', 'https://example.org/private', 'https://example.org/private')")
                    db.execSQL("INSERT INTO servers (id, subscriptionId, sortOrder, uuid, rawUri) VALUES ('s', 'sub', 7, 'secret', 'opaque')")
                }
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }).build()
        FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
            val db = helper.writableDatabase
            db.execSQL("CREATE TRIGGER reject_update BEFORE UPDATE OF url ON subscriptions BEGIN SELECT RAISE(ABORT, 'test'); END")
            var failed = false
            db.beginTransaction()
            try {
                migrateCredentials(db)
                db.setTransactionSuccessful()
            } catch (_: android.database.sqlite.SQLiteException) {
                failed = true
            } finally {
                db.endTransaction()
            }
            assertTrue(failed)
            db.query("SELECT uuid FROM servers").use {
                assertTrue(it.moveToFirst())
                assertEquals("secret", it.getString(0))
            }
            db.execSQL("DROP TRIGGER reject_update")
            db.beginTransaction()
            try {
                migrateCredentials(db)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            db.query("SELECT uuid, sortOrder, subscriptionId FROM servers").use {
                assertTrue(it.moveToFirst())
                val value = it.getString(0)
                assertNotEquals("secret", value)
                assertEquals("secret", CredentialKeys.database.decrypt(value, "servers/uuid/s"))
                assertEquals(7, it.getInt(1))
                assertEquals("sub", it.getString(2))
            }
            db.query("SELECT name, url FROM subscriptions").use {
                assertTrue(it.moveToFirst())
                assertEquals("example.org", it.getString(0))
                assertEquals("https://example.org/private", CredentialKeys.database.decrypt(it.getString(1), "subscriptions/url/sub"))
            }
        }
    }
}
