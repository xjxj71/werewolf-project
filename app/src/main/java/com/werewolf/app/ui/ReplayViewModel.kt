package com.werewolf.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.werewolf.data.db.GameDao
import com.werewolf.data.entity.GamePlayerEntity
import com.werewolf.data.entity.NightActionEntity
import com.werewolf.data.entity.SpeechRecordEntity
import com.werewolf.data.entity.VoteRecordEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 对局回放的 ViewModel 与数据结构。
 * 从旧 ReplayScreen.kt 抽出，供新 UI（screens/ReplayScreen.kt）共用。
 */
@HiltViewModel
class ReplayViewModel @Inject constructor(
    private val gameDao: GameDao
) : ViewModel() {

    private val _sessionInfo = MutableStateFlow<ReplaySessionInfo?>(null)
    val sessionInfo: StateFlow<ReplaySessionInfo?> = _sessionInfo

    private val _players = MutableStateFlow<List<GamePlayerEntity>>(emptyList())
    val players: StateFlow<List<GamePlayerEntity>> = _players

    private val _rounds = MutableStateFlow<List<RoundReplay>>(emptyList())
    val rounds: StateFlow<List<RoundReplay>> = _rounds

    fun loadReplay(gameId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val session = gameDao.getGame(gameId)
            val playerList = gameDao.getPlayers(gameId)
            val nights = gameDao.getNightActions(gameId)
            val speeches = gameDao.getSpeeches(gameId)
            val votes = gameDao.getVotes(gameId)

            _sessionInfo.value = session?.let {
                ReplaySessionInfo(
                    boardSize = (it.boardType ?: "6").toIntOrNull() ?: 6,
                    winner = when (it.winnerCamp) {
                        "wolf" -> "🐺 狼人胜利"
                        "good" -> "😇 好人胜利"
                        else -> "未结束"
                    },
                    rounds = it.roundsPlayed,
                    gameMode = it.gameMode ?: "human"
                )
            }
            _players.value = playerList

            val allRounds = (nights.map { it.roundNum } +
                speeches.map { it.roundNum } +
                votes.map { it.roundNum }).toSet().sorted()

            _rounds.value = allRounds.map { round ->
                RoundReplay(
                    round = round,
                    nightActions = nights.filter { it.roundNum == round },
                    speeches = speeches.filter { it.roundNum == round },
                    votes = votes.filter { it.roundNum == round }
                )
            }
        }
    }
}

data class ReplaySessionInfo(
    val boardSize: Int,
    val winner: String,
    val rounds: Int,
    val gameMode: String
)

data class RoundReplay(
    val round: Int,
    val nightActions: List<NightActionEntity>,
    val speeches: List<SpeechRecordEntity>,
    val votes: List<VoteRecordEntity>
)
