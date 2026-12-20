package com.againstdefault.bounceguard.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM account ORDER BY id") fun observeAll(): Flow<List<AccountEntity>>
    @Query("SELECT * FROM account") suspend fun all(): List<AccountEntity>
    @Query("DELETE FROM account") suspend fun deleteAll()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(a: AccountEntity): Long
}

@Dao
interface SmsSeenDao {
    @Query("SELECT EXISTS(SELECT 1 FROM sms_seen WHERE smsHash = :hash)") suspend fun seen(hash: String): Boolean
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(s: SmsSeenEntity): Long
    @Query("SELECT COUNT(*) FROM sms_seen") suspend fun count(): Int
    @Query("SELECT smsHash FROM sms_seen") suspend fun allHashes(): List<String>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(s: List<SmsSeenEntity>)
    @Query("DELETE FROM sms_seen WHERE source = 'demo'") suspend fun deleteDemo()
}

@Dao
interface TxnDao {
    @Query("SELECT * FROM txn ORDER BY date") fun observeAll(): Flow<List<TxnEntity>>
    @Query("SELECT * FROM txn ORDER BY date") suspend fun all(): List<TxnEntity>
    @Insert suspend fun insertAll(t: List<TxnEntity>)
    @Query("DELETE FROM txn WHERE source = 'demo'") suspend fun deleteDemo()
    @Query("SELECT COUNT(*) FROM txn WHERE source = 'demo'") suspend fun demoCount(): Int
}

@Dao
interface BillDao {
    @Query("SELECT * FROM bill_series ORDER BY nextDue") fun observeAll(): Flow<List<BillSeriesEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertAll(b: List<BillSeriesEntity>)
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM goal WHERE status = 'active'") fun observeActive(): Flow<List<GoalEntity>>
    @Query("DELETE FROM goal") suspend fun deleteAll()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(g: GoalEntity): Long
}

@Dao
interface SmsCheckDao {
    @Query("SELECT * FROM sms_check ORDER BY receivedAt DESC") fun observeAll(): Flow<List<SmsCheckEntity>>
    @Query("SELECT * FROM sms_check ORDER BY receivedAt") suspend fun all(): List<SmsCheckEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(s: List<SmsCheckEntity>)
    @Query("UPDATE sms_check SET brainTried = 1, brainType = :type, brainAmountPaise = :amount, brainMerchant = :merchant WHERE id = :id")
    suspend fun setGuess(id: Long, type: String?, amount: Long?, merchant: String?)
    @Query("DELETE FROM sms_check WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM sms_check WHERE source = 'demo'") suspend fun deleteDemo()
    @Query("UPDATE sms_seen SET parseStatus = :status WHERE smsHash = :hash") suspend fun setParseStatus(hash: String, status: String)
}
