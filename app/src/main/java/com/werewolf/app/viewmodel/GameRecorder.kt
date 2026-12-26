package com.werewolf.app.viewmodel

import com.werewolf.data.db.GameDao
import com.werewolf.data.entity.SpeechRecordEntity
import com.werewolf.data.entity.VoteRecordEntity
import com.werewolf.data.entity.NightActionEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 游戏事件记录器 — 写入 Room 用于回放
 * Room 的 DAO 是阻塞式，必须放到 IO 线程，否则在主线程调用会抛 IllegalStateException
 */
@Singleton
class GameRecorder @Inject constructor(
    private val gameDao: GameDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var currentGameId: Long = -1

    fun startRecording(gameId: Long) { currentGameId = gameId }

    fun recordNightAction(round: Int, roleType: String, actorId: Int, targetId: Int?, actionType: String, result: String?) {
        val gid = currentGameId
        if (gid <= 0) return
        scope.launch {
            try {
                gameDao.insertNightAction(NightActionEntity().apply {
                    gameId = gid; roundNum = round
                    this.actorId = actorId; this.actionType = actionType
                    this.targetId = targetId; this.result = result
                    this.isValid = true; this.createdAt = System.currentTimeMillis()
                })
            } catch (_: Exception) {
                // 录制失败不影响游戏进行
            }
        }
    }

    fun recordSpeech(round: Int, speakerId: Int, content: String, personaId: String?, isAi: Boolean) {
        val gid = currentGameId
        if (gid <= 0) return
        scope.launch {
            try {
                gameDao.insertSpeech(SpeechRecordEntity().apply {
                    gameId = gid; roundNum = round; phase = "day_discuss"
                    this.speakerId = speakerId; this.content = content
                    this.isAi = isAi; this.personaId = personaId
                    this.createdAt = System.currentTimeMillis()
                })
            } catch (_: Exception) {
            }
        }
    }

    fun recordVote(round: Int, voterId: Int, targetId: Int?, isPoliceVote: Boolean = false) {
        val gid = currentGameId
        if (gid <= 0) return
        scope.launch {
            try {
                gameDao.insertVote(VoteRecordEntity().apply {
                    gameId = gid; roundNum = round; voteType = "normal"
                    this.voterId = voterId; this.targetId = targetId
                    this.isPoliceVote = isPoliceVote; this.createdAt = System.currentTimeMillis()
                })
            } catch (_: Exception) {
            }
        }
    }

    fun stopRecording() { currentGameId = -1 }
}
