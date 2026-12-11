package com.example.pantrypal.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.pantrypal.MainActivity
import com.example.pantrypal.PantryPalApplication
import com.example.pantrypal.R
import com.example.pantrypal.util.EXPIRING_WINDOW_DAYS
import com.example.pantrypal.util.expiringCutoffMillis
import java.util.concurrent.TimeUnit

class PantryPalWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        updateWidgets(context)
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "pantry_pal_widget_update"

        fun updateWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, PantryPalWidgetProvider::class.java)
            if (manager.getAppWidgetIds(component).isEmpty()) return

            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<WidgetUpdateWorker>()
                    .setBackoffCriteria(
                        BackoffPolicy.EXPONENTIAL,
                        10L,
                        TimeUnit.SECONDS
                    )
                    .build()
            )
        }

        internal suspend fun updateWidgetsNow(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, PantryPalWidgetProvider::class.java)
            val widgetIds = manager.getAppWidgetIds(component)
            if (widgetIds.isEmpty()) return

            val app = context.applicationContext as PantryPalApplication
            val database = app.database
            val prefs = context.getSharedPreferences(com.example.pantrypal.util.AppPreferences.FILE_NAME, Context.MODE_PRIVATE)
            val week = prefs.getString("active_shopping_week", null) ?: prefs.getString("current_week", "A") ?: "A"
            val openCount = database.shoppingDao().countOpenShoppingItemsForWeek(week)
            val expiring = database.inventoryDao().getExpiringItemsSnapshot(
                expiringCutoffMillis(),
                3
            )
            widgetIds.forEach { widgetId ->
                manager.updateAppWidget(widgetId, createViews(context, openCount, expiring.map { it.name }))
            }
        }

        private fun createViews(context: Context, openCount: Int, expiringNames: List<String>): RemoteViews {
            return RemoteViews(context.packageName, R.layout.pantry_pal_widget).apply {
                setTextViewText(
                    R.id.widget_shopping_count,
                    "$openCount item${if (openCount == 1) "" else "s"} to buy"
                )
                setTextViewText(
                    R.id.widget_expiring,
                    if (expiringNames.isEmpty()) {
                        "Nothing expiring in the next ${EXPIRING_WINDOW_DAYS} days"
                    } else {
                        "Expiring soon: ${expiringNames.joinToString(", ")}"
                    }
                )
                setOnClickPendingIntent(R.id.widget_title, openAppIntent(context))
                setOnClickPendingIntent(R.id.widget_shopping_count, PendingIntent.getActivity(
                    context, 1, Intent(context, MainActivity::class.java).setAction("com.example.pantrypal.OPEN_SHOPPING"),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                ))
                setOnClickPendingIntent(R.id.widget_quick_add, quickAddIntent(context))
            }
        }

        private fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).setAction("com.example.pantrypal.OPEN_PANTRY"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        private fun quickAddIntent(context: Context): PendingIntent = PendingIntent.getActivity(
            context,
            2,
            Intent(context, WidgetQuickAddActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
