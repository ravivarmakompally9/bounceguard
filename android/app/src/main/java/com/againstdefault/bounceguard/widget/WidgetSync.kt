package com.againstdefault.bounceguard.widget

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import androidx.startup.Initializer
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.againstdefault.bounceguard.data.MoneyRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** The widget lives outside Hilt's screens, so it reaches the one [MoneyRepository] through an entry point. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun repo(): MoneyRepository
}

object WidgetSync {
    private const val DAILY = "widget-daily-refresh"
    private val started = AtomicBoolean(false)

    /** The widget speaks the app language too (the onboarding choice). */
    fun applyLanguage(context: Context) {
        com.againstdefault.bounceguard.ui.i18n.I18n.lang =
            (repo(context).profileStore.get("language") as? String)?.takeIf { it in setOf("en", "te", "hi") } ?: "en"
    }

    fun repo(context: Context): MoneyRepository =
        EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java).repo()

    /**
     * Redraws the widget whenever what it shows changes: a new SMS, a cash log, a goal saving, demo time moving.
     * The repository re-checks every minute, so the widget is never more than a minute behind (spec 12.7).
     */
    fun start(context: Context) {
        if (!started.compareAndSet(false, true)) return
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            repo(app).snapshot.filterNotNull().map { applyLanguage(app); WidgetData.from(it) }.distinctUntilChanged().collect {
                runCatching { BounceWidget().updateAll(app) }
            }
        }
    }

    /** Once a day, even if the app has not run: the days-to-salary count moves at midnight. */
    fun scheduleDaily(context: Context) = WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        DAILY, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<WidgetRefreshWorker>(1, TimeUnit.DAYS).build(),
    )

    fun cancelDaily(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(DAILY)
}

/** The daily refresh. No constraints: the app has no network permission and needs none. */
class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        BounceWidget().updateAll(applicationContext)
        return Result.success()
    }
}

class BounceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = BounceWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSync.scheduleDaily(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetSync.cancelDaily(context)
    }
}

/**
 * Starts [WidgetSync] with the app process (registered in the manifest through androidx.startup), so the
 * widget follows new SMS without touching the Application class. Posted to the main thread so Hilt is ready.
 */
class WidgetStartup : Initializer<Unit> {
    override fun create(context: Context) {
        val app = context.applicationContext
        Handler(Looper.getMainLooper()).post { WidgetSync.start(app) }
    }
    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}
