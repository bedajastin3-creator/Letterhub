package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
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

    @Query("UPDATE user_accounts SET balanceTsh = :balanceTsh WHERE mobileNumber = :mobile")
    suspend fun setBalanceTsh(mobile: String, balanceTsh: Long)

    @Query("UPDATE user_accounts SET balanceTsh = balanceTsh - :amountTsh WHERE mobileNumber = :mobile AND balanceTsh >= :amountTsh")
    suspend fun deductBalanceIfSufficient(mobile: String, amountTsh: Long): Int

    @Query("UPDATE user_accounts SET lastFreeLetterDate = :dayKey WHERE mobileNumber = :mobile")
    suspend fun setLastFreeLetterDate(mobile: String, dayKey: String)

    @Query("SELECT COALESCE(MAX(lastFreeLetterDate), '') FROM user_accounts")
    suspend fun getLatestFreeLetterDateAcrossAccounts(): String

    @Query("SELECT MAX(createdAtMillis) FROM letter_records")
    suspend fun getLatestLetterCreatedAt(): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWalletTransaction(tx: WalletTransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWalletTransactions(txs: List<WalletTransactionEntity>)

    @Query("DELETE FROM wallet_transactions WHERE mobileNumber = :mobile")
    suspend fun deleteWalletTransactionsForMobile(mobile: String)

    @Transaction
    suspend fun replaceWalletTransactions(mobile: String, txs: List<WalletTransactionEntity>) {
        deleteWalletTransactionsForMobile(mobile)
        if (txs.isNotEmpty()) {
            insertWalletTransactions(txs)
        }
    }

    @Query("SELECT * FROM wallet_transactions WHERE mobileNumber = :mobile ORDER BY createdAtMillis DESC LIMIT 20")
    fun observeWalletTransactions(mobile: String): Flow<List<WalletTransactionEntity>>

    @Query("SELECT * FROM payment_requests ORDER BY createdAtMillis DESC")
    fun observeAllPaymentRequests(): Flow<List<PaymentRequestEntity>>

    @Query("SELECT * FROM payment_requests WHERE userMobile = :mobile ORDER BY createdAtMillis DESC")
    fun observePaymentRequestsForUser(mobile: String): Flow<List<PaymentRequestEntity>>

    @Query("SELECT * FROM payment_requests WHERE id = :id LIMIT 1")
    suspend fun findPaymentRequestById(id: String): PaymentRequestEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPaymentRequest(request: PaymentRequestEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPaymentRequest(request: PaymentRequestEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPaymentRequests(requests: List<PaymentRequestEntity>)

    @Query("DELETE FROM payment_requests WHERE userMobile = :mobile AND serverSynced = 1")
    suspend fun deleteSyncedPaymentRequestsForUser(mobile: String)

    @Query("DELETE FROM payment_requests WHERE serverSynced = 1")
    suspend fun deleteAllSyncedPaymentRequests()

    @Transaction
    suspend fun replaceSyncedPaymentRequestsForUser(mobile: String, requests: List<PaymentRequestEntity>) {
        deleteSyncedPaymentRequestsForUser(mobile)
        if (requests.isNotEmpty()) {
            upsertPaymentRequests(requests)
        }
    }

    @Transaction
    suspend fun replaceAllSyncedPaymentRequests(requests: List<PaymentRequestEntity>) {
        deleteAllSyncedPaymentRequests()
        if (requests.isNotEmpty()) {
            upsertPaymentRequests(requests)
        }
    }

    @Query(
        """
        UPDATE payment_requests
        SET status = :newStatus,
            reviewedAtMillis = :reviewedAtMillis,
            reviewedBy = :reviewedBy,
            reviewNote = :reviewNote,
            serverSynced = :serverSynced
        WHERE id = :id AND status = 'PENDING'
        """
    )
    suspend fun updatePendingPaymentStatus(
        id: String,
        newStatus: String,
        reviewedAtMillis: Long,
        reviewedBy: String,
        reviewNote: String,
        serverSynced: Boolean
    ): Int

    @Query("UPDATE payment_requests SET serverSynced = :serverSynced WHERE id = :id")
    suspend fun markPaymentRequestServerSynced(id: String, serverSynced: Boolean)

    @Transaction
    suspend fun approvePaymentRequestAtomically(
        requestId: String,
        reviewedBy: String,
        reviewNote: String,
        reviewedAtMillis: Long,
        creditLocalBalance: Boolean,
        serverSynced: Boolean,
        txId: String
    ): PaymentRequestEntity? {
        val existing = findPaymentRequestById(requestId) ?: return null
        if (!existing.status.equals("PENDING", ignoreCase = true)) return null
        val updatedRows = updatePendingPaymentStatus(
            id = requestId,
            newStatus = "APPROVED",
            reviewedAtMillis = reviewedAtMillis,
            reviewedBy = reviewedBy,
            reviewNote = reviewNote,
            serverSynced = serverSynced
        )
        if (updatedRows == 0) return null

        if (creditLocalBalance) {
            addBalanceTsh(existing.userMobile, existing.amountTsh)
        }
        insertWalletTransaction(
            WalletTransactionEntity(
                id = txId,
                mobileNumber = existing.userMobile,
                amountTsh = existing.amountTsh,
                description = "Halotel Top-Up Approved (${existing.payerName})",
                createdAtMillis = reviewedAtMillis
            )
        )
        return existing.copy(
            status = "APPROVED",
            reviewedAtMillis = reviewedAtMillis,
            reviewedBy = reviewedBy,
            reviewNote = reviewNote,
            serverSynced = serverSynced
        )
    }

    @Transaction
    suspend fun rejectPaymentRequestAtomically(
        requestId: String,
        reviewedBy: String,
        reviewNote: String,
        reviewedAtMillis: Long
    ): PaymentRequestEntity? {
        val existing = findPaymentRequestById(requestId) ?: return null
        if (!existing.status.equals("PENDING", ignoreCase = true)) return null
        val updatedRows = updatePendingPaymentStatus(
            id = requestId,
            newStatus = "REJECTED",
            reviewedAtMillis = reviewedAtMillis,
            reviewedBy = reviewedBy,
            reviewNote = reviewNote,
            serverSynced = false
        )
        if (updatedRows == 0) return null
        return existing.copy(
            status = "REJECTED",
            reviewedAtMillis = reviewedAtMillis,
            reviewedBy = reviewedBy,
            reviewNote = reviewNote,
            serverSynced = false
        )
    }
}
