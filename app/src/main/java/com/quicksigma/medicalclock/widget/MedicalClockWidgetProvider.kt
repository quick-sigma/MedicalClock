package com.quicksigma.medicalclock.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import java.util.concurrent.Executors

class MedicalClockWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        Executors.newSingleThreadExecutor().execute {
            try { WidgetAndOngoing.update(context.applicationContext) } finally { pending.finish() }
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        WidgetAndOngoing.update(context.applicationContext)
    }
}