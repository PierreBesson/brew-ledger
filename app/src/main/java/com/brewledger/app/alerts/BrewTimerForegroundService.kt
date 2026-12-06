package com.brewledger.app.alerts

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.brewledger.app.BrewLedgerApplication
import com.brewledger.app.MainActivity
import com.brewledger.app.R
import com.brewledger.app.data.BrewMath
import com.brewledger.app.data.BrewMode
import com.brewledger.app.data.PourSchedulePreferences
import com.brewledger.app.data.PourStep
import com.brewledger.app.ui.TimerPhase
import com.brewledger.app.ui.i18n.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps the brew timer alert engine (synthesized chimes,
 * localized TTS voice prompts, and haptic feedback) running reliably in the background
 * when the user switches apps or locks the screen, and posts an actionable "Brew Complete"
 * notification that finishes the brew and jumps directly to Evaluation when tapped.
 */
class BrewTimerForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickJob: Job? = null
    private val tracker = BrewTimerAlertTracker()

    @Volatile
    private var currentPhase: TimerPhase = TimerPhase.EXTRACTING

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val mode = BrewMode.fromNameOrDefault(intent.getStringExtra(EXTRA_MODE).orEmpty())
                val startRealtimeMs = intent.getLongExtra(EXTRA_START_REALTIME_MS, SystemClock.elapsedRealtime())
                val yieldGrams = intent.getDoubleExtra(EXTRA_YIELD_GRAMS, 200.0)
                val pourCount = intent.getIntExtra(EXTRA_POUR_COUNT, 5)
                val bloomSec = intent.getDoubleExtra(EXTRA_BLOOM_SEC, 18.0)
                val targetMaxSec = intent.getDoubleExtra(EXTRA_TARGET_MAX_SEC, if (mode == BrewMode.FILTER) 180.0 else 32.0)
                val beanName = intent.getStringExtra(EXTRA_BEAN_NAME).orEmpty()
                val phaseName = intent.getStringExtra(EXTRA_PHASE).orEmpty()
                currentPhase = TimerPhase.entries.firstOrNull { it.name == phaseName }
                    ?: if (mode == BrewMode.FILTER) TimerPhase.EXTRACTING else TimerPhase.PRE_INFUSION

                ensureChannels()
                val app = application as BrewLedgerApplication
                val language = app.languagePreferences.load()
                val customSchedule = app.pourSchedulePreferences.loadCustomSchedule()
                val schedule = PourSchedulePreferences.resolveSchedule(yieldGrams, pourCount, customSchedule)

                val initialNotification = buildOngoingNotification(
                    mode = mode,
                    beanName = beanName,
                    elapsedSec = ((SystemClock.elapsedRealtime() - startRealtimeMs).coerceAtLeast(0L)) / 1000.0,
                    schedule = schedule,
                    language = language
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(
                        NOTIF_ID_ONGOING,
                        initialNotification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    )
                } else {
                    startForeground(NOTIF_ID_ONGOING, initialNotification)
                }

                startTickLoop(
                    mode = mode,
                    beanName = beanName,
                    startRealtimeMs = startRealtimeMs,
                    schedule = schedule,
                    bloomSec = bloomSec,
                    targetMaxSec = targetMaxSec
                )
            }

            ACTION_UPDATE_PHASE -> {
                val phaseName = intent.getStringExtra(EXTRA_PHASE).orEmpty()
                TimerPhase.entries.firstOrNull { it.name == phaseName }?.let {
                    currentPhase = it
                }
            }

            ACTION_STOP -> {
                stopTickingAndSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startTickLoop(
        mode: BrewMode,
        beanName: String,
        startRealtimeMs: Long,
        schedule: List<PourStep>,
        bloomSec: Double,
        targetMaxSec: Double
    ) {
        tickJob?.cancel()
        tracker.reset()
        val app = application as BrewLedgerApplication
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        tickJob = serviceScope.launch {
            var lastNotifSec = -1L
            while (isActive) {
                val elapsedMs = (SystemClock.elapsedRealtime() - startRealtimeMs).coerceAtLeast(0L)
                val elapsedSec = elapsedMs / 1000.0
                val settings = app.alertPreferences.load()
                val language = app.languagePreferences.load()

                val events = if (mode == BrewMode.FILTER) {
                    tracker.evaluateFilterTick(
                        elapsedSeconds = elapsedSec,
                        schedule = schedule,
                        targetDrawdownSeconds = targetMaxSec
                    )
                } else {
                    tracker.evaluateEspressoTick(
                        elapsedSeconds = elapsedSec,
                        phase = currentPhase,
                        configuredBloomSeconds = bloomSec,
                        targetMaxSeconds = targetMaxSec
                    )
                }

                events.forEach { event ->
                    app.alertEngine.dispatch(event, settings, language)
                    if (event is BrewAlertEvent.FilterTargetReached ||
                        event is BrewAlertEvent.EspressoTargetReached
                    ) {
                        postBrewCompleteNotification(
                            notificationManager = notificationManager,
                            mode = mode,
                            beanName = beanName,
                            language = language
                        )
                    }
                }

                val wholeSec = elapsedMs / 1000L
                if (wholeSec != lastNotifSec) {
                    lastNotifSec = wholeSec
                    val notif = buildOngoingNotification(
                        mode = mode,
                        beanName = beanName,
                        elapsedSec = elapsedSec,
                        schedule = schedule,
                        language = language
                    )
                    runCatching { notificationManager.notify(NOTIF_ID_ONGOING, notif) }
                }

                delay(150L)
            }
        }
    }

    private fun stopTickingAndSelf() {
        tickJob?.cancel()
        tickJob = null
        tracker.reset()
        (application as? BrewLedgerApplication)?.alertEngine?.stopSpeaking()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        tickJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureChannels() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING,
            "Active Brew Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps the Cadence brew timer and stage alerts active in the background"
            setShowBadge(false)
        }

        val completeChannel = NotificationChannel(
            CHANNEL_COMPLETE,
            "Brew Complete Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifies when your brew reaches target extraction time"
        }

        manager.createNotificationChannel(ongoingChannel)
        manager.createNotificationChannel(completeChannel)
    }

    private fun buildOngoingNotification(
        mode: BrewMode,
        beanName: String,
        elapsedSec: Double,
        schedule: List<PourStep>,
        language: AppLanguage
    ): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val finishIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_FINISH_BREW, true)
        }
        val finishPending = PendingIntent.getActivity(
            this,
            REQ_FINISH_BREW,
            finishIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timeText = if (mode == BrewMode.FILTER) {
            BrewMath.formatMinSec(elapsedSec)
        } else {
            BrewMath.formatSeconds(elapsedSec)
        }

        val modeTitle = when (language) {
            AppLanguage.FRENCH -> if (mode == BrewMode.FILTER) "Filtre" else "Espresso"
            AppLanguage.CHINESE -> if (mode == BrewMode.FILTER) "手冲" else "意式"
            AppLanguage.ENGLISH -> if (mode == BrewMode.FILTER) "Filter" else "Espresso"
        }
        val title = buildString {
            append("Cadence • $modeTitle $timeText")
            if (beanName.isNotBlank()) append(" • $beanName")
        }

        val contentText = if (mode == BrewMode.FILTER) {
            val next = schedule.firstOrNull { it.startSeconds > elapsedSec }
            if (next != null) {
                val rem = kotlin.math.ceil(next.startSeconds - elapsedSec).toInt().coerceAtLeast(0)
                when (language) {
                    AppLanguage.FRENCH -> "Prochain : Versement ${next.number} (${next.targetGrams}g) dans ${rem}s"
                    AppLanguage.CHINESE -> "下一段：第 ${next.number} 段 (${next.targetGrams}g) · 还有 ${rem}s"
                    AppLanguage.ENGLISH -> "Next: Pour ${next.number} (${next.targetGrams}g) in ${rem}s"
                }
            } else {
                when (language) {
                    AppLanguage.FRENCH -> "Écoulement en cours…"
                    AppLanguage.CHINESE -> "正在滴滤下水…"
                    AppLanguage.ENGLISH -> "Drawdown in progress…"
                }
            }
        } else {
            when (language) {
                AppLanguage.FRENCH -> if (currentPhase == TimerPhase.PRE_INFUSION) "Pré-infusion en cours" else "Extraction en cours"
                AppLanguage.CHINESE -> if (currentPhase == TimerPhase.PRE_INFUSION) "预浸泡中" else "萃取中"
                AppLanguage.ENGLISH -> if (currentPhase == TimerPhase.PRE_INFUSION) "Blooming" else "Extracting"
            }
        }

        val finishActionLabel = when (language) {
            AppLanguage.FRENCH -> "Terminer"
            AppLanguage.CHINESE -> "完成萃取"
            AppLanguage.ENGLISH -> "Finish Brew"
        }

        return NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(openPending)
            .addAction(0, finishActionLabel, finishPending)
            .build()
    }

    private fun postBrewCompleteNotification(
        notificationManager: NotificationManager,
        mode: BrewMode,
        beanName: String,
        language: AppLanguage
    ) {
        val finishIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_FINISH_BREW, true)
        }
        val finishPending = PendingIntent.getActivity(
            this,
            REQ_COMPLETE_TAP,
            finishIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when (language) {
            AppLanguage.FRENCH -> if (mode == BrewMode.FILTER) "Extraction filtre terminée" else "Extraction terminée"
            AppLanguage.CHINESE -> if (mode == BrewMode.FILTER) "手冲时间已到" else "意式目标时长已到"
            AppLanguage.ENGLISH -> if (mode == BrewMode.FILTER) "Filter brew complete" else "Target shot time reached"
        }
        val body = when (language) {
            AppLanguage.FRENCH -> buildString {
                if (beanName.isNotBlank()) append("$beanName • ")
                append("Appuyez pour terminer et évaluer.")
            }
            AppLanguage.CHINESE -> buildString {
                if (beanName.isNotBlank()) append("$beanName • ")
                append("点击直接结束并进入风味评价。")
            }
            AppLanguage.ENGLISH -> buildString {
                if (beanName.isNotBlank()) append("$beanName • ")
                append("Tap to finish brew and evaluate.")
            }
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_COMPLETE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(finishPending)
            .build()

        runCatching { notificationManager.notify(NOTIF_ID_COMPLETE, notification) }
    }

    companion object {
        const val EXTRA_FINISH_BREW = "com.brewledger.app.EXTRA_FINISH_BREW"

        private const val ACTION_START = "com.brewledger.app.action.START_BREW_TIMER"
        private const val ACTION_UPDATE_PHASE = "com.brewledger.app.action.UPDATE_BREW_PHASE"
        private const val ACTION_STOP = "com.brewledger.app.action.STOP_BREW_TIMER"

        private const val EXTRA_MODE = "extra_mode"
        private const val EXTRA_START_REALTIME_MS = "extra_start_realtime_ms"
        private const val EXTRA_YIELD_GRAMS = "extra_yield_grams"
        private const val EXTRA_POUR_COUNT = "extra_pour_count"
        private const val EXTRA_BLOOM_SEC = "extra_bloom_sec"
        private const val EXTRA_TARGET_MAX_SEC = "extra_target_max_sec"
        private const val EXTRA_BEAN_NAME = "extra_bean_name"
        private const val EXTRA_PHASE = "extra_phase"

        private const val CHANNEL_ONGOING = "cadence_brew_timer_ongoing"
        private const val CHANNEL_COMPLETE = "cadence_brew_timer_complete"
        private const val NOTIF_ID_ONGOING = 4001
        private const val NOTIF_ID_COMPLETE = 4002
        private const val REQ_OPEN_APP = 5001
        private const val REQ_FINISH_BREW = 5002
        private const val REQ_COMPLETE_TAP = 5003

        fun start(
            context: Context,
            mode: BrewMode,
            beanName: String,
            elapsedOffsetMs: Long,
            yieldGrams: Double,
            pourCount: Int,
            bloomSec: Double,
            targetMaxSec: Double,
            phase: TimerPhase
        ) {
            val intent = Intent(context, BrewTimerForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODE, mode.name)
                putExtra(EXTRA_BEAN_NAME, beanName)
                putExtra(EXTRA_START_REALTIME_MS, SystemClock.elapsedRealtime() - elapsedOffsetMs)
                putExtra(EXTRA_YIELD_GRAMS, yieldGrams)
                putExtra(EXTRA_POUR_COUNT, pourCount)
                putExtra(EXTRA_BLOOM_SEC, bloomSec)
                putExtra(EXTRA_TARGET_MAX_SEC, targetMaxSec)
                putExtra(EXTRA_PHASE, phase.name)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun updatePhase(context: Context, phase: TimerPhase) {
            val intent = Intent(context, BrewTimerForegroundService::class.java).apply {
                action = ACTION_UPDATE_PHASE
                putExtra(EXTRA_PHASE, phase.name)
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BrewTimerForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(NOTIF_ID_COMPLETE)
            }
        }
    }
}
