package com.werewolf.app.viewmodel

import com.werewolf.data.db.GameDao
import com.werewolf.data.entity.NightActionEntity
import com.werewolf.data.entity.SpeechRecordEntity
import com.werewolf.data.entity.VoteRecordEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GameRecorder @Inject constructor(
    private val gameDao: GameDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val jobs = mutableSetOf<Job>()

    @Volatile
    private var currentGameId: Long = -1

    fun startRecording(gameId: Long) { currentGameId = gameId }

    fun recordNightAction(round: Int, roleType: String, actorId: Int, targetId: Int?, actionType: String, result: String?) {
        val gid = currentGameId
        if (gid <= 0) return
        track {
            try {
                if (gameDao.countNightAction(gid, round, actorId, actionType) > 0) return@track
                gameDao.insertNightAction(NightActionEntity().apply {
                    gameId = gid
                    roundNum = round
                    this.actorId = actorId
                    this.actionType = actionType
                    this.targetId = targetId?.takeIf { it > 0 }
                    this.result = result
                    this.isValid = true
                    this.createdAt = System.currentTimeMillis()
                })
            } catch (_: Exception) {
            }
        }
    }

    fun recordSpeech(
        round: Int,
        speakerId: Int,
        content: String,
        personaId: String?,
        isAi: Boolean,
        phase: String = "day_discuss"
    ) {
        val gid = currentGameId
        if (gid <= 0) return
        track {
            try {
                if (gameDao.countSpeech(gid, round, phase, speakerId) > 0) return@track
                gameDao.insertSpeech(SpeechRecordEntity().apply {
                    gameId = gid
                    roundNum = round
                    this.phase = phase
                    this.speakerId = speakerId
                    this.content = content
                    this.isAi = isAi
                    this.personaId = personaId
                    this.createdAt = System.currentTimeMillis()
                })
            } catch (_: Exception) {
            }
        }
    }

    fun recordVote(
        round: Int,
        voterId: Int,
        targetId: Int?,
        isPoliceVote: Boolean = false,
        voteType: String = "normal"
    ) {
        val gid = currentGameId
        if (gid <= 0) return
        track {
            try {
                if (gameDao.countVote(gid, round, voteType, voterId) > 0) return@track
                gameDao.insertVote(VoteRecordEntity().apply {
                    gameId = gid
                    roundNum = round
                    this.voteType = voteType
                    this.voterId = voterId
                    this.targetId = targetId?.takeIf { it > 0 }
                    this.isPoliceVote = isPoliceVote
                    this.createdAt = System.currentTimeMillis()
                })
            } catch (_: Exception) {
            }
        }
    }

    suspend fun flush() {
        val pending = synchronized(jobs) { jobs.toList() }
        pending.joinAll()
    }

    fun stopRecording() { currentGameId = -1 }

    private fun track(block: suspend () -> Unit) {
        lateinit var job: Job
        job = scope.launch { block() }
        synchronized(jobs) { jobs.add(job) }
        job.invokeOnCompletion {
            synchronized(jobs) { jobs.remove(job) }
        }
    }
}
