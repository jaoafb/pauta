package app.pauta.data.reminders

import android.Manifest
import android.app.AlarmManager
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
import app.pauta.MainActivity
import app.pauta.PautaApplication
import app.pauta.R
import app.pauta.domain.model.TermStatus
import app.pauta.domain.rules.PautaReminderRules
import app.pauta.ui.widget.PautaWidgetActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Agendador local leve de lembretes do pauta (Etapa C · 2.5.0).
 * Usa AlarmManager inexato (`setAndAllowWhileIdle`), sem `SCHEDULE_EXACT_ALARM` e sem internet.
 */
object PautaReminderScheduler {
    private const val CHANNEL_ID = "pauta_reminders"
    private const val CHANNEL_NAME = "Lembretes acadêmicos"
    private const val REQUEST_CODE = 2501

    internal const val EXTRA_NOTIFICATION_ID = "pauta_reminder_id"
    internal const val EXTRA_TITLE = "pauta_reminder_title"
    internal const val EXTRA_BODY = "pauta_reminder_body"
    internal const val EXTRA_COURSE_ID = "pauta_reminder_course_id"
    internal const val EXTRA_OPEN_CALENDAR = "pauta_reminder_open_calendar"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun sync(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching { syncNow(appContext) }
        }
    }

    suspend fun syncNow(context: Context) {
        val app = context.applicationContext as? PautaApplication ?: return
        val container = app.container
        val prefs = container.preferencesRepository.getPreferences()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        if (!prefs.anyReminderEnabled) {
            cancel(context, alarmManager)
            return
        }

        val terms = container.repository.getAllTerms()
        val activeTerm = terms.firstOrNull { it.id == prefs.activeTermId && it.status == TermStatus.ACTIVE }
            ?: terms.firstOrNull { it.status == TermStatus.ACTIVE }
        val courses = activeTerm?.let { t ->
            container.repository.getAllCourses().filter { it.termId == t.id }
        }.orEmpty()
        val schedules = container.repository.getAllSchedules()
        val overrides = container.repository.getAllClassOverrides()
        val events = container.repository.getAllEvents()
        val institutionalEvents = container.repository.getInstitutionalEvents()
        val bounds = activeTerm?.let { container.institutionalCalendarSync.officialBounds(it.code) }

        val now = LocalDateTime.of(container.time.today(), container.time.currentTime())
        val next = PautaReminderRules.computeNextReminder(
            now = now,
            preferences = prefs,
            activeTerm = activeTerm,
            courses = courses,
            schedules = schedules,
            overrides = overrides,
            events = events,
            institutionalEvents = institutionalEvents,
            officialBounds = bounds,
        )

        if (next == null) {
            cancel(context, alarmManager)
            return
        }

        val triggerMillis = next.triggerAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val intent = Intent(context, PautaReminderReceiver::class.java).apply {
            putExtra(EXTRA_NOTIFICATION_ID, next.id)
            putExtra(EXTRA_TITLE, next.title)
            putExtra(EXTRA_BODY, next.body)
            next.courseId?.let { putExtra(EXTRA_COURSE_ID, it) }
            putExtra(EXTRA_OPEN_CALENDAR, next.openCalendar)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
    }

    private fun cancel(context: Context, alarmManager: AlarmManager) {
        val intent = Intent(context, PautaReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    internal fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Avisos locais de aulas, avaliações, marcos da UFRN e resumo semanal."
            }
            nm.createNotificationChannel(channel)
        }
    }

    internal fun postNotification(
        context: Context,
        id: Int,
        title: String,
        body: String,
        courseId: Long?,
        openCalendar: Boolean,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            when {
                courseId != null && courseId > 0L -> {
                    action = PautaWidgetActions.ACTION_OPEN_COURSE
                    putExtra(PautaWidgetActions.EXTRA_COURSE_ID, courseId)
                }
                openCalendar -> {
                    action = PautaWidgetActions.ACTION_OPEN_CALENDAR
                }
            }
        }
        val contentPi = PendingIntent.getActivity(
            context,
            id,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_calendar)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(contentPi)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}

class PautaReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(PautaReminderScheduler.EXTRA_NOTIFICATION_ID, 1001)
        val title = intent.getStringExtra(PautaReminderScheduler.EXTRA_TITLE) ?: return
        val body = intent.getStringExtra(PautaReminderScheduler.EXTRA_BODY) ?: return
        val courseId = intent.getLongExtra(PautaReminderScheduler.EXTRA_COURSE_ID, -1L).takeIf { it > 0L }
        val openCalendar = intent.getBooleanExtra(PautaReminderScheduler.EXTRA_OPEN_CALENDAR, false)

        PautaReminderScheduler.postNotification(
            context = context,
            id = id,
            title = title,
            body = body,
            courseId = courseId,
            openCalendar = openCalendar,
        )
        // Agenda automaticamente o próximo lembrete
        PautaReminderScheduler.sync(context)
    }
}
