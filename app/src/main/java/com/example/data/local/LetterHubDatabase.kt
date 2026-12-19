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
        WalletTransactionEntity::class
    ],
    version = 4,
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

        fun getInstance(context: Context): LetterHubDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LetterHubDatabase::class.java,
                    "letterhub_database"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
