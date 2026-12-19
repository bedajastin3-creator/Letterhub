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

    @Query("SELECT * FROM user_accounts WHERE isLoggedIn = 1 LIMIT 1")
    fun observeLoggedInAccount(): Flow<UserAccountEntity?>

    @Query("SELECT * FROM user_accounts WHERE mobileNumber = :mobile LIMIT 1")
    suspend fun findAccountByMobile(mobile: String): UserAccountEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAccount(account: UserAccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: UserAccountEntity)

    @Query("UPDATE user_accounts SET isLoggedIn = 0")
    suspend fun clearAllSessions()

    @Query("UPDATE user_accounts SET isLoggedIn = 1 WHERE mobileNumber = :mobile")
    suspend fun markAccountLoggedIn(mobile: String)

    @Query("UPDATE user_accounts SET balanceTsh = balanceTsh + :amountTsh WHERE mobileNumber = :mobile")
    suspend fun addBalanceTsh(mobile: String, amountTsh: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWalletTransaction(tx: WalletTransactionEntity)

    @Query("SELECT * FROM wallet_transactions WHERE mobileNumber = :mobile ORDER BY createdAtMillis DESC LIMIT 20")
    fun observeWalletTransactions(mobile: String): Flow<List<WalletTransactionEntity>>
}
