package com.werewolf.app.viewmodel

import com.werewolf.data.db.GameDao
import com.werewolf.data.entity.GameSessionEntity
import com.werewolf.engine.model.Player
import com.werewolf.engine.model.Role
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 游戏结果记录（UI 层用）
 */
data class GameResult(
    val id: Long,
    val date: String,
    val boardSize: Int,
    val playerRole: Role,
    val playerRoleName: String,
    val winner: String,
    val isWin: Boolean,
    val rounds: Int,
    val gameMode: String  // "human" / "spectator"
)

/**
 * 游戏数据仓库 — Room 持久化
 */
@Singleton
class GameRepository @Inject constructor(
    private val gameDao: GameDao
) {
    private val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA)

    /**
     * 保存对战结果到 Room
     */
    fun saveGameResult(
        boardSize: Int,
        humanPlayer: Player,
        winner: String,
        rounds: Int,
        gameMode: String = "human"
    ): Long {
        val entity = GameSessionEntity().apply {
            boardType = "$boardSize"
            humanPlayerId = humanPlayer.playerIndex
            humanRole = humanPlayer.role.name
            this.gameMode = gameMode
            status = "finished"
            winnerCamp = winner
            roundsPlayed = rounds
            createdAt = System.currentTimeMillis()
            finishedAt = System.currentTimeMillis()
        }
        return gameDao.insertGame(entity)
    }

    /**
     * 保存观战模式结果
     */
    fun saveSpectatorResult(
        boardSize: Int,
        winner: String,
        rounds: Int
    ): Long {
        val entity = GameSessionEntity().apply {
            boardType = "$boardSize"
            humanPlayerId = 0
            humanRole = "SPECTATOR"
            gameMode = "spectator"
            status = "finished"
            winnerCamp = winner
            roundsPlayed = rounds
            createdAt = System.currentTimeMillis()
            finishedAt = System.currentTimeMillis()
        }
        return gameDao.insertGame(entity)
    }

    /**
     * 获取所有对战记录
     */
    fun getAllResults(): List<GameResult> {
        return gameDao.getAllFinishedGames().map { it.toGameResult() }
    }

    fun getResultsByMode(mode: String): List<GameResult> {
        return gameDao.getFinishedGamesByMode(mode).map { it.toGameResult() }
    }

    // ========== 总体统计（兼容旧数据） ==========

    fun getTotalGames(): Int = gameDao.getTotalFinishedGames()

    fun getWinRate(): Int {
        val total = getTotalGames()
        if (total == 0) return 0
        val wins = gameDao.getWinCountByCamp("good") + gameDao.getWinCountByCamp("wolf")
        return wins * 100 / total
    }

    fun getStatsByRole(): Map<String, Pair<Int, Int>> {
        return gameDao.getStatsByRole().toRoleMap()
    }

    // ========== 按模式统计 ==========

    fun getTotalByMode(mode: String): Int = gameDao.getTotalByMode(mode)

    fun getWinRateByMode(mode: String): Int {
        val total = getTotalByMode(mode)
        if (total == 0) return 0
        val wins = gameDao.getWinCountByCampAndMode("good", mode) +
                   gameDao.getWinCountByCampAndMode("wolf", mode)
        return wins * 100 / total
    }

    fun getStatsByRoleAndMode(mode: String): Map<String, Pair<Int, Int>> {
        return gameDao.getStatsByRoleAndMode(mode).toRoleMap()
    }

    // ========== 内部 ==========

    private fun List<com.werewolf.data.db.GameDao.RoleStats>.toRoleMap(): Map<String, Pair<Int, Int>> {
        return associate { row ->
            val roleName = try {
                val role = Role.valueOf(row.humanRole)
                "${role.emoji} ${role.displayName}"
            } catch (e: Exception) {
                row.humanRole ?: "未知"
            }
            roleName to Pair(row.total, row.wins)
        }
    }

    private fun GameSessionEntity.toGameResult(): GameResult {
        val role = try { Role.valueOf(humanRole) } catch (e: Exception) { Role.VILLAGER }
        val isWin = if (gameMode == "spectator") {
            false // 观战模式无胜负概念
        } else {
            winnerCamp == role.camp
        }
        val winnerText = if (winnerCamp == "wolf") "🐺 狼人" else "😇 好人"
        return GameResult(
            id = id,
            date = dateFormat.format(java.util.Date(finishedAt ?: createdAt)),
            boardSize = (boardType ?: "6").toIntOrNull() ?: 6,
            playerRole = role,
            playerRoleName = if (gameMode == "spectator") "👁️ 观战" else "${role.emoji} ${role.displayName}",
            winner = winnerText,
            isWin = isWin,
            rounds = roundsPlayed,
            gameMode = gameMode ?: "human"
        )
    }
}
