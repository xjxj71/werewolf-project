package com.werewolf.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.werewolf.app.service.MotionPrefs
import com.werewolf.app.ui.screens.BoardConfigScreen
import com.werewolf.app.ui.screens.GameConfigScreen
import com.werewolf.app.ui.screens.GameStatsScreen
import com.werewolf.app.ui.screens.HomeScreen
import com.werewolf.app.ui.screens.PersonaEditorScreen
import com.werewolf.app.ui.screens.ReplayScreen
import com.werewolf.app.ui.screens.RoleGuideScreen
import com.werewolf.app.ui.screens.RoleRevealScreen
import com.werewolf.app.ui.screens.SettingsScreen
import com.werewolf.app.ui.screens.SplashScreen
import com.werewolf.app.ui.screens.game.GameScreen
import com.werewolf.app.ui.theme.LocalReduceMotion
import com.werewolf.app.ui.theme.WerewolfTheme
import com.werewolf.ai.ApiConfig
import com.werewolf.engine.model.BoardConfig
import com.werewolf.engine.model.Role
import dagger.hilt.android.AndroidEntryPoint
import java.util.Collections
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var apiConfig: ApiConfig

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var isNightMode by remember { mutableStateOf(false) }
            var reduceMotion by remember { mutableStateOf(MotionPrefs.reduceMotion(applicationContext)) }
            var showAccessDialog by remember { mutableStateOf(false) }
            CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
            WerewolfTheme(isNightMode = isNightMode) {
                val navController = rememberNavController()
                NavHost(navController, startDestination = "splash") {

                    composable("splash") {
                        SplashScreen(
                            onFinished = {
                                navController.navigate("home") {
                                    popUpTo("splash") { inclusive = true }
                                }
                            }
                        )
                    }

                    composable("home") {
                        HomeScreen(
                            onStartGame = {
                                if (apiConfig.isReady) navController.navigate("game_config") else showAccessDialog = true
                            },
                            onSpectate = {
                                if (apiConfig.isReady) navController.navigate("spectator_config") else showAccessDialog = true
                            },
                            onRules = { navController.navigate("role_guide") },
                            onSettings = { navController.navigate("settings") },
                            onContinueGame = {
                                if (apiConfig.isReady) navController.navigate("game/continue") else showAccessDialog = true
                            },
                            onStats = { navController.navigate("game_stats") },
                            onPersonaEditor = { navController.navigate("persona_editor") }
                        )
                    }

                    composable("settings") {
                        SettingsScreen(
                            onBack = { navController.popBackStack() },
                            onReduceMotionChange = { reduceMotion = it }
                        )
                    }

                    composable("game_config") {
                        GameConfigScreen(
                            onBack = { navController.popBackStack() },
                            onNext = { boardSize, hasGuard, _ ->
                                navController.navigate("board_config/$boardSize/$hasGuard")
                            }
                        )
                    }

                    composable("board_config/{boardSize}/{hasGuard}") { backStack ->
                        val boardSize = backStack.arguments?.getString("boardSize")?.toIntOrNull() ?: 6
                        val hasGuard = backStack.arguments?.getString("hasGuard")?.toBoolean() ?: true
                        BoardConfigScreen(
                            boardSize = boardSize,
                            onBack = { navController.popBackStack() },
                            onConfirm = { seatIndex ->
                                navController.navigate("role_reveal/$boardSize/$hasGuard/$seatIndex")
                            }
                        )
                    }

                    composable("role_reveal/{boardSize}/{hasGuard}/{seatIndex}") { backStack ->
                        val boardSize = backStack.arguments?.getString("boardSize")?.toIntOrNull() ?: 6
                        val hasGuard = backStack.arguments?.getString("hasGuard")?.toBoolean() ?: true
                        val seatIndex = backStack.arguments?.getString("seatIndex")?.toIntOrNull() ?: 1

                        // 一次性分配角色（与 GameViewModel 使用相同逻辑）
                        val roleInfo = remember(boardSize, hasGuard, seatIndex) {
                            val config = when (boardSize) {
                                6 -> BoardConfig.create6Player()
                                9 -> BoardConfig.create9Player()
                                10 -> BoardConfig.create10Player()
                                12 -> BoardConfig.create12Player(hasGuard)
                                else -> BoardConfig.create6Player()
                            }
                            val roles = ArrayList(config.roles)
                            Collections.shuffle(roles)
                            val seatIdx = (seatIndex - 1).coerceIn(0, roles.size - 1)
                            roles[seatIdx]
                        }

                        RoleRevealScreen(
                            roleEmoji = roleInfo.emoji,
                            roleName = roleInfo.displayName,
                            roleCamp = if (roleInfo.camp == "wolf") "狼人阵营" else "好人阵营",
                            roleAbility = roleInfo.description,
                            onConfirm = {
                                navController.navigate("game/$boardSize/$hasGuard/$seatIndex/${roleInfo.name}") {
                                    popUpTo("home")
                                }
                            }
                        )
                    }

                    composable("game/{boardSize}/{hasGuard}/{seatIndex}/{humanRole}") { backStack ->
                        val boardSize = backStack.arguments?.getString("boardSize")?.toIntOrNull() ?: 6
                        val hasGuard = backStack.arguments?.getString("hasGuard")?.toBoolean() ?: true
                        val seatIndex = backStack.arguments?.getString("seatIndex")?.toIntOrNull() ?: 1
                        val humanRoleName = backStack.arguments?.getString("humanRole") ?: "VILLAGER"
                        GameScreen(
                            boardSize = boardSize,
                            hasGuard = hasGuard,
                            humanSeatIndex = seatIndex,
                            humanRoleName = humanRoleName,
                            onBackToMenu = {
                                navController.navigate("home") {
                                    popUpTo("home") { inclusive = true }
                                }
                            },
                            onPlayAgain = { size ->
                                navController.navigate("game_config") {
                                    popUpTo("home")
                                }
                            }
                        )
                    }

                    // 继续游戏路由
                    composable("game/continue") {
                        GameScreen(
                            boardSize = 0,  // 无效值，GameScreen 会检测并调用 continueGame
                            hasGuard = true,
                            humanSeatIndex = 0,
                            humanRoleName = "",
                            isContinue = true,
                            onBackToMenu = {
                                navController.navigate("home") {
                                    popUpTo("home") { inclusive = true }
                                }
                            },
                            onPlayAgain = { size ->
                                navController.navigate("game_config") {
                                    popUpTo("home")
                                }
                            }
                        )
                    }

                    composable("spectator_config") {
                        GameConfigScreen(
                            onBack = { navController.popBackStack() },
                            isSpectator = true,
                            onNext = { boardSize, hasGuard, perspective ->
                                navController.navigate("spectator/$boardSize/$hasGuard/$perspective") {
                                    popUpTo("home")
                                }
                            }
                        )
                    }

                    composable("spectator/{boardSize}/{hasGuard}/{perspective}") { backStack ->
                        val boardSize = backStack.arguments?.getString("boardSize")?.toIntOrNull() ?: 6
                        val hasGuard = backStack.arguments?.getString("hasGuard")?.toBoolean() ?: true
                        val perspective = backStack.arguments?.getString("perspective") ?: "civilian"
                        GameScreen(
                            boardSize = boardSize,
                            hasGuard = hasGuard,
                            humanSeatIndex = 0,
                            spectatorPerspective = perspective,
                            onBackToMenu = {
                                navController.navigate("home") {
                                    popUpTo("home") { inclusive = true }
                                }
                            },
                            onPlayAgain = { size ->
                                navController.navigate("spectator_config") {
                                    popUpTo("home")
                                }
                            }
                        )
                    }

                    composable("role_guide") {
                        RoleGuideScreen(onBack = { navController.popBackStack() })
                    }

                    composable("persona_editor") {
                        PersonaEditorScreen(onBack = { navController.popBackStack() })
                    }

                    composable("game_stats") {
                        GameStatsScreen(
                            onBack = { navController.popBackStack() },
                            onReplay = { gameId ->
                                navController.navigate("replay/$gameId")
                            }
                        )
                    }

                    composable("replay/{gameId}") { backStack ->
                        val gameId = backStack.arguments?.getString("gameId")?.toLongOrNull() ?: 0L
                        ReplayScreen(
                            gameId = gameId,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                if (showAccessDialog) {
                    AlertDialog(
                        onDismissRequest = { showAccessDialog = false },
                        title = { Text("需要验证 AI 配置") },
                        text = {
                            Text(
                                if (apiConfig.isTtsConfigured && !apiConfig.isTtsReady) {
                                    "当前推理模型或语音配置尚未通过验证。请检查 LLM，并重新测试已配置的 TTS。"
                                } else {
                                    "请先在设置中填写推理模型配置，并通过当前配置的连接测试。"
                                }
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                showAccessDialog = false
                                navController.navigate("settings")
                            }) { Text("前往设置") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showAccessDialog = false }) { Text("取消") }
                        }
                    )
                }
            }
            }
        }
    }
}
