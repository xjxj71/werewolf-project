package com.werewolf.engine.core;

import com.werewolf.engine.model.GameState;
import com.werewolf.engine.model.GameState.Phase;
import com.werewolf.engine.model.Player;
import com.werewolf.engine.model.Role;

import java.util.List;

/**
 * 游戏状态机
 * 管理游戏阶段流转
 *
 * 夜晚阶段顺序: GUARD_NIGHT(12人局) → WOLF_NIGHT → SEER_NIGHT → WITCH_NIGHT → DAYBREAK
 * 白天阶段顺序: DAYBREAK → LAST_WORDS(仅首夜有死者) → DAY_SPEECH → VOTING → (PK if tied) → next night
 * 如果投票平票: VOTING → PK_SPEECH → PK_VOTING → (still tied → next night)
 * 遗言规则: 仅首夜出局玩家、以及白天投票出局玩家有遗言（投票出局遗言由 enterVoteOutLastWords 进入，
 *          遗言结束后直接轮次+1进入下一夜）
 */
public class GameStateMachine {

    private GameState state;

    public GameStateMachine(GameState state) {
        if (state == null) {
            throw new IllegalArgumentException("GameState 不能为空");
        }
        this.state = state;
    }

    /**
     * 获取当前阶段
     */
    public Phase getCurrentPhase() {
        return state.getCurrentPhase();
    }

    /**
     * 推进到下一阶段
     *
     * @return 新的阶段
     */
    public Phase nextPhase() {
        Phase current = state.getCurrentPhase();
        if (current == Phase.GAME_OVER || (state.getWinner() != null && current == Phase.LAST_WORDS)) {
            state.setCurrentPhase(Phase.GAME_OVER);
            return Phase.GAME_OVER;
        }
        Phase next;

        switch (current) {
            case WOLF_NIGHT:
                next = Phase.SEER_NIGHT;
                break;
            case GUARD_NIGHT:
                next = Phase.WOLF_NIGHT;
                break;
            case SEER_NIGHT:
                next = Phase.WITCH_NIGHT;
                break;
            case WITCH_NIGHT:
                next = Phase.DAYBREAK;
                break;
            case DAYBREAK:
                // 只有首夜出局玩家有遗言；之后夜晚出局无遗言
                if (state.getCurrentRound() == 1 && hasDeadPlayers()) {
                    next = Phase.LAST_WORDS;
                } else {
                    next = Phase.DAY_SPEECH;
                }
                break;
            case LAST_WORDS:
                if (state.isLastWordsAfterVote()) {
                    // 白天投票出局遗言结束 → 清状态、轮次+1 进入下一夜
                    state.setLastWordsAfterVote(false);
                    state.setLastWordsPlayerIndex(null);
                    state.setPkCandidates(null);
                    state.setWolfExploded(false);
                    state.setExplodedWolfIndex(null);
                    state.setCurrentRound(state.getCurrentRound() + 1);
                    next = determineNightStartPhase();
                } else {
                    // 首夜死亡遗言结束 → 白天发言
                    next = Phase.DAY_SPEECH;
                }
                break;
            case DAY_SPEECH:
                if (state.isWolfExploded()) {
                    // 狼人自爆，跳过投票直接进入黑夜
                    state.setWolfExploded(false);
                    state.setExplodedWolfIndex(null);
                    state.setCurrentRound(state.getCurrentRound() + 1);
                    next = determineNightStartPhase();
                } else {
                    next = Phase.VOTING;
                }
                break;
            case VOTING:
                if (state.isPkTied()) {
                    next = Phase.PK_SPEECH;
                } else if (state.isWolfExploded()) {
                    // 狼人自爆，跳过后续直接进入黑夜
                    state.setWolfExploded(false);
                    state.setExplodedWolfIndex(null);
                    state.setCurrentRound(state.getCurrentRound() + 1);
                    next = determineNightStartPhase();
                } else {
                    // 投票结束，进入下一个夜晚
                    state.setCurrentRound(state.getCurrentRound() + 1);
                    next = determineNightStartPhase();
                }
                break;
            case PK_SPEECH:
                next = Phase.PK_VOTING;
                break;
            case PK_VOTING:
                if (state.isPkTied()) {
                    // PK 仍平票，无人出局，进入下一夜
                    state.setCurrentRound(state.getCurrentRound() + 1);
                    state.setPkTied(false);
                    next = determineNightStartPhase();
                } else {
                    // PK 有结果，进入下一夜
                    state.setCurrentRound(state.getCurrentRound() + 1);
                    next = determineNightStartPhase();
                }
                break;
            case GAME_OVER:
                next = Phase.GAME_OVER;
                break;
            default:
                next = Phase.GAME_OVER;
                break;
        }

        state.setCurrentPhase(next);
        return next;
    }

    /**
     * 判断当前阶段是否需要特定玩家操作
     *
     * @param playerIndex 玩家编号（1-based）
     * @return 是否需要该玩家操作
     */
    public boolean requiresHumanAction(int playerIndex) {
        Phase phase = state.getCurrentPhase();
        Player player = findPlayer(playerIndex);
        if (player == null) return false;

        switch (phase) {
            case GUARD_NIGHT:
                return player.isAlive() && player.getRole() == Role.GUARD;
            case WOLF_NIGHT:
                return player.isAlive() && (player.getRole() == Role.WEREWOLF || player.getRole() == Role.WOLF_KING);
            case SEER_NIGHT:
                return player.isAlive() && player.getRole() == Role.SEER;
            case WITCH_NIGHT:
                return player.isAlive() && player.getRole() == Role.WITCH;
            case LAST_WORDS:
                if (player.isAlive() || player.getDiedReason() == null) return false;
                if (state.isLastWordsAfterVote()) {
                    Integer idx = state.getLastWordsPlayerIndex();
                    return idx != null && idx == playerIndex;
                }
                return state.getCurrentRound() == 1;
            case DAY_SPEECH:
                return player.isAlive();
            case VOTING:
                return player.canVote();
            case PK_SPEECH:
                return player.isAlive() && isPKCandidate(playerIndex);
            case PK_VOTING:
                return player.canVote() && !isPKCandidate(playerIndex);
            default:
                return false;
        }
    }

    /**
     * 判断当前阶段是否应该跳过
     *
     * @return 是否跳过
     */
    public boolean shouldSkipCurrentPhase() {
        Phase phase = state.getCurrentPhase();
        List<Player> players = state.getPlayers();

        switch (phase) {
            case GUARD_NIGHT:
                // 没有守卫则跳过
                return !hasRoleInAlivePlayers(players, Role.GUARD);
            case SEER_NIGHT:
                // 没有预言家则跳过
                return !hasRoleInAlivePlayers(players, Role.SEER);
            case WITCH_NIGHT:
                // 没有女巫则跳过
                return !hasRoleInAlivePlayers(players, Role.WITCH);
            case LAST_WORDS:
                if (state.isLastWordsAfterVote()) {
                    Integer idx = state.getLastWordsPlayerIndex();
                    if (idx == null) return true;
                    for (Player p : players) {
                        if (p.getPlayerIndex() == idx) return p.isAlive();
                    }
                    return true;
                }
                // 非首夜或没有死者则跳过遗言
                return state.getCurrentRound() != 1 || !hasDeadPlayers();
            case PK_SPEECH:
                return !state.isPkTied();
            case PK_VOTING:
                return false;
            default:
                return false;
        }
    }

    /**
     * 跳过当前阶段（递归推进直到不可跳过的阶段）
     *
     * @return 最终到达的阶段
     */
    public Phase skipAndAdvance() {
        // 1. 跳过当前不需要执行的阶段（如没有守卫时跳过GUARD_NIGHT）
        while (shouldSkipCurrentPhase()) {
            nextPhase();
        }
        // 2. 推进到下一阶段（当前阶段已处理完毕）
        nextPhase();
        // 3. 如果推进后的阶段也需要跳过，继续跳过
        while (shouldSkipCurrentPhase()) {
            nextPhase();
        }
        return getCurrentPhase();
    }

    /**
     * 设置 PK 平票状态
     *
     * @param pkTied 是否平票
     */
    public void setPkTied(boolean pkTied) {
        state.setPkTied(pkTied);
    }

    /**
     * 白天投票出局后进入遗言阶段（仅该出局玩家发表遗言，结束后进入下一夜）
     *
     * @param playerIndex 投票出局的玩家编号（1-based）
     */
    public void enterVoteOutLastWords(int playerIndex) {
        state.setPkCandidates(null);
        state.setLastWordsAfterVote(true);
        state.setLastWordsPlayerIndex(playerIndex);
        state.setCurrentPhase(Phase.LAST_WORDS);
    }

    /**
     * 获取内部 GameState
     */
    public GameState getState() {
        return state;
    }

    // ========== 私有辅助方法 ==========

    /**
     * 确定夜晚起始阶段
     * 12人局有守卫时从 GUARD_NIGHT 开始，否则从 WOLF_NIGHT 开始
     */
    private Phase determineNightStartPhase() {
        List<Player> players = state.getPlayers();
        if (hasRoleInAlivePlayers(players, Role.GUARD)) {
            return Phase.GUARD_NIGHT;
        }
        return Phase.WOLF_NIGHT;
    }

    /**
     * 检查是否有玩家在本轮死亡（用于判断是否需要遗言）
     */
    private boolean hasDeadPlayers() {
        int currentRound = state.getCurrentRound();
        for (Player p : state.getPlayers()) {
            if (!p.isAlive() && p.getDiedRound() != null && p.getDiedRound() == currentRound) {
                return true;
            }
        }
        return false;
    }

    /**
     * 查找玩家
     */
    private Player findPlayer(int playerIndex) {
        for (Player p : state.getPlayers()) {
            if (p.getPlayerIndex() == playerIndex) {
                return p;
            }
        }
        return null;
    }

    /**
     * 检查存活玩家中是否有指定角色
     */
    private boolean hasRoleInAlivePlayers(List<Player> players, Role role) {
        for (Player p : players) {
            if (p.isAlive() && p.getRole() == role) {
                return true;
            }
        }
        return false;
    }

    /**
     * 检查玩家是否为 PK 候选人
     */
    private boolean isPKCandidate(int playerIndex) {
        List<Integer> candidates = state.getPkCandidates();
        return candidates != null && candidates.contains(playerIndex);
    }
}
