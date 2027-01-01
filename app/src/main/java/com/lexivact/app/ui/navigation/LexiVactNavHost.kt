package com.lexivact.app.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lexivact.app.AppContainer
import com.lexivact.app.ui.home.HomeDashboardScreen
import com.lexivact.app.ui.onboarding.OnboardingAndDiagnosticScreen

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
    const val MOCK_RUNNER = "mock_runner/{examId}"
    const val MOCK_SYNTHETIC_MINI = "mock_synthetic_mini"

    const val ARG_MODULE_ID = "moduleId"
    const val ARG_DIFFICULTY = "difficulty"
    const val ARG_PASSAGE_ID = "passageId"
    const val ARG_EXAM_ID = "examId"

    fun grammarLesson(moduleId: String): String =
        "grammar_lesson/${Uri.encode(moduleId)}"

    fun grammarDrill(moduleId: String, difficulty: String): String =
        "grammar_drill/${Uri.encode(moduleId)}/${Uri.encode(difficulty)}"

    fun readingStudio(passageId: String): String =
        "reading_studio/${Uri.encode(passageId)}"

    fun mockRunner(examId: String): String =
        "mock_runner/${Uri.encode(examId)}"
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
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in TopLevelRouteSet

    val latchedStartDestination = rememberSaveable {
        if (startAtHome) LexiVactRoutes.HOME else LexiVactRoutes.ONBOARDING
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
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
                    }
                )
            }

            // Task 11 replacement slot: GrammarRoadmapScreen
            composable(LexiVactRoutes.ROADMAP) {
                FeaturePlaceholderScreen(
                    title = "Lộ trình 12 tuần",
                    description = "Màn hình bản đồ 16 chuyên đề ngữ pháp và ma trận bẫy 6 cột sẽ được gắn vào đây (Task 11).",
                    badgeText = "Tab Lộ trình",
                    onBack = null
                )
            }

            // Task 13 replacement slot: MockHubScreen
            composable(LexiVactRoutes.MOCKS) {
                FeaturePlaceholderScreen(
                    title = "Thi thử V-ACT & THPTQG",
                    description = "Danh sách đề thi bấm giờ 30 câu / 40 câu và nút tạo Mini-Mock hỗn hợp sẽ được gắn vào đây (Task 13).",
                    badgeText = "Tab Thi thử",
                    onBack = null,
                    primaryActionLabel = "Thử tuyến Mini-Mock",
                    onPrimaryAction = {
                        navController.navigate(LexiVactRoutes.MOCK_SYNTHETIC_MINI)
                    }
                )
            }

            // Task 13 replacement slot: LibraryAndAiScreen
            composable(LexiVactRoutes.LIBRARY) {
                FeaturePlaceholderScreen(
                    title = "Kho từ & Gia sư AI",
                    description = "Tìm kiếm từ vựng, nhập CSV/JSON, sao lưu dữ liệu, cài đặt BYOK Gemini và ghi nhận bản quyền từ điển sẽ được gắn vào đây (Task 13).",
                    badgeText = "Tab Kho & AI",
                    onBack = null
                )
            }

            // Task 11 replacement slot: VocabTypingScreen
            composable(LexiVactRoutes.VOCAB_TYPING) {
                FeaturePlaceholderScreen(
                    title = "Từ vựng gõ sâu SRS",
                    description = "Màn hình Block 1 luyện gõ chính tả theo ngữ cảnh, diff ký tự và TTS offline sẽ được gắn vào đây (Task 11).",
                    badgeText = LexiVactRoutes.VOCAB_TYPING,
                    onBack = { navController.popBackStack() }
                )
            }

            // Task 11 replacement slot: GrammarLessonScreen
            composable(
                route = LexiVactRoutes.GRAMMAR_LESSON,
                arguments = listOf(navArgument(LexiVactRoutes.ARG_MODULE_ID) { type = NavType.StringType })
            ) { entry ->
                val moduleId = entry.arguments?.getString(LexiVactRoutes.ARG_MODULE_ID).orEmpty()
                FeaturePlaceholderScreen(
                    title = "Bài học ngữ pháp 5 phút",
                    description = "Chuyên đề đang mở: $moduleId. Tóm tắt trọng tâm và ma trận bẫy 6 cột sẽ được gắn vào đây (Task 11).",
                    badgeText = "moduleId = $moduleId",
                    onBack = { navController.popBackStack() },
                    primaryActionLabel = "Mở bộ luyện Starter",
                    onPrimaryAction = {
                        navController.navigate(LexiVactRoutes.grammarDrill(moduleId, "STARTER"))
                    }
                )
            }

            // Task 11 replacement slot: GrammarDrillScreen
            composable(
                route = LexiVactRoutes.GRAMMAR_DRILL,
                arguments = listOf(
                    navArgument(LexiVactRoutes.ARG_MODULE_ID) { type = NavType.StringType },
                    navArgument(LexiVactRoutes.ARG_DIFFICULTY) { type = NavType.StringType }
                )
            ) { entry ->
                val moduleId = entry.arguments?.getString(LexiVactRoutes.ARG_MODULE_ID).orEmpty()
                val difficulty = entry.arguments?.getString(LexiVactRoutes.ARG_DIFFICULTY).orEmpty()
                FeaturePlaceholderScreen(
                    title = "Luyện tập ngữ pháp",
                    description = "Bộ câu hỏi $difficulty cho chuyên đề $moduleId sẽ được gắn vào đây (Task 11).",
                    badgeText = "$moduleId • $difficulty",
                    onBack = { navController.popBackStack() }
                )
            }

            // Task 12 replacement slot: ReadingStudioScreen
            composable(
                route = LexiVactRoutes.READING_STUDIO,
                arguments = listOf(navArgument(LexiVactRoutes.ARG_PASSAGE_ID) { type = NavType.StringType })
            ) { entry ->
                val passageId = entry.arguments?.getString(LexiVactRoutes.ARG_PASSAGE_ID).orEmpty()
                FeaturePlaceholderScreen(
                    title = "Phòng đọc hiểu tương tác",
                    description = "Bài đọc $passageId với tra từ chạm offline, lưu vào SRS và tô sáng câu bằng chứng sẽ được gắn vào đây (Task 12).",
                    badgeText = "passageId = $passageId",
                    onBack = { navController.popBackStack() }
                )
            }

            // Task 12 replacement slot: ErrorNotebookScreen
            composable(LexiVactRoutes.ERROR_NOTEBOOK) {
                FeaturePlaceholderScreen(
                    title = "Sổ lỗi 1–3–7",
                    description = "Danh sách câu sai đến hạn và ôn lại ngắt quãng 1–3–7 ngày sẽ được gắn vào đây (Task 12).",
                    badgeText = LexiVactRoutes.ERROR_NOTEBOOK,
                    onBack = { navController.popBackStack() }
                )
            }

            // Task 13 replacement slot: MockRunnerScreen
            composable(
                route = LexiVactRoutes.MOCK_RUNNER,
                arguments = listOf(navArgument(LexiVactRoutes.ARG_EXAM_ID) { type = NavType.StringType })
            ) { entry ->
                val examId = entry.arguments?.getString(LexiVactRoutes.ARG_EXAM_ID).orEmpty()
                FeaturePlaceholderScreen(
                    title = "Phòng thi bấm giờ",
                    description = "Bài thi $examId sẽ được gắn vào đây (Task 13).",
                    badgeText = "examId = $examId",
                    onBack = { navController.popBackStack() }
                )
            }

            // Task 13 replacement slot: MockRunnerScreen (synthetic mini-mock)
            composable(LexiVactRoutes.MOCK_SYNTHETIC_MINI) {
                FeaturePlaceholderScreen(
                    title = "Mini-Mock hỗn hợp",
                    description = "Đề tổng hợp tự động ưu tiên câu chưa giải quyết trong Sổ lỗi sẽ được gắn vào đây (Task 13).",
                    badgeText = LexiVactRoutes.MOCK_SYNTHETIC_MINI,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeaturePlaceholderScreen(
    title: String,
    description: String,
    badgeText: String,
    onBack: (() -> Unit)?,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(text = title, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Quay lại"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Construction,
                        contentDescription = null,
                        modifier = Modifier.size(36.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (primaryActionLabel != null && onPrimaryAction != null) {
                        Button(
                            onClick = onPrimaryAction,
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .fillMaxWidth()
                        ) {
                            Text(primaryActionLabel)
                        }
                    }
                }
            }
        }
    }
}
