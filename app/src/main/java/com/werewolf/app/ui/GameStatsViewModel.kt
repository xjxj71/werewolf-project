package com.werewolf.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.werewolf.app.viewmodel.GameRepository
import com.werewolf.app.viewmodel.GameResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GameStatsViewModel @Inject constructor(
    private val repository: GameRepository
) : ViewModel() {

    private val _results = MutableStateFlow<List<GameResult>>(emptyList())
    val results: StateFlow<List<GameResult>> = _results

    private val _stats = MutableStateFlow(RoleStatsData())
    val stats: StateFlow<RoleStatsData> = _stats

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            _results.value = repository.getAllResults()
            _stats.value = RoleStatsData(
                totalGames = repository.getTotalGames(),
                winRate = repository.getWinRate(),
                byRole = repository.getStatsByRole()
            )
        }
    }
}

data class RoleStatsData(
    val totalGames: Int = 0,
    val winRate: Int = 0,
    val byRole: Map<String, Pair<Int, Int>> = emptyMap()
)
