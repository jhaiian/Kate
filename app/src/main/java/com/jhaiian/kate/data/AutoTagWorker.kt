package com.jhaiian.kate.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.jhaiian.kate.MainActivity
import com.jhaiian.kate.R
import com.jhaiian.kate.ui.theme.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object AutoTagRunner {
    const val STAGE_MATCH = "match"
    const val STAGE_APPLY = "apply"
    const val KEY_STAGE = "stage"
    private const val UNIQUE_NAME = "auto_tag"

    fun enqueue(context: Context, stage: String) {
        val builder = OneTimeWorkRequestBuilder<AutoTagWorker>()
            .setInputData(workDataOf(KEY_STAGE to stage))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        if (stage == STAGE_MATCH) {
            builder.setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        }
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.REPLACE, builder.build())
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_NAME)
    }
}

class AutoTagWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private var lastNotified = 0L

    override suspend fun getForegroundInfo(): ForegroundInfo =
        AutoTagNotifications.foreground(applicationContext, inputData.getString(AutoTagRunner.KEY_STAGE) == AutoTagRunner.STAGE_APPLY)

    override suspend fun doWork(): Result {
        val context = applicationContext
        AutoTagStore.load(context)
        return when (inputData.getString(AutoTagRunner.KEY_STAGE)) {
            AutoTagRunner.STAGE_MATCH -> runMatch(context)
            AutoTagRunner.STAGE_APPLY -> runApply(context)
            else -> Result.failure()
        }
    }

    private suspend fun runMatch(context: Context): Result {
        if (AutoTagStore.phase != AutoTagPhase.MATCHING) return Result.success()
        setForeground(getForegroundInfo())
        val completed = AutoTagEngine.match(context) { pushProgress() }
        if (!completed) {
            if (runAttemptCount < MAX_ATTEMPTS) return Result.retry()
            AutoTagStore.expirePending()
        }
        if (AutoTagStore.cancelRequested || AutoTagStore.phase != AutoTagPhase.MATCHING) return Result.success()
        AutoTagStore.finishMatching(context, cancelled = false)
        if (!AutoTagStore.panelVisible) AutoTagNotifications.matchingDone(context, AutoTagStore.matchedCount)
        return Result.success()
    }

    private suspend fun runApply(context: Context): Result {
        if (AutoTagStore.phase != AutoTagPhase.APPLYING) return Result.success()
        setForeground(getForegroundInfo())
        val outcome = AutoTagEngine.apply(context) { pushProgress() }
        if (AutoTagStore.cancelRequested || AutoTagStore.phase != AutoTagPhase.APPLYING) return Result.success()
        AutoTagStore.finishApplying(context, outcome)
        if (!AutoTagStore.panelVisible) AutoTagNotifications.applyDone(context, outcome)
        return Result.success()
    }

    private suspend fun pushProgress() {
        val now = System.currentTimeMillis()
        if (now - lastNotified < NOTIFY_INTERVAL_MS) return
        lastNotified = now
        setForeground(getForegroundInfo())
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
        const val NOTIFY_INTERVAL_MS = 700L
    }
}

class AutoTagCancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                AutoTagStore.load(appContext)
                AutoTagStore.requestCancel(appContext)
            } finally {
                pending.finish()
            }
        }
    }
}

internal object AutoTagNotifications {
    private const val PROGRESS_CHANNEL = "auto_tag_progress"
    private const val DONE_CHANNEL = "auto_tag_done"
    private const val PROGRESS_ID = 4101
    private const val DONE_ID = 4102

    fun foreground(context: Context, applying: Boolean): ForegroundInfo {
        val localized = AppLanguage.wrap(context)
        ensureChannels(localized)
        val done = AutoTagStore.processed
        val all = AutoTagStore.total
        val stop = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, AutoTagCancelReceiver::class.java).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(localized, PROGRESS_CHANNEL)
            .setSmallIcon(R.drawable.ic_widget_music_note)
            .setContentTitle(localized.getString(if (applying) R.string.auto_tag_applying_title else R.string.auto_tag_matching_title))
            .setContentText(localized.getString(R.string.tag_editor_progress, done.coerceAtMost(all), all))
            .setProgress(all, done.coerceAtMost(all), all == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openIntent(context))
            .addAction(0, localized.getString(R.string.auto_tag_stop), stop)
            .build()
        return ForegroundInfo(PROGRESS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    fun matchingDone(context: Context, matched: Int) {
        val localized = AppLanguage.wrap(context)
        post(
            localized,
            localized.getString(R.string.auto_tag_done_matching_title),
            localized.getString(R.string.auto_tag_done_matching_text, matched)
        )
    }

    fun applyDone(context: Context, outcome: AutoTagResult) {
        val localized = AppLanguage.wrap(context)
        val text = buildList {
            add(localized.getString(R.string.auto_tag_result_updated, outcome.applied))
            if (outcome.failed > 0) add(localized.getString(R.string.auto_tag_result_failed, outcome.failed))
        }.joinToString(" · ")
        post(localized, localized.getString(R.string.auto_tag_done_applied_title), text)
    }

    private fun post(context: Context, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannels(context)
        val notification: Notification = NotificationCompat.Builder(context, DONE_CHANNEL)
            .setSmallIcon(R.drawable.ic_widget_music_note)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openIntent(context))
            .build()
        NotificationManagerCompat.from(context).notify(DONE_ID, notification)
    }

    private fun openIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_OPEN_AUTO_TAG, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                PROGRESS_CHANNEL,
                context.getString(R.string.auto_tag_channel_progress),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        manager.createNotificationChannel(
            NotificationChannel(
                DONE_CHANNEL,
                context.getString(R.string.auto_tag_channel_done),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
    }
}
