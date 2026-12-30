package app.pauta.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.pauta.PautaApplication
import app.pauta.domain.model.ThemeMode
import app.pauta.domain.model.UserPreferences
import app.pauta.ui.calendar.CalendarRoute
import app.pauta.ui.calendar.CalendarViewModel
import app.pauta.ui.components.LocalPautaBottomBarPadding
import app.pauta.ui.components.PautaBottomBar
import app.pauta.ui.components.PautaTab
import app.pauta.ui.courses.AddCourseRoute
import app.pauta.ui.courses.AddCourseViewModel
import app.pauta.ui.courses.CourseDetailRoute
import app.pauta.ui.courses.CourseDetailViewModel
import app.pauta.ui.courses.CoursesRoute
import app.pauta.ui.courses.CoursesViewModel
import app.pauta.ui.history.HistoryRoute
import app.pauta.ui.history.HistoryViewModel
import app.pauta.ui.history.TermDetailRoute
import app.pauta.ui.home.HomeRoute
import app.pauta.ui.home.HomeViewModel
import app.pauta.ui.preferences.BackupRoute
import app.pauta.ui.preferences.PreferencesRoute
import app.pauta.ui.preferences.PreferencesViewModel
import app.pauta.ui.theme.PautaDimens
import app.pauta.ui.theme.PautaTheme

object PautaRoutes {
    const val HOME = "home"
    const val COURSES = "courses"
    const val CALENDAR = "calendar"
    const val HISTORY = "history"

    const val COURSE_NEW = "course/new"
    const val COURSE_DETAIL = "course/{courseId}"
    const val PREFERENCES = "preferences"
    const val BACKUP = "preferences/backup"
    const val TERM_DETAIL = "history/term/{termId}"

    fun courseDetail(courseId: Long) = "course/$courseId"
    fun termDetail(termId: Long) = "history/term/$termId"
}

@Composable
fun PautaApp() {
    val app = LocalContext.current.applicationContext as PautaApplication
    val prefsFlow = remember(app) { app.container.preferencesRepository.observePreferences() }
    val prefs by prefsFlow.collectAsStateWithLifecycle(initialValue = UserPreferences(themeMode = ThemeMode.SYSTEM))

    val nav = rememberNavController()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val selectedTab = PautaTab.entries.firstOrNull { it.route == currentRoute }

    var lastTab by remember { mutableStateOf(PautaTab.HOME) }
    if (selectedTab != null && selectedTab != lastTab) {
        lastTab = selectedTab
    }

    fun navigateToTab(tab: PautaTab) {
        if (tab == PautaTab.HOME) {
            if (!nav.popBackStack(PautaRoutes.HOME, inclusive = false)) {
                nav.navigate(PautaRoutes.HOME) {
                    popUpTo(0) { inclusive = true }
                    launchSingleTop = true
                }
            }
            return
        }
        nav.navigate(tab.route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val reservedBottomBarPadding = PautaDimens.NavBarHeight + PautaDimens.NavBarBottomMargin + PautaDimens.Space24

    CompositionLocalProvider(LocalPautaBottomBarPadding provides reservedBottomBarPadding) {
        PautaTheme(themeMode = prefs.themeMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PautaTheme.colors.surfaceBackground),
            ) {
                NavHost(
                    navController = nav,
                    startDestination = PautaRoutes.HOME,
                ) {
                    composable(PautaRoutes.HOME) {
                        val vm: HomeViewModel = viewModel(factory = AppViewModelProvider.Factory)
                        HomeRoute(
                            viewModel = vm,
                            onOpenCourse = { nav.navigate(PautaRoutes.courseDetail(it)) },
                            onAddCourse = { nav.navigate(PautaRoutes.COURSE_NEW) },
                            onOpenPreferences = { nav.navigate(PautaRoutes.PREFERENCES) },
                            onOpenBackup = { nav.navigate(PautaRoutes.BACKUP) },
                            onOpenCalendar = { navigateToTab(PautaTab.CALENDAR) },
                        )
                    }

                    composable(PautaRoutes.COURSES) {
                        val vm: CoursesViewModel = viewModel(factory = AppViewModelProvider.Factory)
                        CoursesRoute(
                            viewModel = vm,
                            onOpenCourse = { nav.navigate(PautaRoutes.courseDetail(it)) },
                            onAddCourse = { nav.navigate(PautaRoutes.COURSE_NEW) },
                        )
                    }

                    composable(PautaRoutes.CALENDAR) {
                        val vm: CalendarViewModel = viewModel(factory = AppViewModelProvider.Factory)
                        CalendarRoute(
                            viewModel = vm,
                            onOpenCourse = { nav.navigate(PautaRoutes.courseDetail(it)) },
                        )
                    }

                    composable(PautaRoutes.HISTORY) {
                        val vm: HistoryViewModel = viewModel(factory = AppViewModelProvider.Factory)
                        HistoryRoute(
                            viewModel = vm,
                            onOpenTerm = { nav.navigate(PautaRoutes.termDetail(it)) },
                        )
                    }

                    composable(PautaRoutes.COURSE_NEW) {
                        val vm: AddCourseViewModel = viewModel(factory = AppViewModelProvider.Factory)
                        AddCourseRoute(
                            viewModel = vm,
                            onBack = { nav.popBackStack() },
                            onCourseCreated = { courseId ->
                                nav.navigate(PautaRoutes.courseDetail(courseId)) {
                                    popUpTo(PautaRoutes.COURSE_NEW) { inclusive = true }
                                }
                            },
                        )
                    }

                    composable(
                        route = PautaRoutes.COURSE_DETAIL,
                        arguments = listOf(navArgument("courseId") { type = NavType.LongType }),
                    ) {
                        val vm: CourseDetailViewModel = viewModel(factory = AppViewModelProvider.Factory)
                        CourseDetailRoute(
                            viewModel = vm,
                            onBack = { nav.popBackStack() },
                        )
                    }

                    composable(PautaRoutes.PREFERENCES) {
                        val vm: PreferencesViewModel = viewModel(factory = AppViewModelProvider.Factory)
                        PreferencesRoute(
                            viewModel = vm,
                            onBack = { nav.popBackStack() },
                            onAddCourse = { nav.navigate(PautaRoutes.COURSE_NEW) },
                            onOpenBackup = { nav.navigate(PautaRoutes.BACKUP) },
                        )
                    }

                    composable(PautaRoutes.BACKUP) {
                        val vm: PreferencesViewModel = viewModel(factory = AppViewModelProvider.Factory)
                        BackupRoute(
                            viewModel = vm,
                            onBack = { nav.popBackStack() },
                        )
                    }

                    composable(
                        route = PautaRoutes.TERM_DETAIL,
                        arguments = listOf(navArgument("termId") { type = NavType.LongType }),
                    ) { entry ->
                        val termId = entry.arguments?.getLong("termId") ?: 0L
                        val vm: HistoryViewModel = viewModel(factory = AppViewModelProvider.Factory)
                        TermDetailRoute(
                            termId = termId,
                            viewModel = vm,
                            onBack = { nav.popBackStack() },
                        )
                    }
                }

                if (selectedTab != null) {
                    PautaBottomBar(
                        selectedTab = lastTab,
                        onSelectTab = ::navigateToTab,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }
}
