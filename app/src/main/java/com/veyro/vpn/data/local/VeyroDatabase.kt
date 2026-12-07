package com.veyro.vpn.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.veyro.vpn.data.local.dao.VeyroDao
import com.veyro.vpn.data.local.entity.ServerEntity
import com.veyro.vpn.data.local.entity.SubscriptionEntity

@Database(
    entities = [SubscriptionEntity::class, ServerEntity::class],
    version = 10,
    exportSchema = false
)
abstract class VeyroDatabase : RoomDatabase() {
    protected abstract fun credentialDao(): VeyroDao

    fun veyroDao(): VeyroDao = SecureVeyroDao(credentialDao())

    companion object {
        @Volatile
        private var INSTANCE: VeyroDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN description TEXT")
                db.execSQL("ALTER TABLE servers ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN usedTrafficBytes INTEGER")
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN totalTrafficBytes INTEGER")
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN expireTimestamp INTEGER")
                db.execSQL("ALTER TABLE servers ADD COLUMN description TEXT")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE servers ADD COLUMN protocol TEXT NOT NULL DEFAULT 'vless'")
                db.execSQL("ALTER TABLE servers ADD COLUMN obfs TEXT")
                db.execSQL("ALTER TABLE servers ADD COLUMN obfsPassword TEXT")
                db.execSQL("ALTER TABLE servers ADD COLUMN portHopping TEXT")
                db.execSQL("ALTER TABLE servers ADD COLUMN hopInterval INTEGER")
                db.execSQL("ALTER TABLE servers ADD COLUMN brutalUp TEXT")
                db.execSQL("ALTER TABLE servers ADD COLUMN brutalDown TEXT")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN updateIntervalHours INTEGER")
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN backgroundUpdateEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN autoUpdateOnOpen INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN pingOnOpen INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN connectOnOpen INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN timeoutSec INTEGER NOT NULL DEFAULT 10")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE servers ADD COLUMN balancerJson TEXT")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN profileWebPageUrl TEXT")
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN supportUrl TEXT")
                db.execSQL("DELETE FROM subscriptions WHERE id = 'local_balancers'")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE servers ADD COLUMN rawXrayJson TEXT")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) = migrateCredentials(db)
        }

        // Retain the schema from the preview so existing installs can open their data.
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE servers ADD COLUMN nativeConfig TEXT")
                db.execSQL("ALTER TABLE servers ADD COLUMN nativeConfigFormat TEXT")
            }
        }

        fun getInstance(context: Context): VeyroDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VeyroDatabase::class.java,
                    "veyro.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10
                    )
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            CredentialKeys.prepareDatabaseKey()
                        }

                        override fun onOpen(db: SupportSQLiteDatabase) {
                            // The old plaintext pages can survive the committed migration in WAL frames.
                            checkpointCredentialWal(db)
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
