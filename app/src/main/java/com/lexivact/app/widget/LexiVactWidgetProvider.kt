package com.lexivact.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.lexivact.app.MainActivity
import com.lexivact.app.R
import com.lexivact.app.data.local.LexiVactDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

object LexiVactWidgetUpdater {
    fun requestUpdate(context: Context) {
        try {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext) ?: return
            val component = ComponentName(appContext, LexiVactWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val intent = Intent(appContext, LexiVactWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            appContext.sendBroadcast(intent)
        } catch (_: Exception) {
            // Never crash study flows if launcher widget service is unavailable.
        }
    }
}

class LexiVactWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            var db: LexiVactDatabase? = null
            try {
                db = LexiVactDatabase.create(appContext)
                val today = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
                val profile = db.userProfileDao().getProfile()
                val dailyLog = db.dailyStudyLogDao().getByEpochDay(today)
                val dueVocab = db.vocabSrsDao().countDueCards(today)
                val activeErrors = db.errorLogDao().countActiveErrors()

                val streakDays = profile?.currentStreak ?: 0
                val studyMinutes = dailyLog?.studyMinutes ?: 0
                val targetMinutes = profile?.dailyStudyMinutesTarget ?: 90
                val vactDays = profile?.vactExamEpochDay?.let { (it - today).coerceAtLeast(0L) }
                val thptDays = profile?.thptExamEpochDay?.let { (it - today).coerceAtLeast(0L) }

                val views = buildViews(
                    context = appContext,
                    streakDays = streakDays,
                    studyMinutes = studyMinutes,
                    targetMinutes = targetMinutes,
                    vactDays = vactDays,
                    thptDays = thptDays,
                    dueVocab = dueVocab,
                    activeErrors = activeErrors
                )
                for (widgetId in appWidgetIds) {
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                val fallback = buildViews(
                    context = appContext,
                    streakDays = 0,
                    studyMinutes = 0,
                    targetMinutes = 90,
                    vactDays = null,
                    thptDays = null,
                    dueVocab = 0,
                    activeErrors = 0
                )
                for (widgetId in appWidgetIds) {
                    appWidgetManager.updateAppWidget(widgetId, fallback)
                }
            } finally {
                try {
                    db?.close()
                } catch (_: Exception) {
                    // Ignore close error on teardown.
                }
                pendingResult.finish()
            }
        }
    }

    private fun buildViews(
        context: Context,
        streakDays: Int,
        studyMinutes: Int,
        targetMinutes: Int,
        vactDays: Long?,
        thptDays: Long?,
        dueVocab: Int,
        activeErrors: Int
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_lexivact_summary)
        views.setTextViewText(R.id.widget_streak_text, "🔥 $streakDays ngày • ${studyMinutes}/${targetMinutes}p")
        views.setTextViewText(
            R.id.widget_vact_countdown,
            if (vactDays != null) "Còn $vactDays ngày" else "Chưa đặt"
        )
        views.setTextViewText(
            R.id.widget_thpt_countdown,
            if (thptDays != null) "Còn $thptDays ngày" else "Chưa đặt"
        )
        views.setTextViewText(
            R.id.widget_footer_counts,
            "$dueVocab thẻ SRS chờ ôn • $activeErrors lỗi cần sửa"
        )

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
        return views
    }
}
