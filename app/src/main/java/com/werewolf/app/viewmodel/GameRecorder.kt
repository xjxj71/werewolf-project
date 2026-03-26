package com.werewolf.app.viewmodel

import com.werewolf.data.db.GameDao
import com.werewolf.data.entity.SpeechRecordEntity
import com.werewolf.data.entity.VoteRecordEntity
import com.werewolf.data.entity.NightActionEntity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 游戏事件记录器 — 写入 Room 用于回放
 */
@Singleton
class GameRecorder @Inject constructor(
    private val gameDao: GameDao
) {
    private var currentGameId: Long = -1

    fun startRecording(gameId: Long) { currentGameId = gameId }

    fun recordNightAction(round: Int, roleType: String, actorId: Int, targetId: Int?, actionType: String, result: String?) {
        if (currentGameId <= 0) return
        gameDao.insertNightAction(NightActionEntity().apply {
            gameId = currentGameId; roundNum = round
            this.actorId = actorId; this.actionType = actionType
            this.targetId = targetId; this.result = result
            this.isValid = true; this.createdAt = System.currentTimeMillis()
        })
    }

    fun recordSpeech(round: Int, speakerId: Int, content: String, personaId: String?, isAi: Boolean) {
        if (currentGameId <= 0) return
        gameDao.insertSpeech(SpeechRecordEntity().apply {
            gameId = currentGameId; roundNum = round; phase = "day_discuss"
            this.speakerId = speakerId; this.content = content
            this.isAi = isAi; this.personaId = personaId
            this.createdAt = System.currentTimeMillis()
        })
    }

    fun recordVote(round: Int, voterId: Int, targetId: Int?) {
        if (currentGameId <= 0) return
        gameDao.insertVote(VoteRecordEntity().apply {
            gameId = currentGameId; roundNum = round; voteType = "normal"
            this.voterId = voterId; this.targetId = targetId
            this.isPoliceVote = false; this.createdAt = System.currentTimeMillis()
        })
    }

    fun stopRecording() { currentGameId = -1 }
}
