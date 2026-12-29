package com.hussein.mawaqit.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.text.format.DateFormat
import android.widget.RemoteViews
import com.hussein.core.LocationRepository
import com.hussein.core.PrayerTimeCalculator
import com.hussein.core.models.Prayer
import com.hussein.mawaqit.MainActivity
import com.hussein.mawaqit.R
import com.hussein.mawaqit.infrastructure.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Date
import kotlin.time.Duration.Companion.days
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

class PrayerWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action
        if (action == tickAction(context) ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PrayerWidget::class.java))
            if (ids.isNotEmpty()) onUpdate(context, manager, ids)
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val appContext = context.applicationContext
        val powerManager = appContext.getSystemService(PowerManager::class.java)
        if (powerManager != null && !powerManager.isInteractive) {
            schedule(appContext, System.currentTimeMillis() + TICK_INTERVAL_MS)
            return
        }

        val pendingResult = goAsync()

        widgetScope.launch {
            try {
                val now = System.currentTimeMillis()
                val window = currentWindow(appContext, now)
                val views = buildViews(appContext, window, now)
                manager.updateAppWidget(ids, views)

                if (window != null) {
                    val nextTickAt = minOf(now + TICK_INTERVAL_MS, window.nextAt.coerceAtLeast(now + 1_000L))
                    schedule(appContext, nextTickAt)
                } else {
                    cancelSchedule(appContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDisabled(context: Context) {
        cancelSchedule(context.applicationContext)
    }

    private fun buildViews(context: Context, window: Window?, now: Long): RemoteViews {
        val launchIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return RemoteViews(context.packageName, R.layout.widget_prayer).apply {
            setOnClickPendingIntent(android.R.id.background, launchIntent)

            if (window == null) {
                setTextViewText(R.id.prayer_name, context.getString(R.string.no_location))
                setTextViewText(R.id.prayer_time, "--:--")
                setProgressBar(R.id.progress, PROGRESS_MAX, 0, false)
            } else {
                val total = (window.nextAt - window.previousAt).coerceAtLeast(1L)
                val remaining = (window.nextAt - now).coerceIn(0L, total)
                val formattedTime = DateFormat.getTimeFormat(context).format(Date(window.nextAt))

                setTextViewText(R.id.prayer_name, window.nextName)
                setTextViewText(R.id.prayer_time, formattedTime)
                // Bar drains as the next prayer approaches
                setProgressBar(R.id.progress, PROGRESS_MAX, (remaining * PROGRESS_MAX / total).toInt(), false)
            }
        }
    }

    private fun schedule(context: Context, at: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        // RTC (not RTC_WAKEUP): don't wake the device just to redraw
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setExact(AlarmManager.RTC, at, tickIntent(context))
        } else {
            alarms.set(AlarmManager.RTC, at, tickIntent(context))
        }
    }

    private fun cancelSchedule(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(tickIntent(context))
    }

    private fun tickIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, PrayerWidget::class.java).setAction(tickAction(context)),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    @OptIn(ExperimentalTime::class)
    private suspend fun currentWindow(context: Context, nowMs: Long): Window? {
        val location = LocationRepository(context).getSavedLocation() ?: return null
        val method = SettingsRepository(context).settingsFlow.first().calculationMethod

        val nowInstant = Instant.fromEpochMilliseconds(nowMs)
        val today = PrayerTimeCalculator.calculate(
            latitude = location.latitude,
            longitude = location.longitude,
            instant = nowInstant,
            method = method
        ).prayers

        val nextToday = today.firstOrNull { it.time.toEpochMilliseconds() > nowMs }
        val yesterday = if (nextToday != null && today.indexOf(nextToday) == 0) {
            PrayerTimeCalculator.calculate(
                latitude = location.latitude,
                longitude = location.longitude,
                instant = nowInstant - 1.days,
                method = method
            ).prayers
        } else {
            emptyList()
        }
        val tomorrow = if (nextToday == null) {
            PrayerTimeCalculator.calculate(
                latitude = location.latitude,
                longitude = location.longitude,
                instant = nowInstant + 1.days,
                method = method
            ).prayers
        } else {
            emptyList()
        }

        return resolveWindow(
            yesterday = yesterday,
            today = today,
            tomorrow = tomorrow,
            nowMs = nowMs
        )
    }

    internal data class Window(val previousAt: Long, val nextName: String, val nextAt: Long)

    companion object {
        private const val PROGRESS_MAX = 1000
        private const val TICK_INTERVAL_MS = 10 * 60 * 1000L // 10 minutes

        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private fun tickAction(context: Context): String = "${context.packageName}.ACTION_WIDGET_TICK"

        fun requestUpdate(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, PrayerWidget::class.java))
            if (ids.isEmpty()) return

            val intent = Intent(appContext, PrayerWidget::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            appContext.sendBroadcast(intent)
        }

        internal fun resolveWindow(
            yesterday: List<Prayer>,
            today: List<Prayer>,
            tomorrow: List<Prayer>,
            nowMs: Long
        ): Window? {
            if (today.isEmpty()) return null

            val nextIndex = today.indexOfFirst { it.time.toEpochMilliseconds() > nowMs }
            return if (nextIndex >= 0) {
                val next = today[nextIndex]
                val previousAt = if (nextIndex > 0) {
                    today[nextIndex - 1].time.toEpochMilliseconds()
                } else {
                    yesterday.lastOrNull()?.time?.toEpochMilliseconds()
                        ?: (next.time.toEpochMilliseconds() - 1)
                }
                Window(
                    previousAt = previousAt,
                    nextName = next.name,
                    nextAt = next.time.toEpochMilliseconds()
                )
            } else {
                val nextFajr = tomorrow.firstOrNull() ?: return null
                Window(
                    previousAt = today.last().time.toEpochMilliseconds(),
                    nextName = nextFajr.name,
                    nextAt = nextFajr.time.toEpochMilliseconds()
                )
            }
        }
    }
}
