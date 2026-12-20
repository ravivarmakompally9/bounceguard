package com.againstdefault.bounceguard.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        AccountEntity::class, SmsSeenEntity::class, TxnEntity::class, BillSeriesEntity::class, CardStatementEntity::class,
        BounceEntity::class, ForecastDayEntity::class, AlertEntity::class, GoalEntity::class, SalaryPlanEntity::class,
        ReminderRuleEntity::class, CheckinEntity::class, VoiceClipEntity::class, ResultLogEntity::class, SmsCheckEntity::class,
    ],
    version = 3, // 3: sms_check ("Check these"); old installs are rebuilt by the destructive fallback in DataModule
    exportSchema = true,
)
abstract class BounceGuardDatabase : RoomDatabase() {
    abstract fun accounts(): AccountDao
    abstract fun smsSeen(): SmsSeenDao
    abstract fun txns(): TxnDao
    abstract fun bills(): BillDao
    abstract fun goals(): GoalDao
    abstract fun smsCheck(): SmsCheckDao
}
