package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [CandidateProfileEntity::class, LetterRecordEntity::class],
    version = 2,
    exportSchema = false
)
abstract class LetterHubDatabase : RoomDatabase() {
    abstract fun letterDao(): LetterDao

    companion object {
        @Volatile
        private var INSTANCE: LetterHubDatabase? = null

        fun getInstance(context: Context): LetterHubDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LetterHubDatabase::class.java,
                    "letterhub_database"
                ).fallbackToDestructiveMigration(true).build().also { INSTANCE = it }
            }
        }
    }
}
