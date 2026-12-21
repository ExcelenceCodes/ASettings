package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.core.PermissionInspector
import com.example.ui.ASettingsViewModel
import com.example.ui.Routes
import com.example.ui.screens.*
import com.example.ui.theme.ASettingsTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ASettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val prefs by viewModel.userPrefs.collectAsStateWithLifecycle()
            ASettingsTheme(
                themeMode = prefs.themeMode,
                dynamicColor = prefs.dynamicColor
            ) {
                ASettingsApp(
                    viewModel = viewModel,
                    onboardingCompleted = prefs.onboardingCompleted
                )
            }
        }
    }
}

@Composable
fun ASettingsApp(
    viewModel: ASettingsViewModel,
    onboardingCompleted: Boolean
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.feedback.collect { fb ->
            snackbarHostState.currentSnackbarData?.dismiss()
            val actionLabel = if (fb.fallbackSettingsAction != null) "System Settings" else null
            val res = snackbarHostState.showSnackbar(
                message = fb.message,
                actionLabel = actionLabel,
                duration = if (actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (res == SnackbarResult.ActionPerformed && fb.fallbackSettingsAction != null) {
                PermissionInspector.openSystemAction(context, fb.fallbackSettingsAction)
            }
        }
    }

    val startDest = remember(onboardingCompleted) {
        if (onboardingCompleted) Routes.DASHBOARD else Routes.SETUP
    }

    NavHost(
        navController = navController,
        startDestination = startDest,
        enterTransition = {
            slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(240)
            ) + fadeIn(tween(180))
        },
        exitTransition = {
            fadeOut(tween(160))
        },
        popEnterTransition = {
            fadeIn(tween(180))
        },
        popExitTransition = {
            slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(220)
            ) + fadeOut(tween(160))
        }
    ) {
        composable(Routes.SETUP) {
            val isFirst = !onboardingCompleted
            WelcomeSetupScreen(
                viewModel = viewModel,
                isFirstRun = isFirst,
                onBack = if (navController.previousBackStackEntry != null) {
                    { navController.popBackStack() }
                } else null,
                onContinueToDashboard = {
                    navController.navigate(Routes.DASHBOARD) {
                        popUpTo(Routes.SETUP) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Routes.DASHBOARD) {
            DashboardScreen(
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onNavigate = { route ->
                    navController.navigate(route) { launchSingleTop = true }
                }
            )
        }

        composable(Routes.SEARCH) {
            SearchScreen(
                onBack = { navController.popBackStack() },
                onNavigate = { route ->
                    navController.navigate(route) {
                        popUpTo(Routes.DASHBOARD) { inclusive = false }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Routes.WIFI) {
            WifiScreen(
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.BLUETOOTH) {
            BluetoothScreen(
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.HOTSPOT) {
            HotspotScreen(
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.MOBILE_VPN) {
            MobileVpnScreen(
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.APPS) {
            AppsScreen(
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.PERMISSIONS) {
            PermissionsScreen(
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.SECURITY) {
            SecurityScreen(
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.DEVICE) {
            DeviceScreen(
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.QUICK_ACCESS) {
            QuickAccessScreen(
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
