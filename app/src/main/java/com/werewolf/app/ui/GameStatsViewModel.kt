package com.werewolf.app.ui

import kotlinx.coroutines.Job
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

    private val _selectedMode = MutableStateFlow("human")
    val selectedMode: StateFlow<String> = _selectedMode

    private val _results = MutableStateFlow<List<GameResult>>(emptyList())
    val results: StateFlow<List<GameResult>> = _results

    private val _stats = MutableStateFlow(RoleStatsData())
    val stats: StateFlow<RoleStatsData> = _stats

    private val _humanTotal = MutableStateFlow(0)
    val humanTotal: StateFlow<Int> = _humanTotal

    private val _spectatorTotal = MutableStateFlow(0)
    val spectatorTotal: StateFlow<Int> = _spectatorTotal

    init {
        refresh()
    }

    fun selectMode(mode: String) {
        _selectedMode.value = mode
        refreshStats(mode)
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            _humanTotal.value = repository.getTotalByMode("human")
            _spectatorTotal.value = repository.getTotalByMode("spectator")
            refreshStats(_selectedMode.value)
        }
    }

    private var statsJob: Job? = null

    private fun refreshStats(mode: String) {
        statsJob?.cancel()
        statsJob = viewModelScope.launch(Dispatchers.IO) {
            val results = repository.getResultsByMode(mode)
            val statsData = RoleStatsData(
                totalGames = repository.getTotalByMode(mode),
                winRate = repository.getWinRateByMode(mode),
                byRole = repository.getStatsByRoleAndMode(mode)
            )
            // 确保仍在同一模式才更新（防止竞态）
            if (_selectedMode.value == mode) {
                _results.value = results
                _stats.value = statsData
            }
        }
    }
}

data class RoleStatsData(
    val totalGames: Int = 0,
    val winRate: Int = 0,
    val byRole: Map<String, Pair<Int, Int>> = emptyMap()
)
