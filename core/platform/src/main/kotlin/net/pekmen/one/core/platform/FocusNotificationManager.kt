package net.pekmen.one.core.platform

import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.media.AudioAttributes
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import net.pekmen.one.core.model.FocusPhase
import net.pekmen.one.core.model.PhaseAlertPreference
import java.text.NumberFormat
import java.util.Locale

class FocusNotificationManager(
    private val context: Context,
    private val permissionChecker: SystemPermissionChecker,
    private val launcherActivityClass: Class<out Activity>,
    private val ownerId: String? = null,
    private val publish: (() -> Unit) -> Unit = { it() },
    private val phaseAlertPreference: () -> PhaseAlertPreference = { PhaseAlertPreference() }
) : FocusNotificationGateway {

    private val notificationManager: NotificationManagerCompat = NotificationManagerCompat.from(context)

    fun ensureChannels() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING,
            context.getString(R.string.channel_focus_ongoing_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_focus_ongoing_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        val transitionChannel = NotificationChannel(
            CHANNEL_TRANSITIONS,
            context.getString(R.string.channel_focus_transitions_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_focus_transitions_desc)
            enableVibration(true)
        }
        manager.createNotificationChannels(listOf(ongoingChannel, transitionChannel))
    }

    override fun showRunningNotification(
        sessionId: String,
        profileName: String,
        phase: FocusPhase,
        isCountdown: Boolean,
        chronometerBaseWallMs: Long
    ) {
        if (!permissionChecker.hasNotificationPermission()) return
        ensureChannels()

        val phaseLabel = phaseLabel(phase)
        val notification = NotificationCompat.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle(context.getString(R.string.notif_running_title, profileName, phaseLabel))
            .setContentText(context.getString(R.string.notif_running_body))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setWhen(chronometerBaseWallMs)
            .setUsesChronometer(true)
            .setChronometerCountDown(isCountdown)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(buildPublicVersion())
            .setContentIntent(buildContentIntent())
            .addAction(
                0,
                context.getString(R.string.notif_action_pause),
                buildActionPendingIntent(FocusActionReceiver.ACTION_PAUSE, REQUEST_PAUSE, sessionId)
            )
            .addAction(
                0,
                context.getString(R.string.notif_action_finish),
                buildActionPendingIntent(FocusActionReceiver.ACTION_FINISH, REQUEST_FINISH, sessionId)
            )
            .build()

        postSafely(NOTIFICATION_ID_ONGOING, notification)
    }

    override fun showPausedNotification(
        sessionId: String,
        profileName: String,
        phase: FocusPhase,
        netFocusSec: Long,
        interruptedByReboot: Boolean
    ) {
        if (!permissionChecker.hasNotificationPermission()) return
        ensureChannels()

        val formattedFocus = formatBriefDuration(netFocusSec)
        val title = if (interruptedByReboot) {
            context.getString(R.string.notif_reboot_paused_title, profileName)
        } else {
            context.getString(R.string.notif_paused_title, profileName)
        }
        val body = if (interruptedByReboot) {
            context.getString(R.string.notif_reboot_paused_body, formattedFocus)
        } else {
            context.getString(R.string.notif_paused_body, formattedFocus)
        }
        val channelId = if (interruptedByReboot) phaseChannel() else CHANNEL_ONGOING

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(!interruptedByReboot)
            .setUsesChronometer(false)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(buildPublicVersion())
            .setContentIntent(buildContentIntent())
            .addAction(
                0,
                context.getString(R.string.notif_action_resume),
                buildActionPendingIntent(FocusActionReceiver.ACTION_RESUME, REQUEST_RESUME, sessionId)
            )
            .addAction(
                0,
                context.getString(R.string.notif_action_finish),
                buildActionPendingIntent(FocusActionReceiver.ACTION_FINISH, REQUEST_FINISH, sessionId)
            )
            .build()

        postSafely(NOTIFICATION_ID_ONGOING, notification)
    }

    override fun showAwaitingNextPhaseNotification(
        sessionId: String,
        profileName: String,
        completedPhase: FocusPhase,
        nextPhase: FocusPhase?
    ) {
        if (!permissionChecker.hasNotificationPermission()) return
        ensureChannels()

        val body = if (nextPhase != null) {
            context.getString(R.string.notif_awaiting_next_body, phaseLabel(nextPhase))
        } else {
            context.getString(R.string.notif_awaiting_finish_body)
        }

        val builder = NotificationCompat.Builder(context, phaseChannel())
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle(context.getString(R.string.notif_awaiting_title, profileName))
            .setContentText(body)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(buildPublicVersion())
            .setContentIntent(buildContentIntent())

        if (nextPhase != null) {
            builder.addAction(
                0,
                context.getString(R.string.notif_action_start_next),
                buildActionPendingIntent(FocusActionReceiver.ACTION_START_NEXT, REQUEST_START_NEXT, sessionId)
            )
        }
        builder.addAction(
            0,
            context.getString(R.string.notif_action_finish),
            buildActionPendingIntent(FocusActionReceiver.ACTION_FINISH, REQUEST_FINISH, sessionId)
        )

        postSafely(NOTIFICATION_ID_ONGOING, builder.build())
    }

    override fun showPhaseCompletedAlert(
        profileName: String,
        completedPhase: FocusPhase,
        nextPhase: FocusPhase?
    ) {
        if (!permissionChecker.hasNotificationPermission()) return
        ensureChannels()

        val body = if (nextPhase != null) {
            context.getString(R.string.notif_awaiting_next_body, phaseLabel(nextPhase))
        } else {
            context.getString(R.string.notif_awaiting_finish_body)
        }

        val notification = NotificationCompat.Builder(context, phaseChannel())
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle(context.getString(R.string.notif_awaiting_title, profileName))
            .setContentText(body)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(buildPublicVersion())
            .setContentIntent(buildContentIntent())
            .build()

        postSafely(NOTIFICATION_ID_TRANSITION_ALERT, notification)
    }

    private fun phaseChannel(): String {
        val preference = phaseAlertPreference()
        if (preference.sound && preference.vibration) return CHANNEL_TRANSITIONS
        val id = when {
            preference.sound -> "pekmen_phase_sound"
            preference.vibration -> "pekmen_phase_vibration"
            else -> "pekmen_phase_silent"
        }
        val label = when {
            preference.sound -> R.string.channel_focus_sound
            preference.vibration -> R.string.channel_focus_vibration
            else -> R.string.channel_focus_silent
        }
        val importance = if (preference.sound || preference.vibration) {
            NotificationManager.IMPORTANCE_HIGH
        } else NotificationManager.IMPORTANCE_LOW
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager?.getNotificationChannel(id) == null) {
            manager?.createNotificationChannel(NotificationChannel(id, context.getString(label), importance).apply {
                enableVibration(preference.vibration)
                val sound = Settings.System.DEFAULT_NOTIFICATION_URI.takeIf { preference.sound }
                val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
                setSound(sound, attributes)
            })
        }
        return id
    }

    @SuppressLint("MissingPermission")
    override fun showRoutineEvent(code: String) {
        if (!permissionChecker.hasNotificationPermission()) return
        publish {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return@publish
            val title = context.getString(R.string.channel_focus_automation)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_AUTOMATION, title, NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                }
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_AUTOMATION)
                .setSmallIcon(R.drawable.ic_stat_focus)
                .setContentTitle(title)
                .setContentText(code)
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setSilent(true)
                .setTimeoutAfter(AUTOMATION_TIMEOUT_MS)
                .build()
            try {
                // Each committed transition is a separate notification.
                val tag = java.util.UUID.randomUUID().toString()
                notificationManager.notify(tag, NOTIFICATION_ID_AUTOMATION, notification)
            } catch (_: SecurityException) {
                // Notification permission can change between the check and the post.
            }
        }
    }

    override fun cancelAllSessionNotifications() = publish {
        notificationManager.cancel(NOTIFICATION_ID_ONGOING)
        notificationManager.cancel(NOTIFICATION_ID_TRANSITION_ALERT)
    }

    @SuppressLint("MissingPermission")
    private fun postSafely(id: Int, notification: android.app.Notification) {
        if (!permissionChecker.hasNotificationPermission()) return
        publish { notificationManager.notify(id, notification) }
    }

    private fun buildPublicVersion(): android.app.Notification {
        return NotificationCompat.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle(context.getString(R.string.notif_public_ongoing_title))
            .setContentText(context.getString(R.string.notif_public_ongoing_body))
            .build()
    }

    private fun buildContentIntent(): PendingIntent {
        val intent = Intent(context, launcherActivityClass).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CONTENT,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildActionPendingIntent(action: String, requestCode: Int, sessionId: String): PendingIntent {
        val intent = Intent(context, FocusActionReceiver::class.java).apply {
            this.action = action
            data = Uri.fromParts("pekmen-focus", "${ownerId.orEmpty()}/$sessionId", null)
            putExtra(FocusActionReceiver.EXTRA_OWNER_ID, ownerId)
            putExtra(FocusActionReceiver.EXTRA_SESSION_ID, sessionId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun phaseLabel(phase: FocusPhase): String {
        return when (phase) {
            FocusPhase.FOCUS -> context.getString(R.string.notif_phase_focus)
            FocusPhase.SHORT_BREAK -> context.getString(R.string.notif_phase_short_break)
            FocusPhase.LONG_BREAK -> context.getString(R.string.notif_phase_long_break)
        }
    }

    private fun formatBriefDuration(totalSeconds: Long): String {
        val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
        val nf = NumberFormat.getIntegerInstance(locale)
        val minutes = totalSeconds.coerceAtLeast(0L) / 60L
        val hours = minutes / 60L
        val remMin = minutes % 60L
        return if (hours > 0L) {
            context.getString(R.string.notif_duration_hm, nf.format(hours), nf.format(remMin))
        } else {
            context.getString(R.string.notif_duration_m, nf.format(minutes))
        }
    }

    private companion object {
        const val CHANNEL_AUTOMATION = "pekmen_focus_automation"
        const val NOTIFICATION_ID_AUTOMATION = 1003
        const val AUTOMATION_TIMEOUT_MS = 30_000L
        const val CHANNEL_ONGOING = "pekmen_focus_ongoing"
        const val CHANNEL_TRANSITIONS = "pekmen_focus_transitions"
        const val NOTIFICATION_ID_ONGOING = 1001
        const val NOTIFICATION_ID_TRANSITION_ALERT = 1002
        const val REQUEST_CONTENT = 4200
        const val REQUEST_PAUSE = 4201
        const val REQUEST_RESUME = 4202
        const val REQUEST_START_NEXT = 4203
        const val REQUEST_FINISH = 4204
    }
}
