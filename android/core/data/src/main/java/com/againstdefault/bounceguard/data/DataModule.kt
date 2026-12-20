package com.againstdefault.bounceguard.data

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides @Singleton
    fun database(@ApplicationContext context: Context): BounceGuardDatabase {
        System.loadLibrary("sqlcipher")
        val factory = SupportOpenHelperFactory(DbKey.passphrase(context))
        return Room.databaseBuilder(context, BounceGuardDatabase::class.java, "bounceguard.db")
            .openHelperFactory(factory)
            .fallbackToDestructiveMigration(dropAllTables = true) // prototype only: schema changes often before 20 Dec
            .build()
    }
    @Provides fun accounts(db: BounceGuardDatabase) = db.accounts()
    @Provides fun smsSeen(db: BounceGuardDatabase) = db.smsSeen()
    @Provides fun txns(db: BounceGuardDatabase) = db.txns()
    @Provides fun bills(db: BounceGuardDatabase) = db.bills()
    @Provides fun goals(db: BounceGuardDatabase) = db.goals()
}
