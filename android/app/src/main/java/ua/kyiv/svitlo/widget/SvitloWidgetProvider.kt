package ua.kyiv.svitlo.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import ua.kyiv.svitlo.MainActivity
import ua.kyiv.svitlo.R
import ua.kyiv.svitlo.data.Config
import ua.kyiv.svitlo.data.DaySource
import ua.kyiv.svitlo.data.PowerState
import ua.kyiv.svitlo.data.ScheduleMath
import ua.kyiv.svitlo.data.ScheduleStore

class SvitloWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        ScheduleSyncWorker.schedulePeriodic(context)
        ScheduleSyncWorker.enqueueImmediate(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        ScheduleSyncWorker.schedulePeriodic(context)
        val store = ScheduleStore(context)
        val cached = store.readCache()
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId, refreshing = false)
        }
        val age = System.currentTimeMillis() - store.getLastCheckedAt()
        if (cached == null || age >= Config.REFRESH_INTERVAL_MS) {
            ScheduleSyncWorker.enqueueImmediate(context)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateSingleWidget(context, appWidgetManager, appWidgetId, refreshing = false)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, SvitloWidgetProvider::class.java))
            for (id in ids) {
                updateSingleWidget(context, manager, id, refreshing = true)
            }
            ScheduleSyncWorker.enqueueImmediate(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "ua.kyiv.svitlo.ACTION_WIDGET_REFRESH"

        fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, SvitloWidgetProvider::class.java))
            for (id in ids) {
                updateSingleWidget(appContext, manager, id, refreshing = false)
            }
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            refreshing: Boolean
        ) {
            val store = ScheduleStore(context)
            val group = store.getGroup()
            val address = store.getAddress()
            val theme = store.getTheme()
            val dark = SvitloWidgetRenderer.resolveDark(context, theme)
            val palette = SvitloWidgetRenderer.palette(dark)
            val cached = store.readCache()
            val now = ScheduleMath.kyivNow()

            val views = RemoteViews(context.packageName, R.layout.widget_svitlo)
            views.setInt(
                R.id.widget_root,
                "setBackgroundResource",
                if (dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
            )

            // Header
            val groupNum = ScheduleMath.groupLabel(group)
            val headerTitle = if (address.isNotBlank()) {
                "$address · $groupNum"
            } else {
                "Київ · група $groupNum"
            }
            views.setTextViewText(R.id.widget_address, headerTitle)
            views.setTextColor(R.id.widget_address, palette.onSurfaceVariant)

            val updatedStamp = when {
                refreshing -> "Оновлення…"
                cached != null && cached.data.factUpdate.isNotBlank() -> ScheduleMath.shortStamp(cached.data.factUpdate)
                cached != null -> ScheduleMath.fmtClock(cached.fetchedAtMs)
                else -> "Очікування"
            }
            views.setTextViewText(R.id.widget_updated, updatedStamp)
            views.setTextColor(R.id.widget_updated, palette.onSurfaceVariant)

            // Click on widget -> open MainActivity
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPending = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPending)

            // Click on refresh icon -> refresh data immediately
            val refreshIntent = Intent(context, SvitloWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                1,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPending)
            views.setInt(R.id.widget_refresh_btn, "setColorFilter", palette.onSurfaceVariant)

            if (cached != null) {
                val sched = ScheduleMath.groupSchedule(cached.data, group)
                val today = ScheduleMath.daySchedule(sched, now.date)
                val tomorrow = ScheduleMath.daySchedule(sched, now.date.plusDays(1))
                val model = ScheduleMath.periodModel(today, tomorrow, now.minutes)

                views.setImageViewBitmap(
                    R.id.widget_badge,
                    SvitloWidgetRenderer.renderBadgeBitmap(model.current, palette)
                )

                views.setTextViewText(R.id.widget_status, ScheduleMath.stateText(model.current))
                views.setTextColor(R.id.widget_status, palette.onSurface)

                val nextLine = buildString {
                    append(ScheduleMath.nextText(model))
                    if (model.nextMin != null) {
                        append(" · через ")
                        append(ScheduleMath.fmtDuration(model.nextMin - model.nowMin))
                    }
                }
                views.setTextViewText(R.id.widget_next, nextLine)
                views.setTextColor(R.id.widget_next, palette.onSurfaceVariant)

                val density = context.resources.displayMetrics.density
                val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
                val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280).coerceAtLeast(220)
                val bmpWidth = ((minWidthDp - 24) * density).toInt().coerceIn(520, 1280)
                val bmpHeight = (54 * density).toInt().coerceIn(108, 220)

                views.setImageViewBitmap(
                    R.id.widget_timeline,
                    SvitloWidgetRenderer.renderTimelineBitmap(
                        halves = today.halves,
                        nowMin = now.minutes,
                        palette = palette,
                        widthPx = bmpWidth,
                        heightPx = bmpHeight
                    )
                )

                val footer = when (today.source) {
                    DaySource.FACT -> {
                        val summary = ScheduleMath.offSummary(today.halves)
                        if (summary.offMinutes > 0) {
                            val ranges = summary.offRuns.joinToString(", ") { ScheduleMath.rangeText(it) }
                            "Без світла ${ScheduleMath.fmtDuration(summary.offMinutes)}: $ranges"
                        } else {
                            "Сьогодні без відключень"
                        }
                    }
                    DaySource.PRESET -> "Можливі відключення (тижневий графік)"
                    DaySource.NONE -> "Даних на сьогодні немає"
                }
                views.setTextViewText(R.id.widget_footer, footer)
                views.setTextColor(R.id.widget_footer, palette.onSurfaceVariant)
            } else {
                views.setImageViewBitmap(
                    R.id.widget_badge,
                    SvitloWidgetRenderer.renderBadgeBitmap(PowerState.UNKNOWN, palette)
                )
                views.setTextViewText(
                    R.id.widget_status,
                    if (refreshing) "Завантаження…" else "Немає даних"
                )
                views.setTextColor(R.id.widget_status, palette.onSurface)
                views.setTextViewText(R.id.widget_next, "Натисніть, щоб оновити графік")
                views.setTextColor(R.id.widget_next, palette.onSurfaceVariant)
                views.setImageViewBitmap(
                    R.id.widget_timeline,
                    SvitloWidgetRenderer.renderTimelineBitmap(
                        halves = List(48) { PowerState.UNKNOWN },
                        nowMin = now.minutes,
                        palette = palette
                    )
                )
                views.setTextViewText(R.id.widget_footer, "ДТЕК Київські електромережі")
                views.setTextColor(R.id.widget_footer, palette.onSurfaceVariant)
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
