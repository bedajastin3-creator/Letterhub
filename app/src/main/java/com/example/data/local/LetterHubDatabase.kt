package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CandidateProfileEntity::class,
        LetterRecordEntity::class,
        UserAccountEntity::class,
        WalletTransactionEntity::class,
        PaymentRequestEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class LetterHubDatabase : RoomDatabase() {
    abstract fun letterDao(): LetterDao

    companion object {
        @Volatile
        private var INSTANCE: LetterHubDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_accounts` (
                        `mobileNumber` TEXT NOT NULL,
                        `fullName` TEXT NOT NULL,
                        `passwordSalt` TEXT NOT NULL,
                        `passwordHash` TEXT NOT NULL,
                        `balanceTsh` INTEGER NOT NULL DEFAULT 0,
                        `isLoggedIn` INTEGER NOT NULL DEFAULT 0,
                        `createdAtMillis` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`mobileNumber`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `wallet_transactions` (
                        `id` TEXT NOT NULL,
                        `mobileNumber` TEXT NOT NULL,
                        `amountTsh` INTEGER NOT NULL,
                        `description` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `user_accounts` ADD COLUMN `remoteUserId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `user_accounts` ADD COLUMN `authToken` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `user_accounts` ADD COLUMN `role` TEXT NOT NULL DEFAULT 'user'")
                db.execSQL("ALTER TABLE `user_accounts` ADD COLUMN `isAdmin` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `payment_requests` (
                        `id` TEXT NOT NULL,
                        `userMobile` TEXT NOT NULL,
                        `userFullName` TEXT NOT NULL,
                        `userRemoteId` TEXT NOT NULL DEFAULT '',
                        `amountTsh` INTEGER NOT NULL,
                        `payerName` TEXT NOT NULL,
                        `senderPhoneOrAgent` TEXT NOT NULL,
                        `paymentMethod` TEXT NOT NULL DEFAULT 'Halotel',
                        `status` TEXT NOT NULL DEFAULT 'PENDING',
                        `createdAtMillis` INTEGER NOT NULL DEFAULT 0,
                        `reviewedAtMillis` INTEGER,
                        `reviewedBy` TEXT NOT NULL DEFAULT '',
                        `reviewNote` TEXT NOT NULL DEFAULT '',
                        `serverSynced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `user_accounts` ADD COLUMN `lastFreeLetterDate` TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): LetterHubDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LetterHubDatabase::class.java,
                    "letterhub_database"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
