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
    val rounds: Int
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
        rounds: Int
    ): Long {
        val entity = GameSessionEntity().apply {
            boardType = "$boardSize"
            humanPlayerId = humanPlayer.playerIndex
            humanRole = humanPlayer.role.name  // e.g. "WEREWOLF", "SEER"
            status = "finished"
            winnerCamp = winner  // "wolf" or "good"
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

    fun getTotalGames(): Int = gameDao.getTotalFinishedGames()

    fun getTotalWins(humanCamp: String): Int = gameDao.getWinCountByCamp(humanCamp)

    fun getWinRate(): Int {
        val total = getTotalGames()
        if (total == 0) return 0
        // 胜率 = 作为好人赢 + 作为狼人赢 的总和 / 总局数
        val wins = gameDao.getWinCountByCamp("good") + gameDao.getWinCountByCamp("wolf")
        return wins * 100 / total
    }

    /**
     * 按角色统计
     */
    fun getStatsByRole(): Map<String, Pair<Int, Int>> {
        val rows = gameDao.getStatsByRole()
        return rows.associate { row ->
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
        val isWin = winnerCamp == role.camp
        val winnerText = if (winnerCamp == "wolf") "🐺 狼人" else "😇 好人"
        return GameResult(
            id = id,
            date = dateFormat.format(java.util.Date(finishedAt ?: createdAt)),
            boardSize = (boardType ?: "6").toIntOrNull() ?: 6,
            playerRole = role,
            playerRoleName = "${role.emoji} ${role.displayName}",
            winner = winnerText,
            isWin = isWin,
            rounds = roundsPlayed
        )
    }
}
