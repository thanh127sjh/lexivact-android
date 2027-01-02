package com.lexivact.app.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lexivact.app.AppContainer
import com.lexivact.app.service.PomodoroStatus
import com.lexivact.app.ui.analytics.AnalyticsScreen
import com.lexivact.app.ui.drill.CustomDrillMixerScreen
import com.lexivact.app.ui.errorlog.ErrorNotebookScreen
import com.lexivact.app.ui.grammar.GrammarMicroLessonScreen
import com.lexivact.app.ui.grammar.GrammarRoadmapScreen
import com.lexivact.app.ui.grammar.QuestionDrillScreen
import com.lexivact.app.ui.home.HomeDashboardScreen
import com.lexivact.app.ui.library.LibraryAndAiScreen
import com.lexivact.app.ui.mock.MockExamHubScreen
import com.lexivact.app.ui.mock.MockExamRunnerScreen
import com.lexivact.app.ui.onboarding.DiagnosticRetakeScreen
import com.lexivact.app.ui.onboarding.OnboardingAndDiagnosticScreen
import com.lexivact.app.ui.pomodoro.MiniPomodoroFloatingBar
import com.lexivact.app.ui.pomodoro.PomodoroBottomSheet
import com.lexivact.app.ui.reading.ReadingStudioScreen
import com.lexivact.app.ui.vocab.VocabTypingScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Canonical navigation routes shared across onboarding, bottom tabs, and modal study flows.
 */
object LexiVactRoutes {
    const val ONBOARDING = "onboarding"

    // Bottom navigation tabs
    const val HOME = "home"
    const val ROADMAP = "roadmap"
    const val MOCKS = "mocks"
    const val LIBRARY = "library"

    // Study & exam modal routes
    const val VOCAB_TYPING = "vocab_typing"
    const val GRAMMAR_LESSON = "grammar_lesson/{moduleId}"
    const val GRAMMAR_DRILL = "grammar_drill/{moduleId}/{difficulty}"
    const val READING_STUDIO = "reading_studio/{passageId}"
    const val ERROR_NOTEBOOK = "error_notebook"
    const val MOCK_RUNNER = "mock_runner/{examId}?duration={duration}"
    const val MOCK_SYNTHETIC_MINI = "mock_synthetic_mini"
    const val ANALYTICS = "analytics"
    const val DIAGNOSTIC_RETAKE = "diagnostic_retake"
    const val CUSTOM_DRILL_MIXER = "custom_drill_mixer"
    const val CUSTOM_DRILL_RUNNER = "custom_drill_runner/{typesCsv}/{count}/{filter}?seed={seed}"

    const val ARG_MODULE_ID = "moduleId"
    const val ARG_DIFFICULTY = "difficulty"
    const val ARG_PASSAGE_ID = "passageId"
    const val ARG_EXAM_ID = "examId"
    const val ARG_DURATION = "duration"
    const val ARG_TYPES_CSV = "typesCsv"
    const val ARG_COUNT = "count"
    const val ARG_FILTER = "filter"
    const val ARG_MIX_SEED = "seed"

    fun customDrillRunner(
        typesCsv: String,
        count: Int,
        filter: String,
        seed: Long = System.currentTimeMillis()
    ): String = "custom_drill_runner/${Uri.encode(typesCsv)}/$count/${Uri.encode(filter)}?seed=$seed"

    fun grammarLesson(moduleId: String): String =
        "grammar_lesson/${Uri.encode(moduleId)}"

    fun grammarDrill(moduleId: String, difficulty: String): String =
        "grammar_drill/${Uri.encode(moduleId)}/${Uri.encode(difficulty)}"

    fun readingStudio(passageId: String): String =
        "reading_studio/${Uri.encode(passageId)}"

    fun mockRunner(examId: String, durationMinutes: Int? = null): String {
        val encodedId = Uri.encode(examId)
        return if (durationMinutes != null && durationMinutes > 0) {
            "mock_runner/$encodedId?duration=$durationMinutes"
        } else {
            "mock_runner/$encodedId?duration=0"
        }
    }
}

private data class BottomNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopLevelTabs = listOf(
    BottomNavItem(
        route = LexiVactRoutes.HOME,
        label = "Hôm nay",
        selectedIcon = Icons.Filled.Today,
        unselectedIcon = Icons.Outlined.Today
    ),
    BottomNavItem(
        route = LexiVactRoutes.ROADMAP,
        label = "Lộ trình",
        selectedIcon = Icons.Filled.Map,
        unselectedIcon = Icons.Outlined.Map
    ),
    BottomNavItem(
        route = LexiVactRoutes.MOCKS,
        label = "Thi thử",
        selectedIcon = Icons.Filled.Timer,
        unselectedIcon = Icons.Outlined.Timer
    ),
    BottomNavItem(
        route = LexiVactRoutes.LIBRARY,
        label = "Kho & AI",
        selectedIcon = Icons.Filled.FolderOpen,
        unselectedIcon = Icons.Outlined.FolderOpen
    )
)

private val TopLevelRouteSet = TopLevelTabs.mapTo(HashSet()) { it.route }

@Composable
fun LexiVactNavHost(
    container: AppContainer,
    startAtHome: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    onOnboardingCompleted: (reminderEnabled: Boolean, reminderHour: Int, reminderMinute: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in TopLevelRouteSet

    val pomodoroState by container.pomodoroController.state.collectAsState()
    var showPomodoroSheet by rememberSaveable { mutableStateOf(false) }
    var requestedLibraryTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var requestedLibraryTabSeq by rememberSaveable { mutableIntStateOf(0) }

    val dashboardFlow = remember(container.studyRepository) {
        container.studyRepository.observeDashboard()
    }
    val dashboard by dashboardFlow.collectAsState(initial = null)

    LaunchedEffect(pomodoroState.status) {
        while (pomodoroState.status == PomodoroStatus.RUNNING) {
            delay(1000L)
            val earnedMinutes = container.pomodoroController.tick()
            if (earnedMinutes > 0) {
                container.studyRepository.recordStudyMinutes(earnedMinutes)
            }
        }
    }

    if (showPomodoroSheet) {
        PomodoroBottomSheet(
            controller = container.pomodoroController,
            todayStudyMinutes = dashboard?.checklist?.studyMinutes ?: 0,
            targetStudyMinutes = dashboard?.profile?.dailyStudyMinutesTarget ?: 90,
            onAwardMinutes = { earned ->
                scope.launch {
                    container.studyRepository.recordStudyMinutes(earned)
                }
            },
            onDismiss = { showPomodoroSheet = false }
        )
    }

    val latchedStartDestination = rememberSaveable {
        if (startAtHome) LexiVactRoutes.HOME else LexiVactRoutes.ONBOARDING
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            val showMiniBar = pomodoroState.status != PomodoroStatus.IDLE &&
                currentRoute != LexiVactRoutes.ONBOARDING
            if (showMiniBar || showBottomBar) {
                Column {
                    if (showMiniBar) {
                        MiniPomodoroFloatingBar(
                            state = pomodoroState,
                            onTogglePause = {
                                if (pomodoroState.status == PomodoroStatus.RUNNING) {
                                    container.pomodoroController.pause()
                                } else {
                                    container.pomodoroController.startOrResume()
                                }
                            },
                            onOpenSheet = { showPomodoroSheet = true }
                        )
                    }
                    if (showBottomBar) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ) {
                            TopLevelTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        if (!selected) {
                                            navController.navigate(tab.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = latchedStartDestination,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            composable(LexiVactRoutes.ONBOARDING) {
                OnboardingAndDiagnosticScreen(
                    container = container,
                    onFinished = { reminderEnabled, hour, minute ->
                        onOnboardingCompleted(reminderEnabled, hour, minute)
                        navController.navigate(LexiVactRoutes.HOME) {
                            popUpTo(LexiVactRoutes.ONBOARDING) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(LexiVactRoutes.HOME) {
                HomeDashboardScreen(
                    repository = container.studyRepository,
                    onToggleDarkMode = onToggleDarkMode,
                    onOpenVocabTyping = {
                        navController.navigate(LexiVactRoutes.VOCAB_TYPING)
                    },
                    onOpenRoadmap = {
                        navController.navigate(LexiVactRoutes.ROADMAP) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenGrammarLesson = { moduleId ->
                        navController.navigate(LexiVactRoutes.grammarLesson(moduleId))
                    },
                    onOpenReadingStudio = { passageId ->
                        navController.navigate(LexiVactRoutes.readingStudio(passageId))
                    },
                    onOpenErrorNotebook = {
                        navController.navigate(LexiVactRoutes.ERROR_NOTEBOOK)
                    },
                    onOpenMocks = {
                        navController.navigate(LexiVactRoutes.MOCKS) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenAnalytics = {
                        navController.navigate(LexiVactRoutes.ANALYTICS)
                    },
                    onOpenPomodoro = {
                        showPomodoroSheet = true
                    },
                    onOpenDiagnosticRetake = {
                        navController.navigate(LexiVactRoutes.DIAGNOSTIC_RETAKE)
                    },
                    onOpenCustomMixer = {
                        navController.navigate(LexiVactRoutes.CUSTOM_DRILL_MIXER)
                    },
                    onOpenBackupTab = {
                        requestedLibraryTabIndex = 1
                        requestedLibraryTabSeq += 1
                        navController.navigate(LexiVactRoutes.LIBRARY) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }

            composable(LexiVactRoutes.ROADMAP) {
                GrammarRoadmapScreen(
                    container = container,
                    onOpenGrammarLesson = { moduleId ->
                        navController.navigate(LexiVactRoutes.grammarLesson(moduleId))
                    },
                    onOpenThptDrill = { questionType ->
                        navController.navigate(LexiVactRoutes.grammarDrill(questionType, "ALL"))
                    },
                    onOpenReadingStudio = { passageId ->
                        navController.navigate(LexiVactRoutes.readingStudio(passageId))
                    },
                    onOpenDiagnosticRetake = {
                        navController.navigate(LexiVactRoutes.DIAGNOSTIC_RETAKE)
                    },
                    onOpenCustomMixer = {
                        navController.navigate(LexiVactRoutes.CUSTOM_DRILL_MIXER)
                    }
                )
            }

            composable(LexiVactRoutes.MOCKS) {
                MockExamHubScreen(
                    container = container,
                    onStartExam = { examId, durationMinutes ->
                        navController.navigate(LexiVactRoutes.mockRunner(examId, durationMinutes))
                    },
                    onStartSyntheticMini = {
                        navController.navigate(LexiVactRoutes.MOCK_SYNTHETIC_MINI)
                    }
                )
            }

            composable(LexiVactRoutes.LIBRARY) {
                LibraryAndAiScreen(
                    container = container,
                    onToggleDarkMode = onToggleDarkMode,
                    requestedTabIndex = requestedLibraryTabIndex,
                    requestedTabSeq = requestedLibraryTabSeq
                )
            }

            composable(LexiVactRoutes.VOCAB_TYPING) {
                VocabTypingScreen(
                    container = container,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = LexiVactRoutes.GRAMMAR_LESSON,
                arguments = listOf(navArgument(LexiVactRoutes.ARG_MODULE_ID) { type = NavType.StringType })
            ) { entry ->
                val moduleId = entry.arguments?.getString(LexiVactRoutes.ARG_MODULE_ID).orEmpty()
                GrammarMicroLessonScreen(
                    container = container,
                    moduleId = moduleId,
                    onBack = { navController.popBackStack() },
                    onStartDrill = { modId, diff ->
                        navController.navigate(LexiVactRoutes.grammarDrill(modId, diff))
                    }
                )
            }

            composable(
                route = LexiVactRoutes.GRAMMAR_DRILL,
                arguments = listOf(
                    navArgument(LexiVactRoutes.ARG_MODULE_ID) { type = NavType.StringType },
                    navArgument(LexiVactRoutes.ARG_DIFFICULTY) { type = NavType.StringType }
                )
            ) { entry ->
                val moduleId = entry.arguments?.getString(LexiVactRoutes.ARG_MODULE_ID).orEmpty()
                val difficulty = entry.arguments?.getString(LexiVactRoutes.ARG_DIFFICULTY).orEmpty()
                QuestionDrillScreen(
                    container = container,
                    moduleId = moduleId,
                    difficulty = difficulty,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = LexiVactRoutes.READING_STUDIO,
                arguments = listOf(navArgument(LexiVactRoutes.ARG_PASSAGE_ID) { type = NavType.StringType })
            ) { entry ->
                val passageId = entry.arguments?.getString(LexiVactRoutes.ARG_PASSAGE_ID).orEmpty()
                ReadingStudioScreen(
                    container = container,
                    passageId = passageId,
                    onBack = { navController.popBackStack() },
                    onOpenPassage = { nextPassageId ->
                        navController.navigate(LexiVactRoutes.readingStudio(nextPassageId)) {
                            popUpTo(LexiVactRoutes.READING_STUDIO) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(LexiVactRoutes.ERROR_NOTEBOOK) {
                ErrorNotebookScreen(
                    container = container,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = LexiVactRoutes.MOCK_RUNNER,
                arguments = listOf(
                    navArgument(LexiVactRoutes.ARG_EXAM_ID) { type = NavType.StringType },
                    navArgument(LexiVactRoutes.ARG_DURATION) {
                        type = NavType.IntType
                        defaultValue = 0
                    }
                )
            ) { entry ->
                val examId = entry.arguments?.getString(LexiVactRoutes.ARG_EXAM_ID).orEmpty()
                val rawDuration = entry.arguments?.getInt(LexiVactRoutes.ARG_DURATION) ?: 0
                MockExamRunnerScreen(
                    container = container,
                    examId = examId,
                    durationOverrideMinutes = rawDuration.takeIf { it > 0 },
                    syntheticMini = false,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(LexiVactRoutes.MOCK_SYNTHETIC_MINI) {
                MockExamRunnerScreen(
                    container = container,
                    examId = null,
                    durationOverrideMinutes = null,
                    syntheticMini = true,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(LexiVactRoutes.ANALYTICS) {
                AnalyticsScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onOpenErrorNotebook = {
                        navController.navigate(LexiVactRoutes.ERROR_NOTEBOOK)
                    },
                    onOpenDiagnosticRetake = {
                        navController.navigate(LexiVactRoutes.DIAGNOSTIC_RETAKE)
                    }
                )
            }

            composable(LexiVactRoutes.DIAGNOSTIC_RETAKE) {
                DiagnosticRetakeScreen(
                    container = container,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(LexiVactRoutes.CUSTOM_DRILL_MIXER) {
                CustomDrillMixerScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onStartMixedDrill = { typesCsv, count, filter ->
                        navController.navigate(
                            LexiVactRoutes.customDrillRunner(typesCsv, count, filter.name)
                        )
                    }
                )
            }

            composable(
                route = LexiVactRoutes.CUSTOM_DRILL_RUNNER,
                arguments = listOf(
                    navArgument(LexiVactRoutes.ARG_TYPES_CSV) { type = NavType.StringType },
                    navArgument(LexiVactRoutes.ARG_COUNT) { type = NavType.IntType },
                    navArgument(LexiVactRoutes.ARG_FILTER) { type = NavType.StringType },
                    navArgument(LexiVactRoutes.ARG_MIX_SEED) {
                        type = NavType.LongType
                        defaultValue = 0L
                    }
                )
            ) { entry ->
                val typesCsv = entry.arguments?.getString(LexiVactRoutes.ARG_TYPES_CSV).orEmpty()
                val count = entry.arguments?.getInt(LexiVactRoutes.ARG_COUNT) ?: 10
                val filter = entry.arguments?.getString(LexiVactRoutes.ARG_FILTER).orEmpty()
                val seed = entry.arguments?.getLong(LexiVactRoutes.ARG_MIX_SEED) ?: 0L
                QuestionDrillScreen(
                    container = container,
                    moduleId = "CUSTOM_MIX",
                    difficulty = "ALL",
                    onBack = { navController.popBackStack() },
                    customTypesCsv = typesCsv,
                    customCount = count,
                    customFilterName = filter,
                    customSeed = seed
                )
            }
        }
    }
}
