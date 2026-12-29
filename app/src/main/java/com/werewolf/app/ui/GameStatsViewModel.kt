package com.werewolf.app.ui

import kotlinx.coroutines.Job
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.werewolf.app.viewmodel.GameRepository
import com.werewolf.app.viewmodel.GameResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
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

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    init {
        refresh()
    }

    fun selectMode(mode: String) {
        _selectedMode.value = mode
        // 切 Tab 立即清空上一 Tab 的旧数据并进入加载态，避免闪假空或展示旧列表
        _results.value = emptyList()
        _stats.value = RoleStatsData()
        refreshStats(mode)
    }

    fun refresh() {
        _isLoading.value = true
        _error.value = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _humanTotal.value = repository.getTotalByMode("human")
                _spectatorTotal.value = repository.getTotalByMode("spectator")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.message ?: "统计数据加载失败"
                _isLoading.value = false
                return@launch
            }
            refreshStats(_selectedMode.value)
        }
    }

    private var statsJob: Job? = null

    private fun refreshStats(mode: String) {
        statsJob?.cancel()
        _isLoading.value = true
        _error.value = null
        statsJob = viewModelScope.launch(Dispatchers.IO) {
            try {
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
                    _isLoading.value = false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_selectedMode.value == mode) {
                    _results.value = emptyList()
                    _error.value = e.message ?: "统计数据加载失败"
                    _isLoading.value = false
                }
            }
        }
    }
}

data class RoleStatsData(
    val totalGames: Int = 0,
    val winRate: Int = 0,
    val byRole: Map<String, Pair<Int, Int>> = emptyMap()
)
