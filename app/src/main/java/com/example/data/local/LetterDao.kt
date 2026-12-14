package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LetterDao {
    @Query("SELECT * FROM candidate_profile WHERE id = 1")
    fun observeProfile(): Flow<CandidateProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: CandidateProfileEntity)

    @Query("SELECT * FROM letter_records ORDER BY createdAtMillis DESC")
    fun observeAllLetters(): Flow<List<LetterRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLetter(letter: LetterRecordEntity)

    @Query("DELETE FROM letter_records WHERE id = :id")
    suspend fun deleteLetterById(id: String)
}
