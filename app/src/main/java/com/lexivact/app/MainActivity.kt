package com.lexivact.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lexivact.app.service.ReminderScheduler
import com.lexivact.app.ui.navigation.LexiVactNavHost
import com.lexivact.app.ui.theme.LexiVactTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as LexiVactApp).container

        setContent {
            val scope = rememberCoroutineScope()
            var isSyncingSeeds by remember { mutableStateOf(true) }
            val profileFlow = remember(container.studyRepository) {
                container.studyRepository.observeProfile()
            }
            val profile by profileFlow.collectAsState(initial = null)

            LaunchedEffect(Unit) {
                try {
                    withContext(Dispatchers.IO) {
                        container.syncBundledSeedsIfNeeded()
                    }
                } catch (_: Exception) {
                    // Proceed cleanly even if bundled seeds are missing or malformed pre-Task 14.
                } finally {
                    isSyncingSeeds = false
                }
            }

            val darkMode = profile?.darkMode ?: false

            LaunchedEffect(darkMode) {
                val barStyle = if (darkMode) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            LexiVactTheme(darkTheme = darkMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    val readyProfile = profile
                    if (isSyncingSeeds || readyProfile == null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "LexiVACT",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Đang chuẩn bị học liệu offline...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        val initialStartAtHome by rememberSaveable {
                            mutableStateOf(readyProfile.onboardingCompleted)
                        }
                        LexiVactNavHost(
                            container = container,
                            startAtHome = initialStartAtHome,
                            onToggleDarkMode = { enabled ->
                                scope.launch {
                                    container.studyRepository.updateProfile { it.copy(darkMode = enabled) }
                                }
                            },
                            onOnboardingCompleted = { reminderEnabled, hour, minute ->
                                if (reminderEnabled) {
                                    ReminderScheduler.scheduleDaily(
                                        context = this@MainActivity,
                                        hour = hour,
                                        minute = minute
                                    )
                                } else {
                                    ReminderScheduler.cancel(this@MainActivity)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
