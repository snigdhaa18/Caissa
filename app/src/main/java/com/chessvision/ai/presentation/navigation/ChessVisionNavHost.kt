package com.chessvision.ai.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.chessvision.ai.AppContainer
import com.chessvision.ai.presentation.screens.analysis.ChessAnalysisScreen
import com.chessvision.ai.presentation.screens.analysis.ChessAnalysisViewModel
import com.chessvision.ai.presentation.screens.explanation.AiExplanationScreen
import com.chessvision.ai.presentation.screens.explanation.AiExplanationViewModel
import com.chessvision.ai.presentation.screens.history.GameHistoryScreen
import com.chessvision.ai.presentation.screens.history.GameHistoryViewModel
import com.chessvision.ai.presentation.screens.home.HomeScreen
import com.chessvision.ai.presentation.screens.home.HomeViewModel
import com.chessvision.ai.presentation.screens.onboarding.OnboardingScreen
import com.chessvision.ai.presentation.screens.recognition.BoardRecognitionScreen
import com.chessvision.ai.presentation.screens.recognition.BoardRecognitionViewModel
import com.chessvision.ai.presentation.screens.scanner.CameraScanScreen
import com.chessvision.ai.presentation.screens.scanner.CameraScanViewModel
import com.chessvision.ai.presentation.screens.settings.SettingsScreen
import com.chessvision.ai.presentation.screens.settings.SettingsViewModel
import com.chessvision.ai.presentation.screens.splash.SplashScreen
import com.chessvision.ai.presentation.screens.tutor.AiTutorScreen
import com.chessvision.ai.presentation.screens.tutor.AiTutorViewModel

@Composable
fun ChessVisionNavHost(container: AppContainer) {
    val navController = rememberNavController()
    val factory = remember(container) { ChessVisionViewModelFactory(container) }

    NavHost(
        navController = navController,
        startDestination = NavRoutes.SPLASH
    ) {
        composable(NavRoutes.SPLASH) {
            SplashScreen(
                settingsRepository = container.settingsRepository,
                onNavigateToOnboarding = {
                    navController.navigate(NavRoutes.ONBOARDING) {
                        popUpTo(NavRoutes.SPLASH) { inclusive = true }
                    }
                },
                onNavigateToHome = {
                    navController.navigate(NavRoutes.HOME) {
                        popUpTo(NavRoutes.SPLASH) { inclusive = true }
                    }
                }
            )
        }

        composable(NavRoutes.ONBOARDING) {
            OnboardingScreen(
                settingsRepository = container.settingsRepository,
                onFinished = {
                    navController.navigate(NavRoutes.HOME) {
                        popUpTo(NavRoutes.ONBOARDING) { inclusive = true }
                    }
                }
            )
        }

        composable(NavRoutes.HOME) {
            val vm: HomeViewModel = viewModel(factory = factory)
            HomeScreen(
                viewModel = vm,
                onStartCameraScan = { navController.navigate(NavRoutes.CAMERA_SCAN) },
                onNavigateToRecognition = { navController.navigate(NavRoutes.BOARD_RECOGNITION) },
                onNavigateToAnalysis = { navController.navigate(NavRoutes.CHESS_ANALYSIS) },
                onOpenTutor = { navController.navigate(NavRoutes.AI_TUTOR) },
                onOpenHistory = { navController.navigate(NavRoutes.GAME_HISTORY) },
                onOpenSettings = { navController.navigate(NavRoutes.SETTINGS) }
            )
        }

        composable(NavRoutes.CAMERA_SCAN) {
            val vm: CameraScanViewModel = viewModel(factory = factory)
            CameraScanScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onRecognitionReady = { navController.navigate(NavRoutes.BOARD_RECOGNITION) },
                onOpenFullAnalysis = { navController.navigate(NavRoutes.CHESS_ANALYSIS) }
            )
        }

        composable(NavRoutes.BOARD_RECOGNITION) {
            val vm: BoardRecognitionViewModel = viewModel(factory = factory)
            BoardRecognitionScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onAnalyzeWithStockfish = { navController.navigate(NavRoutes.CHESS_ANALYSIS) }
            )
        }

        composable(NavRoutes.CHESS_ANALYSIS) {
            val vm: ChessAnalysisViewModel = viewModel(factory = factory)
            ChessAnalysisScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenExplanation = { navController.navigate(NavRoutes.AI_EXPLANATION) },
                onOpenTutor = { navController.navigate(NavRoutes.AI_TUTOR) }
            )
        }

        composable(NavRoutes.AI_EXPLANATION) {
            val vm: AiExplanationViewModel = viewModel(factory = factory)
            AiExplanationScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenTutor = { navController.navigate(NavRoutes.AI_TUTOR) }
            )
        }

        composable(NavRoutes.AI_TUTOR) {
            val vm: AiTutorViewModel = viewModel(factory = factory)
            AiTutorScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenSettings = { navController.navigate(NavRoutes.SETTINGS) }
            )
        }

        composable(NavRoutes.GAME_HISTORY) {
            val vm: GameHistoryViewModel = viewModel(factory = factory)
            GameHistoryScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onReopenToAnalysis = { navController.navigate(NavRoutes.CHESS_ANALYSIS) },
                onReopenToTutor = { navController.navigate(NavRoutes.AI_TUTOR) }
            )
        }

        composable(NavRoutes.SETTINGS) {
            val vm: SettingsViewModel = viewModel(factory = factory)
            SettingsScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onReplayOnboarding = {
                    navController.navigate(NavRoutes.ONBOARDING) {
                        popUpTo(NavRoutes.HOME) { inclusive = true }
                    }
                }
            )
        }
    }
}
