package com.againstdefault.bounceguard

import com.againstdefault.bounceguard.engine.MovableClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    /** One clock for the whole app: phone time; demo mode moves it to Wed 3 Feb 2027 09:14 (DemoTime). */
    @Provides @Singleton
    fun movableClock(): MovableClock = MovableClock()

    @Provides @Singleton
    fun clock(c: MovableClock): Clock = c
}
