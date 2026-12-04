package io.github.marshalljr.pulse

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Scaffold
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
import io.github.marshalljr.pulse.core.designsystem.BottomNavItem
import io.github.marshalljr.pulse.core.designsystem.PulseBottomNavigation
import io.github.marshalljr.pulse.core.designsystem.PulseTheme
import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.ThemeMode
import io.github.marshalljr.pulse.feature.detail.MetricDetailRoute
import io.github.marshalljr.pulse.feature.detail.MetricDetailViewModel
import io.github.marshalljr.pulse.feature.journal.JournalRoute
import io.github.marshalljr.pulse.feature.settings.SettingsRoute
import io.github.marshalljr.pulse.feature.signals.SignalsRoute
import io.github.marshalljr.pulse.feature.today.NightDetailRoute
import io.github.marshalljr.pulse.feature.today.NightDetailViewModel
import io.github.marshalljr.pulse.feature.today.TodayRoute
import io.github.marshalljr.pulse.feature.trends.TrendsRoute
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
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
    JOURNAL("journal", "Journal", Icons.AutoMirrored.Outlined.EventNote),
    SETTINGS("settings", "Réglages", Icons.Outlined.Settings),
}

private const val ROUTE_SIGNALS = "signals"
private const val ROUTE_DETAIL = "detail/{${MetricDetailViewModel.METRIC_ARG}}"
private const val ROUTE_NIGHT = "night/{${NightDetailViewModel.DATE_ARG}}"

@Composable
private fun PulseApp() {
    val navController: NavHostController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute: String? = backStack?.destination?.route
    val openMetric: (Metric) -> Unit = { metric -> navController.navigate("detail/${metric.name}") }
    val openNight: (LocalDate) -> Unit = { date -> navController.navigate("night/$date") }
    Scaffold(
        containerColor = PulseTheme.colors.background,
        bottomBar = {
            val selected: Int = Tab.entries.indexOfFirst { it.route == currentRoute }
            if (selected >= 0) {
                PulseBottomNavigation(
                    items = Tab.entries.map { BottomNavItem(it.label, it.icon) },
                    selectedIndex = selected,
                    onSelect = { index ->
                        navController.navigate(Tab.entries[index].route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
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
                    onOpenMetric = openMetric,
                    onOpenNight = openNight,
                    onOpenSignals = { navController.navigate(ROUTE_SIGNALS) },
                    onOpenSettings = {
                        navController.navigate(Tab.SETTINGS.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable(Tab.TRENDS.route) { TrendsRoute(onOpenMetric = openMetric) }
            composable(Tab.JOURNAL.route) { JournalRoute(onOpenDay = openNight) }
            composable(Tab.SETTINGS.route) { SettingsRoute() }
            composable(ROUTE_SIGNALS) { SignalsRoute(onBack = { navController.popBackStack() }) }
            composable(
                ROUTE_DETAIL,
                arguments = listOf(navArgument(MetricDetailViewModel.METRIC_ARG) { type = NavType.StringType }),
            ) {
                MetricDetailRoute(onBack = { navController.popBackStack() })
            }
            composable(
                ROUTE_NIGHT,
                arguments = listOf(navArgument(NightDetailViewModel.DATE_ARG) { type = NavType.StringType }),
            ) {
                NightDetailRoute(onBack = { navController.popBackStack() }, onOpenMetric = openMetric)
            }
        }
    }
}
