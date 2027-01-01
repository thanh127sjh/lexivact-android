package com.lexivact.app.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lexivact.app.MainActivity
import com.lexivact.app.R
import com.lexivact.app.data.local.LexiVactDatabase
import com.lexivact.app.widget.LexiVactWidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

object ReminderScheduler {
    const val WORK_NAME = "lexivact_daily_reminder"
    const val NOTIFICATION_CHANNEL_ID = "lexivact_daily_study"
    const val NOTIFICATION_ID = 1001
    private val MIN_NEXT_OCCURRENCE_LEAD_MILLIS = TimeUnit.HOURS.toMillis(1)

    /**
     * Computes delay in milliseconds from [nowMillis] to the next occurrence of
     * [targetHour]:[targetMinute] in [zoneId], rolling to tomorrow if that wall-clock
     * time has already arrived or passed today.
     */
    fun computeInitialDelayMillis(
        nowMillis: Long,
        targetHour: Int,
        targetMinute: Int,
        zoneId: ZoneId
    ): Long {
        require(targetHour in 0..23) { "targetHour must be in 0..23, got $targetHour" }
        require(targetMinute in 0..59) { "targetMinute must be in 0..59, got $targetMinute" }

        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        var target = now.toLocalDate().atTime(targetHour, targetMinute).atZone(zoneId)
        if (!target.isAfter(now)) {
            target = now.toLocalDate().plusDays(1).atTime(targetHour, targetMinute).atZone(zoneId)
        }
        return Duration.between(now, target).toMillis().coerceAtLeast(1L)
    }

    /**
     * Computes delay in milliseconds from [nowMillis] to the next day's occurrence of
     * [targetHour]:[targetMinute] in [zoneId] for worker self-rescheduling, ensuring a
     * lead time > 1 hour so slightly early or same-minute worker execution never re-fires
     * on the same day.
     */
    fun computeNextDayDelayMillis(
        nowMillis: Long,
        targetHour: Int,
        targetMinute: Int,
        zoneId: ZoneId
    ): Long {
        require(targetHour in 0..23) { "targetHour must be in 0..23, got $targetHour" }
        require(targetMinute in 0..59) { "targetMinute must be in 0..59, got $targetMinute" }

        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        var candidate = now.toLocalDate().atTime(targetHour, targetMinute).atZone(zoneId)
        while (Duration.between(now, candidate).toMillis() <= MIN_NEXT_OCCURRENCE_LEAD_MILLIS) {
            candidate = candidate.toLocalDate().plusDays(1).atTime(targetHour, targetMinute).atZone(zoneId)
        }
        return Duration.between(now, candidate).toMillis()
    }

    /**
     * Schedules the daily study reminder (replacing any prior schedule) from user settings
     * or boot receiver so wall-clock time remains accurate across DST transitions.
     */
    fun scheduleDaily(context: Context, hour: Int, minute: Int) {
        val delayMillis = computeInitialDelayMillis(
            nowMillis = System.currentTimeMillis(),
            targetHour = hour,
            targetMinute = minute,
            zoneId = ZoneId.systemDefault()
        )
        enqueueReminderWork(context, delayMillis, ExistingWorkPolicy.REPLACE)
    }

    /**
     * Chains tomorrow's reminder from inside [DailyReminderWorker] using
     * [ExistingWorkPolicy.APPEND_OR_REPLACE] so the currently running worker is never cancelled.
     */
    fun scheduleNextOccurrence(context: Context, hour: Int, minute: Int) {
        val delayMillis = computeNextDayDelayMillis(
            nowMillis = System.currentTimeMillis(),
            targetHour = hour,
            targetMinute = minute,
            zoneId = ZoneId.systemDefault()
        )
        enqueueReminderWork(context, delayMillis, ExistingWorkPolicy.APPEND_OR_REPLACE)
    }

    private fun enqueueReminderWork(
        context: Context,
        delayMillis: Long,
        policy: ExistingWorkPolicy
    ) {
        val request = OneTimeWorkRequestBuilder<DailyReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .addTag(WORK_NAME)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            WORK_NAME,
            policy,
            request
        )
    }

    fun cancel(context: Context) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        workManager.cancelUniqueWork(WORK_NAME)
        workManager.cancelAllWorkByTag(WORK_NAME)
    }
}

class DailyReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        var db: LexiVactDatabase? = null
        val profile = try {
            db = LexiVactDatabase.create(applicationContext)
            db.userProfileDao().getProfile()
        } catch (ce: CancellationException) {
            db?.close()
            throw ce
        } catch (_: Exception) {
            db?.close()
            return Result.retry()
        }

        if (profile == null || !profile.reminderEnabled) {
            db.close()
            return Result.success()
        }

        val (dueVocab, dueErrors) = try {
            val todayEpochDay = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
            val vocabCount = db.vocabSrsDao().countDueCards(todayEpochDay)
            val errorCount = db.errorLogDao().countDueErrors(todayEpochDay)
            vocabCount to errorCount
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            0 to 0
        } finally {
            db.close()
        }

        if (hasNotificationPermission()) {
            ensureNotificationChannel()
            postReminderNotification(dueVocab, dueErrors)
        }

        // Chain tomorrow's occurrence after posting notification without cancelling this running worker.
        ReminderScheduler.scheduleNextOccurrence(
            context = applicationContext,
            hour = profile.reminderHour,
            minute = profile.reminderMinute
        )
        return Result.success()
    }

    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true
        }
        return ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureNotificationChannel() {
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(ReminderScheduler.NOTIFICATION_CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            ReminderScheduler.NOTIFICATION_CHANNEL_ID,
            "Nhắc học hàng ngày",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Thông báo nhắc ôn từ vựng SRS và sổ lỗi sai mỗi ngày"
        }
        manager.createNotificationChannel(channel)
    }

    private fun postReminderNotification(dueVocab: Int, dueErrors: Int) {
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            ReminderScheduler.NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val message = when {
            dueVocab > 0 && dueErrors > 0 ->
                "Bạn có $dueVocab thẻ từ vựng và $dueErrors câu sổ lỗi cần ôn hôm nay."
            dueVocab > 0 ->
                "Bạn có $dueVocab thẻ từ vựng SRS đến hạn ôn hôm nay."
            dueErrors > 0 ->
                "Bạn có $dueErrors câu trong sổ lỗi 1-3-7 cần luyện lại hôm nay."
            else ->
                "Dành 15 phút học bài hôm nay để giữ vững chuỗi học LexiVACT nhé."
        }

        val notification = NotificationCompat.Builder(
            applicationContext,
            ReminderScheduler.NOTIFICATION_CHANNEL_ID
        )
            .setSmallIcon(R.drawable.ic_stat_lexivact)
            .setContentTitle("LexiVACT — Đến giờ ôn tập")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        if (hasNotificationPermission()) {
            try {
                NotificationManagerCompat.from(applicationContext)
                    .notify(ReminderScheduler.NOTIFICATION_ID, notification)
            } catch (_: SecurityException) {
                // Permission revoked concurrently
            }
        }
    }
}

class BootReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            var db: LexiVactDatabase? = null
            try {
                db = LexiVactDatabase.create(appContext)
                val profile = db.userProfileDao().getProfile()
                if (profile?.reminderEnabled == true) {
                    ReminderScheduler.scheduleDaily(
                        context = appContext,
                        hour = profile.reminderHour,
                        minute = profile.reminderMinute
                    )
                }
                LexiVactWidgetUpdater.requestUpdate(appContext)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Avoid boot-time crash if storage or Room is temporarily unavailable.
            } finally {
                db?.close()
                pendingResult.finish()
            }
        }
    }
}
