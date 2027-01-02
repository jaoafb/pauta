package app.pauta.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import app.pauta.PautaLaunchCommand
import app.pauta.domain.model.ThemeMode
import app.pauta.ui.widget.PautaWidgetActions
import app.pauta.domain.model.UserPreferences
import app.pauta.ui.calendar.CalendarRoute
import app.pauta.ui.calendar.CalendarViewModel
import app.pauta.ui.components.LocalPautaBottomBarPadding
import app.pauta.ui.components.LocalPautaHostInsets
import app.pauta.ui.components.PautaBottomBar
import app.pauta.ui.components.PautaHostInsets
import app.pauta.ui.components.PautaTab
import app.pauta.ui.courses.AddCourseRoute
import app.pauta.ui.courses.AddCourseViewModel
import app.pauta.ui.courses.CloseSemesterRoute
import app.pauta.ui.courses.CloseSemesterViewModel
import app.pauta.ui.courses.CourseDetailRoute
import app.pauta.ui.courses.CourseDetailViewModel
import app.pauta.ui.courses.CoursesRoute
import app.pauta.ui.courses.CoursesViewModel
import app.pauta.ui.history.HistoryRoute
import app.pauta.ui.history.HistoryViewModel
import app.pauta.ui.history.TermDetailRoute
import app.pauta.ui.home.HomeRoute
import app.pauta.ui.home.HomeViewModel
import app.pauta.ui.importer.ImportDocumentRoute
import app.pauta.ui.importer.ImportDocumentViewModel
import app.pauta.ui.motion.LocalPautaMotionPolicy
import app.pauta.ui.motion.PautaMotionTokens
import app.pauta.ui.motion.ProvidePautaMotionPolicy
import app.pauta.ui.motion.ProvidePautaOriginBounds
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
    const val CLOSE_SEMESTER = "courses/close-semester"
    const val PREFERENCES = "preferences"
    const val BACKUP = "preferences/backup"
    const val IMPORT_DOCUMENT = "preferences/import"
    const val TERM_DETAIL = "history/term/{termId}"

    fun courseDetail(courseId: Long) = "course/$courseId"
    fun termDetail(termId: Long) = "history/term/$termId"
}

private fun tabIndexOf(route: String?): Int? =
    PautaTab.entries.firstOrNull { it.route == route }?.ordinal

@Composable
fun PautaApp(
    launchCommands: StateFlow<PautaLaunchCommand?> = remember { MutableStateFlow(null) },
) {
    val app = LocalContext.current.applicationContext as PautaApplication
    val prefsFlow = remember(app) { app.container.preferencesRepository.observePreferences() }
    val prefs by prefsFlow.collectAsStateWithLifecycle(initialValue = UserPreferences(themeMode = ThemeMode.SYSTEM))

    val reservedBottomBarPadding = PautaDimens.NavBarHeight + PautaDimens.NavBarBottomMargin + PautaDimens.Space24

    ProvidePautaMotionPolicy {
        ProvidePautaOriginBounds {
            CompositionLocalProvider(LocalPautaBottomBarPadding provides reservedBottomBarPadding) {
                PautaTheme(themeMode = prefs.themeMode) {
                    PautaNavigationShell(launchCommands = launchCommands)
                }
            }
        }
    }
}

/**
 * Isola `currentBackStackEntryAsState()` abaixo de [PautaTheme] e dos providers de movimento
 * para que a troca de abas nunca recomponha a raiz inteira do aplicativo.
 */
@Composable
private fun PautaNavigationShell(
    launchCommands: StateFlow<PautaLaunchCommand?>,
) {
    val nav = rememberNavController()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val selectedTab = PautaTab.entries.firstOrNull { it.route == currentRoute }

    var lastTab by remember { mutableStateOf(PautaTab.HOME) }
    if (selectedTab != null && selectedTab != lastTab) {
        lastTab = selectedTab
    }

    val navigateToTab = remember(nav) {
        { tab: PautaTab ->
            val activeRoute = nav.currentBackStackEntry?.destination?.route
            if (tab.route != activeRoute) {
                if (tab == PautaTab.HOME) {
                    if (!nav.popBackStack(PautaRoutes.HOME, inclusive = false)) {
                        nav.navigate(PautaRoutes.HOME) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                } else {
                    nav.navigate(tab.route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }
        }
    }

    val pendingCommand by launchCommands.collectAsStateWithLifecycle()
    LaunchedEffect(pendingCommand?.seq) {
        val cmd = pendingCommand ?: return@LaunchedEffect
        when (cmd.action) {
            PautaWidgetActions.ACTION_OPEN_CALENDAR -> navigateToTab(PautaTab.CALENDAR)
            PautaWidgetActions.ACTION_NEW_COURSE -> nav.navigate(PautaRoutes.COURSE_NEW) { launchSingleTop = true }
            PautaWidgetActions.ACTION_IMPORT_PDF -> nav.navigate(PautaRoutes.IMPORT_DOCUMENT) { launchSingleTop = true }
            PautaWidgetActions.ACTION_OPEN_COURSE -> cmd.courseId?.let {
                nav.navigate(PautaRoutes.courseDetail(it)) { launchSingleTop = true }
            }
        }
    }

    val policy = LocalPautaMotionPolicy.current
    val density = LocalDensity.current
    val tabShiftPx = remember(density) { with(density) { PautaMotionTokens.TabSlideOffset.roundToPx() } }
    val tabDuration = policy.effectiveDuration(PautaMotionTokens.S02_TAB_SWITCH_MS)

    val hostInsets = PautaHostInsets(
        statusBarTopPx = WindowInsets.statusBars.getTop(density),
        navigationBarBottomPx = WindowInsets.navigationBars.getBottom(density),
    )

    // Memoriza specs de transição para evitar alocações repetidas em trocas rápidas.
    val tabFadeInSpec = remember(tabDuration) {
        tween<Float>(tabDuration, easing = PautaMotionTokens.EmphasizedDecelerate)
    }
    val tabFadeOutSpec = remember(tabDuration) {
        tween<Float>(tabDuration / 2, easing = PautaMotionTokens.EmphasizedDecelerate)
    }
    val screenFadeOutSpec = remember(tabDuration) {
        tween<Float>(tabDuration, easing = PautaMotionTokens.EmphasizedDecelerate)
    }
    val popFadeOutSpec = remember(tabDuration) {
        tween<Float>(tabDuration, easing = PautaMotionTokens.EmphasizedAccelerate)
    }
    val slideInSpec = remember(tabDuration) {
        tween<androidx.compose.ui.unit.IntOffset>(tabDuration, easing = PautaMotionTokens.EmphasizedDecelerate)
    }

    CompositionLocalProvider(LocalPautaHostInsets provides hostInsets) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PautaTheme.colors.surfaceBackground),
        ) {
            NavHost(
                navController = nav,
                startDestination = PautaRoutes.HOME,
                enterTransition = {
                    val fromTab = tabIndexOf(initialState.destination.route)
                    val toTab = tabIndexOf(targetState.destination.route)
                    if (policy.reduced) {
                        EnterTransition.None
                    } else if (fromTab != null && toTab != null && fromTab != toTab) {
                        val dir = if (toTab > fromTab) 1 else -1
                        slideInHorizontally(
                            animationSpec = slideInSpec,
                            initialOffsetX = { dir * tabShiftPx },
                        ) + fadeIn(animationSpec = tabFadeInSpec)
                    } else if (toTab == null &&
                        (targetState.destination.route == PautaRoutes.COURSE_DETAIL ||
                            targetState.destination.route == PautaRoutes.TERM_DETAIL)
                    ) {
                        EnterTransition.None
                    } else {
                        fadeIn(animationSpec = tabFadeInSpec)
                    }
                },
                exitTransition = {
                    val fromTab = tabIndexOf(initialState.destination.route)
                    val toTab = tabIndexOf(targetState.destination.route)
                    if (policy.reduced) {
                        ExitTransition.None
                    } else if (fromTab != null && toTab != null && fromTab != toTab) {
                        fadeOut(animationSpec = tabFadeOutSpec)
                    } else if (targetState.destination.route == PautaRoutes.COURSE_DETAIL ||
                        targetState.destination.route == PautaRoutes.TERM_DETAIL
                    ) {
                        ExitTransition.None
                    } else {
                        fadeOut(animationSpec = screenFadeOutSpec)
                    }
                },
                popEnterTransition = {
                    if (policy.reduced) {
                        EnterTransition.None
                    } else if (initialState.destination.route == PautaRoutes.COURSE_DETAIL ||
                        initialState.destination.route == PautaRoutes.TERM_DETAIL
                    ) {
                        EnterTransition.None
                    } else {
                        fadeIn(animationSpec = tabFadeInSpec)
                    }
                },
                popExitTransition = {
                    if (policy.reduced) {
                        ExitTransition.None
                    } else if (initialState.destination.route == PautaRoutes.COURSE_DETAIL ||
                        initialState.destination.route == PautaRoutes.TERM_DETAIL
                    ) {
                        ExitTransition.None
                    } else {
                        fadeOut(animationSpec = popFadeOutSpec)
                    }
                },
            ) {
                composable(PautaRoutes.HOME) {
                    val vm: HomeViewModel = viewModel(factory = AppViewModelProvider.Factory)
                    HomeRoute(
                        viewModel = vm,
                        onOpenCourse = { nav.navigate(PautaRoutes.courseDetail(it)) },
                        onAddCourse = { nav.navigate(PautaRoutes.COURSE_NEW) },
                        onOpenPreferences = { nav.navigate(PautaRoutes.PREFERENCES) },
                        onOpenBackup = { nav.navigate(PautaRoutes.BACKUP) },
                        onOpenImport = { nav.navigate(PautaRoutes.IMPORT_DOCUMENT) },
                        onCloseSemester = { nav.navigate(PautaRoutes.CLOSE_SEMESTER) },
                        onOpenCalendar = { navigateToTab(PautaTab.CALENDAR) },
                    )
                }

                composable(PautaRoutes.COURSES) {
                    val vm: CoursesViewModel = viewModel(factory = AppViewModelProvider.Factory)
                    CoursesRoute(
                        viewModel = vm,
                        onOpenCourse = { nav.navigate(PautaRoutes.courseDetail(it)) },
                        onAddCourse = { nav.navigate(PautaRoutes.COURSE_NEW) },
                        onCloseSemester = { nav.navigate(PautaRoutes.CLOSE_SEMESTER) },
                    )
                }

                composable(PautaRoutes.CLOSE_SEMESTER) {
                    val vm: CloseSemesterViewModel = viewModel(factory = AppViewModelProvider.Factory)
                    CloseSemesterRoute(
                        viewModel = vm,
                        onBack = { nav.popBackStack() },
                        onFinished = { nav.popBackStack() },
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
                ) { entry ->
                    val courseId = entry.arguments?.getLong("courseId") ?: 0L
                    val vm: CourseDetailViewModel = viewModel(factory = AppViewModelProvider.Factory)
                    CourseDetailRoute(
                        courseId = courseId,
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
                        onOpenImport = { nav.navigate(PautaRoutes.IMPORT_DOCUMENT) },
                        onCloseSemester = { nav.navigate(PautaRoutes.CLOSE_SEMESTER) },
                        onOpenBackup = { nav.navigate(PautaRoutes.BACKUP) },
                    )
                }

                composable(PautaRoutes.IMPORT_DOCUMENT) {
                    val vm: ImportDocumentViewModel = viewModel(factory = AppViewModelProvider.Factory)
                    ImportDocumentRoute(
                        viewModel = vm,
                        onBack = { nav.popBackStack() },
                        onAddCourseManually = {
                            nav.navigate(PautaRoutes.COURSE_NEW) {
                                popUpTo(PautaRoutes.IMPORT_DOCUMENT) { inclusive = true }
                            }
                        },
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
                    onSelectTab = navigateToTab,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}
