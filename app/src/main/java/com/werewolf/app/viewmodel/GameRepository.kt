package com.werewolf.app.viewmodel

import com.werewolf.engine.model.Player
import com.werewolf.engine.model.Role
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 游戏结果记录
 */
data class GameResult(
    val id: Long,
    val date: String,
    val boardSize: Int,
    val playerRole: Role,
    val playerRoleName: String,
    val winner: String, // "wolf" or "good"
    val isWin: Boolean,
    val rounds: Int
)

/**
 * 游戏数据仓库
 * 内存存储游戏历史记录（后续可迁移到 Room）
 */
@Singleton
class GameRepository @Inject constructor() {

    private val records = mutableListOf<GameResult>()
    private var nextId = 1L

    fun saveGameResult(
        boardSize: Int,
        humanPlayer: Player,
        winner: String,
        rounds: Int
    ): GameResult {
        val isWin = (winner == humanPlayer.camp)
        val result = GameResult(
            id = nextId++,
            date = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA)
                .format(java.util.Date()),
            boardSize = boardSize,
            playerRole = humanPlayer.role,
            playerRoleName = "${humanPlayer.role.emoji} ${humanPlayer.role.displayName}",
            winner = if (winner == "wolf") "🐺 狼人" else "😇 好人",
            isWin = isWin,
            rounds = rounds
        )
        records.add(0, result) // 最新的在前
        return result
    }

    fun getAllResults(): List<GameResult> = records.toList()

    fun getTotalGames(): Int = records.size

    fun getTotalWins(): Int = records.count { it.isWin }

    fun getWinRate(): Int {
        if (records.isEmpty()) return 0
        return records.count { it.isWin } * 100 / records.size
    }

    fun getStatsByRole(): Map<String, Pair<Int, Int>> {
        return records.groupBy { it.playerRoleName }
            .mapValues { (_, games) ->
                Pair(games.size, games.count { it.isWin })
            }
    }

    fun clear() {
        records.clear()
        nextId = 1L
    }
}
