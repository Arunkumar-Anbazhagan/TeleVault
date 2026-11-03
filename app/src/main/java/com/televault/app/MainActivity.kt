package com.televault.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.televault.core.common.BatteryOptimizationHelper
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.televault.app.navigation.BackupsDestination
import com.televault.app.navigation.BotsDestination
import com.televault.app.navigation.DashboardDestination
import com.televault.app.navigation.FoldersDestination
import com.televault.app.navigation.LibraryDestination
import com.televault.app.navigation.OnboardingDestination
import com.televault.app.navigation.ImportWizardDestination
import com.televault.app.navigation.QueueDestination
import com.televault.app.navigation.SettingsDestination
import com.televault.app.navigation.TopLevelDestination
import com.televault.app.ui.theme.TeleVaultTheme
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.ui.theme.BorderSubtle
import com.televault.core.ui.theme.CyanAccent
import com.televault.core.ui.theme.ObsidianSurface
import com.televault.core.ui.theme.OnDarkSecondary
import com.televault.core.ui.theme.VioletPrimary
import com.televault.feature.backups.BackupsScreen
import com.televault.feature.backups.wizard.ImportWizardScreen
import com.televault.feature.bots.BotsScreen
import com.televault.feature.dashboard.DashboardScreen
import com.televault.feature.folders.FoldersScreen
import com.televault.feature.library.LibraryScreen
import com.televault.feature.onboarding.OnboardingScreen
import com.televault.feature.queue.QueueScreen
import com.televault.feature.settings.SettingsScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferencesDataSource: TeleVaultPreferencesDataSource

    @Inject
    lateinit var mediaBackupCoordinator: com.televault.core.work.backup.MediaBackupCoordinator

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            TeleVaultTheme {
                TeleVaultApp(preferencesDataSource = preferencesDataSource)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                mediaBackupCoordinator.scanAndEnqueueNewMedia()
            } catch (e: Exception) {
                com.televault.core.common.util.StructuredLogger.e("MainActivity", "Failed to scan new media on resume: ${e.message}", e)
            }
        }
    }
}

@Composable
fun TeleVaultApp(preferencesDataSource: TeleVaultPreferencesDataSource) {
    val navController = rememberNavController()
    val prefs by preferencesDataSource.preferencesFlow.collectAsState(initial = preferencesDataSource.currentPreferences)
    val context = LocalContext.current

    var showBatteryDialog by rememberSaveable {
        mutableStateOf(!BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context))
    }

    if (showBatteryDialog) {
        AlertDialog(
            onDismissRequest = { showBatteryDialog = false },
            icon = { Icon(Icons.Default.BatteryChargingFull, contentDescription = null) },
            title = { Text("Disable Battery Optimization") },
            text = {
                Text("To ensure uninterrupted background uploads when your screen is locked, allow TeleVault to run unrestricted in the background.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBatteryDialog = false
                        try {
                            val intent = BatteryOptimizationHelper.createExemptionRequestIntent(context)
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            try {
                                val fallbackIntent = BatteryOptimizationHelper.createGenericBatterySettingsIntent()
                                context.startActivity(fallbackIntent)
                            } catch (_: Exception) {}
                        }
                    }
                ) {
                    Text("Allow Unrestricted")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatteryDialog = false }) {
                    Text("Later")
                }
            }
        )
    }

    val startDestination: Any = if (prefs.onboardingCompleted) {
        DashboardDestination
    } else {
        OnboardingDestination
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val isTopLevelRoute = TopLevelDestination.entries.any { destination ->
        currentRoute?.contains(destination.name, ignoreCase = true) == true
    } || currentRoute?.contains("DashboardDestination", ignoreCase = true) == true

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (isTopLevelRoute && currentRoute?.contains("OnboardingDestination") != true) {
                NavigationBar(
                    containerColor = ObsidianSurface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 8.dp,
                    modifier = Modifier.drawBehind {
                        drawLine(
                            color = BorderSubtle,
                            start = Offset(0f, 0f),
                            end = Offset(size.width, 0f),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                ) {
                    TopLevelDestination.entries.forEach { topLevel ->
                        val selected = currentRoute?.contains(topLevel.destination::class.simpleName ?: "", ignoreCase = true) == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(topLevel.destination) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(topLevel.icon, contentDescription = topLevel.title) },
                            label = {
                                Text(
                                    text = topLevel.title,
                                    maxLines = 1,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = CyanAccent,
                                selectedTextColor = CyanAccent,
                                indicatorColor = VioletPrimary.copy(alpha = 0.25f),
                                unselectedIconColor = OnDarkSecondary,
                                unselectedTextColor = OnDarkSecondary
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding),
            enterTransition = { fadeIn(animationSpec = tween(220)) },
            exitTransition = { fadeOut(animationSpec = tween(180)) },
            popEnterTransition = { fadeIn(animationSpec = tween(220)) },
            popExitTransition = { fadeOut(animationSpec = tween(180)) }
        ) {
            composable<OnboardingDestination> {
                OnboardingScreen(
                    onFinished = {
                        navController.navigate(DashboardDestination) {
                            popUpTo(OnboardingDestination) { inclusive = true }
                        }
                    }
                )
            }

            composable<DashboardDestination> {
                DashboardScreen(
                    onNavigateToQueue = { navController.navigate(QueueDestination) },
                    onNavigateToBots = { navController.navigate(BotsDestination) },
                    onNavigateToFolders = { navController.navigate(FoldersDestination) },
                    onNavigateToBackups = { navController.navigate(BackupsDestination) }
                )
            }

            composable<FoldersDestination>(
                enterTransition = {
                    slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(260)) + fadeIn(tween(200))
                },
                popExitTransition = {
                    slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(240)) + fadeOut(tween(180))
                }
            ) {
                FoldersScreen()
            }

            composable<BotsDestination>(
                enterTransition = {
                    slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(260)) + fadeIn(tween(200))
                },
                popExitTransition = {
                    slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(240)) + fadeOut(tween(180))
                }
            ) {
                BotsScreen()
            }

            composable<QueueDestination> {
                QueueScreen()
            }

            composable<LibraryDestination> {
                LibraryScreen()
            }

            composable<BackupsDestination>(
                enterTransition = {
                    slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(260)) + fadeIn(tween(200))
                },
                popExitTransition = {
                    slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(240)) + fadeOut(tween(180))
                }
            ) {
                BackupsScreen(
                    onNavigateToImportWizard = { navController.navigate(ImportWizardDestination) }
                )
            }

            composable<SettingsDestination> {
                SettingsScreen(
                    onNavigateToImportWizard = { navController.navigate(ImportWizardDestination) }
                )
            }

            composable<ImportWizardDestination>(
                enterTransition = {
                    slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(260)) + fadeIn(tween(200))
                },
                popExitTransition = {
                    slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(240)) + fadeOut(tween(180))
                }
            ) {
                ImportWizardScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            }
        }
    }
}
