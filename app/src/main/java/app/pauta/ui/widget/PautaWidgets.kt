package app.pauta.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import app.pauta.MainActivity
import app.pauta.PautaApplication
import app.pauta.R
import app.pauta.domain.model.ClassOverrideType
import app.pauta.domain.model.TermStatus
import app.pauta.domain.model.UfrnCampus
import app.pauta.domain.rules.AgendaResolver
import app.pauta.domain.rules.StudyScheduleRules
import app.pauta.ui.common.PautaFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object PautaWidgetActions {
    const val ACTION_OPEN_CALENDAR = "app.pauta.ACTION_OPEN_CALENDAR"
    const val ACTION_NEW_COURSE = "app.pauta.ACTION_NEW_COURSE"
    const val ACTION_IMPORT_PDF = "app.pauta.ACTION_IMPORT_PDF"
    const val ACTION_OPEN_COURSE = "app.pauta.ACTION_OPEN_COURSE"
    const val EXTRA_COURSE_ID = "extra_course_id"
}

class PautaNextClassWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pendingResult = goAsync()
        PautaWidgetUpdater.updateNextClassWidgets(context, appWidgetManager, appWidgetIds) {
            pendingResult.finish()
        }
    }
}

class PautaUpcomingWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pendingResult = goAsync()
        PautaWidgetUpdater.updateUpcomingWidgets(context, appWidgetManager, appWidgetIds) {
            pendingResult.finish()
        }
    }
}

object PautaWidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun updateAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val nextIds = manager.getAppWidgetIds(ComponentName(appContext, PautaNextClassWidgetProvider::class.java))
        if (nextIds.isNotEmpty()) {
            updateNextClassWidgets(appContext, manager, nextIds)
        }
        val upcomingIds = manager.getAppWidgetIds(ComponentName(appContext, PautaUpcomingWidgetProvider::class.java))
        if (upcomingIds.isNotEmpty()) {
            updateUpcomingWidgets(appContext, manager, upcomingIds)
        }
    }

    fun updateNextClassWidgets(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray,
        onComplete: () -> Unit = {},
    ) {
        scope.launch {
            try {
                val app = context.applicationContext as? PautaApplication ?: return@launch
                val c = app.container
                val today = c.time.today()
                val nowTime = c.time.currentTime()
                val terms = c.repository.getAllTerms()
                val prefs = c.preferencesRepository.getPreferences()
                val activeTerm = terms.firstOrNull { it.id == prefs.activeTermId && it.status == TermStatus.ACTIVE }
                    ?: terms.firstOrNull { it.status == TermStatus.ACTIVE }
                val activeCourses = if (activeTerm != null) {
                    c.repository.getAllCourses().filter { it.termId == activeTerm.id }
                } else {
                    emptyList()
                }
                val schedules = c.repository.getAllSchedules()
                val overrides = c.repository.getAllClassOverrides()
                val events = c.repository.getAllEvents()
                val meta = c.repository.getInstitutionalMeta()
                val campus = meta?.campus ?: UfrnCampus.NATAL
                val instEvents = StudyScheduleRules.filterInstitutionalEventsForCampus(
                    c.repository.getInstitutionalEvents(),
                    campus,
                )
                val bounds = activeTerm?.let { c.institutionalCalendarSync.officialBounds(it.code) }

                val agenda = AgendaResolver.buildHomeAgenda(
                    today = today,
                    currentTime = nowTime,
                    activeTermCode = activeTerm?.code,
                    activeTermCourses = activeCourses,
                    schedules = schedules,
                    events = events,
                    activeTerm = activeTerm,
                    officialTermBounds = bounds,
                    institutionalEvents = instEvents,
                    classOverrides = overrides,
                )

                val nextClass = agenda.nextClass
                val nextAssessment = agenda.upcomingAssessments.firstOrNull()

                val badgeText: String
                val eyebrowText: String
                val titleText: String
                val subtitleText: String
                val targetIntent: Intent

                if (nextClass != null) {
                    val timeRange = buildString {
                        nextClass.startTime?.let { append(PautaFormatters.formatTime(it)) }
                        nextClass.endTime?.let {
                            append("–")
                            append(PautaFormatters.formatTime(it))
                        }
                    }.ifBlank { "Hoje" }
                    badgeText = timeRange
                    eyebrowText = when (nextClass.classOverrideType) {
                        ClassOverrideType.MODIFIED -> "Próxima aula · alterada"
                        ClassOverrideType.RESCHEDULED -> "Próxima aula · remarcada"
                        ClassOverrideType.MAKEUP -> "Próxima aula · reposição"
                        else -> "Próxima aula"
                    }
                    titleText = nextClass.title
                    subtitleText = nextClass.location ?: (activeTerm?.code ?: "Hoje")
                    targetIntent = Intent(context, MainActivity::class.java).apply {
                        if (nextClass.courseId != null) {
                            action = PautaWidgetActions.ACTION_OPEN_COURSE
                            putExtra(PautaWidgetActions.EXTRA_COURSE_ID, nextClass.courseId)
                        }
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                } else if (nextAssessment != null) {
                    badgeText = PautaFormatters.formatCompactDateRange(nextAssessment.date, null)
                    eyebrowText = "Próxima avaliação"
                    titleText = nextAssessment.title
                    subtitleText = listOfNotNull(
                        nextAssessment.subtitle,
                        nextAssessment.startTime?.let(PautaFormatters::formatTime),
                    ).joinToString(" · ").ifBlank { "Sem horário definido" }
                    targetIntent = Intent(context, MainActivity::class.java).apply {
                        action = PautaWidgetActions.ACTION_OPEN_CALENDAR
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                } else {
                    badgeText = activeTerm?.code ?: "Hoje"
                    eyebrowText = PautaFormatters.formatWeekdayDate(today)
                    titleText = "Seu dia está livre"
                    subtitleText = "Sem aulas ou provas pendentes"
                    targetIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                }

                val pendingIntent = PendingIntent.getActivity(
                    context,
                    101,
                    targetIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                for (id in appWidgetIds) {
                    val views = RemoteViews(context.packageName, R.layout.widget_pauta_next_class).apply {
                        setTextViewText(R.id.widget_badge, badgeText)
                        setTextViewText(R.id.widget_eyebrow, eyebrowText)
                        setTextViewText(R.id.widget_title, titleText)
                        setTextViewText(R.id.widget_subtitle, subtitleText)
                        setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                    }
                    manager.updateAppWidget(id, views)
                }
            } finally {
                onComplete()
            }
        }
    }

    fun updateUpcomingWidgets(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray,
        onComplete: () -> Unit = {},
    ) {
        scope.launch {
            try {
                val app = context.applicationContext as? PautaApplication ?: return@launch
                val c = app.container
                val today = c.time.today()
                val nowTime = c.time.currentTime()
                val terms = c.repository.getAllTerms()
                val prefs = c.preferencesRepository.getPreferences()
                val activeTerm = terms.firstOrNull { it.id == prefs.activeTermId && it.status == TermStatus.ACTIVE }
                    ?: terms.firstOrNull { it.status == TermStatus.ACTIVE }
                val activeCourses = if (activeTerm != null) {
                    c.repository.getAllCourses().filter { it.termId == activeTerm.id }
                } else {
                    emptyList()
                }
                val events = c.repository.getAllEvents()
                val meta = c.repository.getInstitutionalMeta()
                val campus = meta?.campus ?: UfrnCampus.NATAL
                val instEvents = StudyScheduleRules.filterInstitutionalEventsForCampus(
                    c.repository.getInstitutionalEvents(),
                    campus,
                )

                val agenda = AgendaResolver.buildHomeAgenda(
                    today = today,
                    currentTime = nowTime,
                    activeTermCode = activeTerm?.code,
                    activeTermCourses = activeCourses,
                    schedules = emptyList(),
                    events = events,
                    activeTerm = activeTerm,
                    institutionalEvents = instEvents,
                )

                val lines = mutableListOf<String>()
                agenda.upcomingAssessments.take(3).forEach { ev ->
                    val d = PautaFormatters.formatCompactDateRange(ev.date, null)
                    lines.add("$d · ${ev.title}")
                }
                if (lines.size < 3) {
                    val nextInst = instEvents
                        .filter { !it.startDate.isBefore(today) }
                        .minByOrNull { it.startDate }
                    if (nextInst != null) {
                        val d = PautaFormatters.formatCompactDateRange(nextInst.startDate, null)
                        lines.add("UFRN $d · ${nextInst.title}")
                    }
                }

                val targetIntent = Intent(context, MainActivity::class.java).apply {
                    action = PautaWidgetActions.ACTION_OPEN_CALENDAR
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    102,
                    targetIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                val badge = activeTerm?.code ?: "UFRN 2027"
                val line1 = lines.getOrNull(0) ?: "Sem avaliações próximas"
                val line2 = lines.getOrNull(1).orEmpty()
                val line3 = lines.getOrNull(2).orEmpty()

                for (id in appWidgetIds) {
                    val views = RemoteViews(context.packageName, R.layout.widget_pauta_upcoming).apply {
                        setTextViewText(R.id.widget_upcoming_badge, badge)
                        setTextViewText(R.id.widget_item_1, line1)
                        setTextViewText(R.id.widget_item_2, line2)
                        setViewVisibility(R.id.widget_item_2, if (line2.isNotEmpty()) View.VISIBLE else View.GONE)
                        setTextViewText(R.id.widget_item_3, line3)
                        setViewVisibility(R.id.widget_item_3, if (line3.isNotEmpty()) View.VISIBLE else View.GONE)
                        setOnClickPendingIntent(R.id.widget_upcoming_root, pendingIntent)
                    }
                    manager.updateAppWidget(id, views)
                }
            } finally {
                onComplete()
            }
        }
    }
}
