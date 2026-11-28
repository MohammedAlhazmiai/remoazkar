package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.HijriCalendar
import com.example.data.PrayerStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * تطبيق مصغر (Widget) لعرض التاريخ الهجري والميلادي والصلاة القادمة على شاشة الهاتف الرئيسية.
 */
class HijriWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action == ACTION_REFRESH ||
            action == Intent.ACTION_DATE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            refreshAll(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.aistudio.zadulmuslim.ACTION_REFRESH_HIJRI_WIDGET"
        const val EXTRA_OPEN_ROUTE = "open_route"

        fun refreshAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext) ?: return
            val component = ComponentName(appContext, HijriWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids != null && ids.isNotEmpty()) {
                updateWidgets(appContext, manager, ids)
            }
        }

        private fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val appContext = context.applicationContext
            HijriCalendar.initOffset(appContext)
            val hijriToday = HijriCalendar.today()
            val gregorianToday = HijriCalendar.todayGregorianYemen(0)
            val dayName = runCatching {
                SimpleDateFormat("EEEE", Locale("ar")).apply {
                    timeZone = TimeZone.getTimeZone("Asia/Aden")
                }.format(Date())
            }.getOrDefault("")
            val gregorianLine = if (dayName.isNotBlank()) {
                "$dayName • ${gregorianToday.formatted}"
            } else {
                gregorianToday.formatted
            }

            val nextPrayer = runCatching { PrayerStore.nextPrayer(appContext) }.getOrNull()
            val prayerLine = if (nextPrayer != null) {
                "القادمة: ${nextPrayer.prayer.type.arabicName} ${nextPrayer.prayer.formatted12()}"
            } else {
                "زاد المسلم"
            }

            val nearestOccasion = runCatching {
                HijriCalendar.upcomingOccasions(hijriToday).firstOrNull()
            }.getOrNull()
            val occasionLine = when {
                nearestOccasion == null -> "تقويم أم القرى"
                nearestOccasion.daysUntil == 0 -> "اليوم: ${nearestOccasion.title}"
                nearestOccasion.daysUntil <= 40 -> "${nearestOccasion.title} (${nearestOccasion.daysUntil} ي)"
                else -> "تقويم أم القرى"
            }

            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }

            val openIntent = Intent(appContext, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_OPEN_ROUTE, "hijri")
            }
            val openPending = PendingIntent.getActivity(appContext, 6401, openIntent, flags)

            val refreshIntent = Intent(appContext, HijriWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPending = PendingIntent.getBroadcast(appContext, 6402, refreshIntent, flags)

            for (appWidgetId in appWidgetIds) {
                val views = RemoteViews(appContext.packageName, R.layout.widget_hijri_date).apply {
                    setTextViewText(R.id.widget_hijri_date, hijriToday.formatted)
                    setTextViewText(R.id.widget_gregorian_date, gregorianLine)
                    setTextViewText(R.id.widget_next_prayer, prayerLine)
                    setTextViewText(R.id.widget_occasion, occasionLine)
                    setOnClickPendingIntent(R.id.widget_hijri_root, openPending)
                    setOnClickPendingIntent(R.id.widget_hijri_refresh, refreshPending)
                }
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }
    }
}
