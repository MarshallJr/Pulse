package io.github.marshalljr.pulse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.activity.viewModels
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.marshalljr.pulse.core.datastore.SettingsStore
import io.github.marshalljr.pulse.core.designsystem.PulseTheme
import io.github.marshalljr.pulse.core.model.ThemeMode
import io.github.marshalljr.pulse.feature.detail.MetricDetailRoute
import io.github.marshalljr.pulse.feature.detail.MetricDetailViewModel
import io.github.marshalljr.pulse.feature.journal.JournalRoute
import io.github.marshalljr.pulse.feature.settings.SettingsRoute
import io.github.marshalljr.pulse.feature.signals.SignalsRoute
import io.github.marshalljr.pulse.feature.today.TodayRoute
import io.github.marshalljr.pulse.feature.trends.TrendsRoute
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(settingsStore: SettingsStore) : ViewModel() {
    val themeMode: StateFlow<ThemeMode> = settingsStore.settings
        .map { it.themeMode }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.DARK)
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val mode: ThemeMode by mainViewModel.themeMode.collectAsStateWithLifecycle()
            val dark: Boolean = when (mode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            PulseTheme(darkTheme = dark) {
                PulseApp()
            }
        }
    }
}

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    TODAY("today", "Aujourd'hui", Icons.Outlined.Home),
    TRENDS("trends", "Tendances", Icons.Outlined.Insights),
    JOURNAL("journal", "Journal", Icons.Outlined.Edit),
    SETTINGS("settings", "Réglages", Icons.Outlined.Settings),
}

private const val ROUTE_SIGNALS = "signals"
private const val ROUTE_DETAIL = "detail/{${MetricDetailViewModel.METRIC_ARG}}"

@Composable
private fun PulseApp() {
    val navController: NavHostController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute: String? = backStack?.destination?.route
    Scaffold(
        bottomBar = {
            if (Tab.entries.any { it.route == currentRoute }) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Tab.TODAY.route,
            modifier = Modifier.padding(padding),
        ) {
            composable(Tab.TODAY.route) {
                TodayRoute(
                    onOpenMetric = { metric -> navController.navigate("detail/${metric.name}") },
                    onOpenSignals = { navController.navigate(ROUTE_SIGNALS) },
                    onOpenSettings = { navController.navigate(Tab.SETTINGS.route) { launchSingleTop = true } },
                )
            }
            composable(Tab.TRENDS.route) { TrendsRoute() }
            composable(Tab.JOURNAL.route) { JournalRoute() }
            composable(Tab.SETTINGS.route) { SettingsRoute() }
            composable(ROUTE_SIGNALS) { SignalsRoute(onBack = { navController.popBackStack() }) }
            composable(
                ROUTE_DETAIL,
                arguments = listOf(navArgument(MetricDetailViewModel.METRIC_ARG) { type = NavType.StringType }),
            ) {
                MetricDetailRoute(onBack = { navController.popBackStack() })
            }
        }
    }
}
