package com.werewolf.app.ui

import com.werewolf.engine.model.GameState

fun GameState.Phase.displayName(): String = when (this) {
    GameState.Phase.WOLF_NIGHT -> "🐺 狼人行动"
    GameState.Phase.GUARD_NIGHT -> "🛡️ 守卫行动"
    GameState.Phase.SEER_NIGHT -> "🔮 预言家查验"
    GameState.Phase.WITCH_NIGHT -> "🧪 女巫行动"
    GameState.Phase.DAYBREAK -> "☀️ 天亮"
    GameState.Phase.LAST_WORDS -> "💀 遗言"
    GameState.Phase.DAY_SPEECH -> "💬 自由发言"
    GameState.Phase.VOTING -> "🗳️ 投票"
    GameState.Phase.PK_SPEECH -> "⚔️ PK发言"
    GameState.Phase.PK_VOTING -> "⚔️ PK投票"
    GameState.Phase.GAME_OVER -> "🏆 游戏结束"
}
