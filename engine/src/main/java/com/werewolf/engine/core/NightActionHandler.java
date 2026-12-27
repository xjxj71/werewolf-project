package com.werewolf.engine.core;

import com.werewolf.engine.model.GameState;
import com.werewolf.engine.model.Player;
import com.werewolf.engine.model.Role;
import com.werewolf.engine.model.SeerCheck;

/**
 * 夜晚行动处理器
 * 处理各种夜晚行动的执行
 */
public class NightActionHandler {

    private final RuleEngine ruleEngine;

    public NightActionHandler(RuleEngine ruleEngine) {
        if (ruleEngine == null) {
            throw new IllegalArgumentException("RuleEngine 不能为空");
        }
        this.ruleEngine = ruleEngine;
    }

    /**
     * 处理狼人刀人
     *
     * @param state       游戏状态
     * @param targetIndex 目标玩家编号（1-based）
     */
    public void processWolfKill(GameState state, int targetIndex) {
        if (state == null) {
            throw new IllegalArgumentException("GameState 不能为空");
        }

        if (!hasAliveWolf(state)) {
            throw new IllegalStateException("没有存活狼人，无法刀人");
        }
        if (targetIndex <= 0) {
            state.setWolfKillTarget(null);
            return;
        }
        Player target = findPlayer(state, targetIndex);
        if (target == null) {
            throw new IllegalArgumentException("目标玩家不存在: " + targetIndex);
        }
        if (!target.isAlive()) {
            throw new IllegalArgumentException("目标玩家已死亡: " + targetIndex);
        }

        state.setWolfKillTarget(targetIndex);
    }

    /**
     * 处理守卫守护
     * targetIndex <= 0 表示空守（不守护任何人）
     *
     * @param state       游戏状态
     * @param targetIndex 目标玩家编号（1-based），<=0 表示空守
     */
    public void processGuardProtect(GameState state, int targetIndex) {
        if (state == null) {
            throw new IllegalArgumentException("GameState 不能为空");
        }

        if (!hasAliveRole(state, Role.GUARD)) {
            throw new IllegalStateException("守卫已死亡，无法守护");
        }
        if (targetIndex <= 0) {
            state.setGuardCurrentTarget(null);
            return;
        }

        if (!ruleEngine.canGuardProtect(state, targetIndex)) {
            throw new IllegalArgumentException("守卫不能连续两晚守护同一人: " + targetIndex);
        }

        Player target = findPlayer(state, targetIndex);
        if (target == null) {
            throw new IllegalArgumentException("目标玩家不存在: " + targetIndex);
        }
        if (!target.isAlive()) {
            throw new IllegalArgumentException("目标玩家已死亡: " + targetIndex);
        }

        state.setGuardCurrentTarget(targetIndex);
    }

    /**
     * 处理预言家查验
     *
     * @param state       游戏状态
     * @param targetIndex 目标玩家编号（1-based）
     * @return "wolf" 或 "good"
     */
    public String processSeerCheck(GameState state, int targetIndex) {
        if (state == null) {
            throw new IllegalArgumentException("GameState 不能为空");
        }

        if (!hasAliveRole(state, Role.SEER)) {
            throw new IllegalStateException("预言家已死亡，无法查验");
        }
        Player target = findPlayer(state, targetIndex);
        if (target == null) {
            throw new IllegalArgumentException("目标玩家不存在: " + targetIndex);
        }
        if (!target.isAlive()) {
            throw new IllegalArgumentException("目标玩家已死亡: " + targetIndex);
        }

        String camp = target.getCamp() != null ? target.getCamp() : "good";
        // 记录查验历史，供预言家夜间决策使用
        state.addSeerCheck(new SeerCheck(state.getCurrentRound(), targetIndex, camp));
        return camp;
    }

    /**
     * 处理女巫救人
     *
     * @param state       游戏状态
     * @param targetIndex 目标玩家编号（1-based）
     * @return 是否成功救人
     */
    public boolean processWitchSave(GameState state, int targetIndex) {
        if (state == null) {
            throw new IllegalArgumentException("GameState 不能为空");
        }

        int witchIdx = getAliveWitchIndex(state);
        if (witchIdx < 0) return false; // 女巫已死

        // 每晚只能用一瓶药：如果已经用了毒，就不能再用解药
        if (state.getWitchPoisonTarget() != null && state.getWitchPoisonTarget() > 0) {
            return false;
        }

        if (!ruleEngine.canWitchSave(state, witchIdx, targetIndex)) {
            return false;
        }

        state.setWitchSaveUsed(true);
        state.setWitchSaveTarget(targetIndex);
        return true;
    }

    /**
     * 处理女巫毒人
     *
     * @param state       游戏状态
     * @param targetIndex 目标玩家编号（1-based）
     */
    public void processWitchPoison(GameState state, int targetIndex) {
        if (state == null) {
            throw new IllegalArgumentException("GameState 不能为空");
        }

        if (getAliveWitchIndex(state) < 0) {
            throw new IllegalStateException("女巫已死亡，无法下毒");
        }
        if (state.getWitchSaveTarget() != null) {
            throw new IllegalStateException("女巫本晚已使用解药，不能再用毒药");
        }

        if (!ruleEngine.canWitchPoison(state, targetIndex)) {
            throw new IllegalStateException("女巫毒药已使用");
        }

        Player target = findPlayer(state, targetIndex);
        if (target == null) {
            throw new IllegalArgumentException("目标玩家不存在: " + targetIndex);
        }
        if (!target.isAlive()) {
            throw new IllegalArgumentException("目标玩家已死亡: " + targetIndex);
        }

        state.setWitchPoisonUsed(true);
        state.setWitchPoisonTarget(targetIndex);
    }

    /**
     * 处理猎人开枪
     *
     * @param state       游戏状态
     * @param hunterIndex 猎人玩家编号（1-based）
     * @param targetIndex 目标玩家编号（1-based）
     */
    public void processHunterShoot(GameState state, int hunterIndex, int targetIndex) {
        if (state == null) {
            throw new IllegalArgumentException("GameState 不能为空");
        }

        if (!ruleEngine.canHunterShoot(state, hunterIndex)) {
            throw new IllegalStateException("猎人无法开枪");
        }

        Player target = findPlayer(state, targetIndex);
        if (target == null) {
            throw new IllegalArgumentException("目标玩家不存在: " + targetIndex);
        }
        if (!target.isAlive()) {
            throw new IllegalArgumentException("目标玩家已死亡: " + targetIndex);
        }

        target.setAlive(false);
        target.setDiedRound(state.getCurrentRound());
        target.setDiedReason("shot");

        // 标记猎人已开枪，防止被连锁射杀时重复开火
        Player hunter = findPlayer(state, hunterIndex);
        if (hunter != null) hunter.setHunterShot(true);
    }

    /**
     * 处理白痴亮身份
     * 亮身份后白痴恢复存活但失去投票权
     *
     * @param state      游戏状态
     * @param idiotIndex 白痴玩家编号（1-based）
     */
    public void processIdiotReveal(GameState state, int idiotIndex) {
        if (state == null) {
            throw new IllegalArgumentException("GameState 不能为空");
        }

        if (!ruleEngine.canIdiotReveal(state, idiotIndex)) {
            throw new IllegalStateException("白痴无法亮身份");
        }

        Player idiot = findPlayer(state, idiotIndex);
        if (idiot == null) {
            throw new IllegalArgumentException("白痴玩家不存在: " + idiotIndex);
        }

        // 标记白痴已翻牌（失去投票权）
        idiot.setIdiotRevealed(true);

        // 恢复存活状态
        idiot.setAlive(true);
        idiot.setDiedRound(null);
        idiot.setDiedReason(null);
    }

    /**
     * 处理警徽流转
     *
     * @param state            游戏状态
     * @param deadPlayerIndex  死去的警长玩家编号（1-based）
     * @param action           "transfer" 转移警徽 或 "destroy" 撕毁警徽
     * @param targetIndex      转移目标玩家编号（1-based），撕毁时忽略
     */
    public void processPoliceBadge(GameState state, int deadPlayerIndex, String action, int targetIndex) {
        if (state == null) {
            throw new IllegalArgumentException("GameState 不能为空");
        }

        Player deadPlayer = findPlayer(state, deadPlayerIndex);
        if (deadPlayer == null) {
            throw new IllegalArgumentException("玩家不存在: " + deadPlayerIndex);
        }
        if (state.getBoardConfig() == null || state.getBoardConfig().getTotalPlayers() != 12) {
            throw new IllegalStateException("仅12人局支持警徽");
        }
        if (state.isPoliceBadgeDestroyed()) {
            throw new IllegalStateException("警徽已撕毁，不能再次操作");
        }
        if (deadPlayer.isAlive() || state.getPoliceChief() == null || state.getPoliceChief() != deadPlayerIndex) {
            throw new IllegalStateException("只有已死亡的现任警长可以处理警徽");
        }

        if ("transfer".equals(action)) {
            Player target = findPlayer(state, targetIndex);
            if (target == null) {
                throw new IllegalArgumentException("目标玩家不存在: " + targetIndex);
            }
            if (!target.isAlive()) {
                throw new IllegalArgumentException("目标玩家已死亡，无法转移警徽");
            }

            // 转移警徽
            deadPlayer.setPolice(false);
            deadPlayer.setHasPoliceBadge(false);
            target.setPolice(true);
            target.setHasPoliceBadge(true);
            state.setPoliceChief(targetIndex);
        } else if ("destroy".equals(action)) {
            // 撕毁警徽
            deadPlayer.setPolice(false);
            deadPlayer.setHasPoliceBadge(false);
            state.setPoliceChief(null);
            state.setPoliceBadgeDestroyed(true);
        } else {
            throw new IllegalArgumentException("无效的警徽操作: " + action + "，仅支持 transfer 或 destroy");
        }
    }

    // ========== 私有辅助方法 ==========

    private boolean hasAliveWolf(GameState state) {
        for (Player player : state.getPlayers()) {
            if (player.isAlive() && (player.getRole() == Role.WEREWOLF || player.getRole() == Role.WOLF_KING)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAliveRole(GameState state, Role role) {
        for (Player player : state.getPlayers()) {
            if (player.isAlive() && player.getRole() == role) return true;
        }
        return false;
    }

    private Player findPlayer(GameState state, int playerIndex) {
        for (Player p : state.getPlayers()) {
            if (p.getPlayerIndex() == playerIndex) {
                return p;
            }
        }
        return null;
    }

    private int getWitchIndex(GameState state) {
        for (Player p : state.getPlayers()) {
            if (p.getRole() == Role.WITCH) {
                return p.getPlayerIndex();
            }
        }
        return -1;
    }

    private int getAliveWitchIndex(GameState state) {
        for (Player p : state.getPlayers()) {
            if (p.getRole() == Role.WITCH && p.isAlive()) {
                return p.getPlayerIndex();
            }
        }
        return -1;
    }
}
