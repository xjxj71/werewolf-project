package com.werewolf.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                val navController = rememberNavController()
                NavHost(navController, startDestination = "home") {
                    composable("home") { HomeScreen(navController) }
                    composable("settings") { SettingsScreen(navController) }
                    composable("game_config") { GameConfigScreen(navController) }
                    composable("game/{boardSize}/{hasGuard}") { backStack ->
                        val boardSize = backStack.arguments?.getString("boardSize")?.toIntOrNull() ?: 6
                        val hasGuard = backStack.arguments?.getString("hasGuard")?.toBoolean() ?: true
                        GameScreen(navController, boardSize = boardSize, hasGuard = hasGuard)
                    }
                    composable("spectator_config") { SpectatorConfigScreen(navController) }
                    composable("spectator/{boardSize}/{hasGuard}") { backStack ->
                        val boardSize = backStack.arguments?.getString("boardSize")?.toIntOrNull() ?: 6
                        val hasGuard = backStack.arguments?.getString("hasGuard")?.toBoolean() ?: true
                        SpectatorScreen(navController, boardSize = boardSize, hasGuard = hasGuard)
                    }
                    composable("role_guide") { RoleGuideScreen(navController) }
                    composable("persona_editor") { PersonaEditorScreen(navController) }
                    composable("game_stats") { GameStatsScreen(navController) }
                    composable("replay/{gameId}") { backStack ->
                        val gameId = backStack.arguments?.getString("gameId")?.toLongOrNull() ?: 0L
                        ReplayScreen(navController, gameId)
                    }
                }
            }
        }
    }
}
