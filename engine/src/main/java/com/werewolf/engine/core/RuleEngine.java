package com.werewolf.engine.core;

import com.werewolf.engine.model.GameState;
import com.werewolf.engine.model.Player;
import com.werewolf.engine.model.Role;
import com.werewolf.engine.model.VoteRecord;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 规则引擎
 * 负责游戏规则判定、胜负判定、技能合法性检查、夜晚结算
 */
public class RuleEngine {

    // ========== 胜负判定 ==========

    /**
     * 检查胜负
     *
     * @param state 游戏状态
     * @return "wolf" 狼人胜 / "good" 好人胜 / null 未结束
     */
    public String checkWinner(GameState state) {
        if (state == null) {
            throw new IllegalArgumentException("GameState 不能为空");
        }

        long aliveWolves = state.getAliveWolves().size();
        long aliveGods = state.getAliveGods().size();
        long aliveVillagers = state.getAliveVillagers().size();

        // 好人胜: 所有狼人出局
        if (aliveWolves == 0) {
            return "good";
        }

        // 狼人胜: 所有平民出局(屠民) 或 所有神职出局(屠神)
        if (aliveVillagers == 0 || aliveGods == 0) {
            return "wolf";
        }

        return null;
    }

    // ========== 技能合法性检查 ==========

    /**
     * 女巫救人检查
     * 条件: 解药未使用 且 (非12人首夜 或 不是自救)
     *
     * @param state       游戏状态
     * @param witchIndex  女巫玩家编号
     * @param targetIndex 目标玩家编号
     * @return 是否可以救人
     */
    public boolean canWitchSave(GameState state, int witchIndex, int targetIndex) {
        if (state == null) return false;

        // 解药已使用
        if (state.isWitchSaveUsed()) {
            return false;
        }

        // 12人局首夜不可自救
        if (state.isWitchSaveAvailableRound1()) {
            // 首夜且自救
            if (state.getCurrentRound() == 1 && witchIndex == targetIndex) {
                return false;
            }
        }

        return true;
    }

    /**
     * 女巫毒人检查
     * 条件: 毒药未使用
     *
     * @param state       游戏状态
     * @param targetIndex 目标玩家编号
     * @return 是否可以毒人
     */
    public boolean canWitchPoison(GameState state, int targetIndex) {
        if (state == null) return false;
        return !state.isWitchPoisonUsed();
    }

    /**
     * 守卫守护检查
     * 条件: 不能连续两晚守同一人
     *
     * @param state       游戏状态
     * @param targetIndex 目标玩家编号
     * @return 是否可以守护
     */
    public boolean canGuardProtect(GameState state, int targetIndex) {
        if (state == null) return false;

        Integer lastTarget = state.getGuardLastTarget();
        if (lastTarget != null && lastTarget == targetIndex) {
            return false;
        }
        return true;
    }

    /**
     * 猎人开枪检查
     * 条件: 被投票出局或被狼刀可以开枪，被毒杀不可以
     *
     * @param state       游戏状态
     * @param hunterIndex 猎人玩家编号
     * @return 是否可以开枪
     */
    public boolean canHunterShoot(GameState state, int hunterIndex) {
        if (state == null) return false;

        Player hunter = findPlayer(state, hunterIndex);
        if (hunter == null || hunter.isAlive()) {
            return false;
        }

        // 被毒杀不可开枪
        if ("poisoned".equals(hunter.getDiedReason())) {
            return false;
        }

        // 已经开过枪（被猎人射杀/被狼王带走后不会二次开火）
        if (hunter.isHunterShot()) {
            return false;
        }

        // 除毒杀外，被投票、被狼刀、被狼王带走、被猎人射杀都可以开枪
        return "voted".equals(hunter.getDiedReason())
                || "killed".equals(hunter.getDiedReason())
                || "alphaKilled".equals(hunter.getDiedReason())
                || "shot".equals(hunter.getDiedReason());
    }

    /**
     * 白痴亮身份检查
     * 条件: 被投票出局可以亮身份
     *
     * @param state      游戏状态
     * @param idiotIndex 白痴玩家编号
     * @return 是否可以亮身份
     */
    public boolean canIdiotReveal(GameState state, int idiotIndex) {
        if (state == null) return false;

        Player idiot = findPlayer(state, idiotIndex);
        if (idiot == null || idiot.isAlive()) {
            return false;
        }

        return "voted".equals(idiot.getDiedReason());
    }

    /**
     * 狼王带走一人检查
     * 条件: 狼王被投票出局或被猎人射杀（非毒杀）时可以带走一名玩家
     *
     * @param wolfKing 狼王玩家
     * @return 是否可以带走一人
     */
    public boolean canWolfKingTakeSomeone(Player wolfKing) {
        if (wolfKing == null) return false;
        if (wolfKing.getRole() != Role.WOLF_KING) return false;
        if (wolfKing.isAlive()) return false;
        if (wolfKing.isWolfKingTookSomeone()) return false;
        // 被毒杀不能带走人
        if ("poisoned".equals(wolfKing.getDiedReason())) return false;
        // 被投票出局、被猎人射杀、自爆 都可以带走人
        return true;
    }

    /**
     * 女巫每晚只能用一瓶药: 返回 false（永远不能同时用）
     */
    public boolean canWitchUseBothPotions(GameState state) {
        return false;
    }

    // ========== 夜晚结算 ==========

    /**
     * 夜晚结算结果
     */
    public static class NightResult {
        private final List<Player> deadPlayers;
        private final String deathDescription;

        public NightResult(List<Player> deadPlayers, String deathDescription) {
            this.deadPlayers = new ArrayList<>(deadPlayers);
            this.deathDescription = deathDescription;
        }

        public List<Player> getDeadPlayers() {
            return new ArrayList<>(deadPlayers);
        }

        public String getDeathDescription() {
            return deathDescription;
        }
    }

    /**
     * 夜晚结算
     * 结算顺序: 守卫守护 → 狼人刀人(检查守卫) → 女巫救人/毒人
     *
     * 标准规则:
     * - 守卫守中 + 女巫救同一个人 = 同守同救，该人死
     * - 守卫守中，女巫没救 = 守卫成功，人不死
     * - 守卫没守，女巫救了 = 女巫救人成功，人不死
     * - 空守/空刀: target 为 null 或 0 表示空
     *
     * @param state 游戏状态
     * @return 夜晚结算结果
     */
    public NightResult resolveNight(GameState state) {
        if (state == null) {
            throw new IllegalArgumentException("GameState 不能为空");
        }

        List<Player> deadPlayers = new ArrayList<>();
        StringBuilder desc = new StringBuilder();
        int round = state.getCurrentRound();

        Integer wolfTarget = state.getWolfKillTarget();
        Integer guardTarget = state.getGuardLastTarget();
        Integer witchSaveTarget = state.getWitchSaveTarget();
        Integer witchPoisonTarget = state.getWitchPoisonTarget();

        // 空刀: wolfTarget 为 null 或 <= 0
        boolean wolfDidNothing = (wolfTarget == null || wolfTarget <= 0);
        // 空守: guardTarget 本次为空（guardLastTarget 存的是上一轮，本轮要判断守卫是否行动了）
        // 注意: guardLastTarget 在 processGuardProtect 里设的，如果有值说明守卫守了人
        // 但要区分"守卫死了"和"守卫空守"
        boolean guardDidNothing = true;
        Player guard = null;
        for (Player p : state.getPlayers()) {
            if (p.getRole() == Role.GUARD && p.isAlive()) {
                guard = p;
                break;
            }
        }
        if (guard != null && guardTarget != null) {
            guardDidNothing = false;
        }

        // 1. 检查守卫守中狼刀目标
        boolean guardSaved = (!guardDidNothing && !wolfDidNothing
                && guardTarget != null && guardTarget.equals(wolfTarget));

        // 2. 检查女巫救人
        boolean witchSaved = (!wolfDidNothing
                && witchSaveTarget != null && witchSaveTarget.equals(wolfTarget));

        // 3. 处理狼刀
        if (!wolfDidNothing) {
            Player victim = findPlayer(state, wolfTarget);
            if (victim != null && victim.isAlive()) {
                // 同守同救 → 该人死亡（标准规则）
                if (guardSaved && witchSaved) {
                    victim.setAlive(false);
                    victim.setDiedRound(round);
                    victim.setDiedReason("killed");
                    deadPlayers.add(victim);
                } else if (guardSaved) {
                    // 守卫守中，女巫没救 → 平安夜
                    // no death
                } else if (witchSaved) {
                    // 女巫救人，守卫没守 → 平安夜
                    // no death
                } else {
                    // 没守没救 → 死亡
                    victim.setAlive(false);
                    victim.setDiedRound(round);
                    victim.setDiedReason("killed");
                    deadPlayers.add(victim);
                }
            }
        }

        // 4. 处理女巫毒人（与狼刀无关）
        if (witchPoisonTarget != null && witchPoisonTarget > 0) {
            Player poisoned = findPlayer(state, witchPoisonTarget);
            if (poisoned != null && poisoned.isAlive()) {
                poisoned.setAlive(false);
                poisoned.setDiedRound(round);
                poisoned.setDiedReason("poisoned");
                deadPlayers.add(poisoned);
            }
        }

        // 构建简洁描述：只显示死亡/平安，不暴露机制
        if (deadPlayers.isEmpty()) {
            desc.append("平安夜");
        } else {
            for (int i = 0; i < deadPlayers.size(); i++) {
                if (i > 0) desc.append("、");
                desc.append(deadPlayers.get(i).getPlayerIndex()).append("号 死亡");
            }
        }

        return new NightResult(deadPlayers, desc.toString());
    }

    // ========== 投票出局判定 ==========

    /**
     * 投票出局判定
     * 统计票数（警长 1.5 票），返回最高票玩家列表
     *
     * @param state  游戏状态
     * @param votes  投票记录列表
     * @return 最高票玩家列表（可能多人平票）
     */
    public List<Player> getVotedOut(GameState state, List<VoteRecord> votes) {
        if (state == null || votes == null || votes.isEmpty()) {
            return new ArrayList<>();
        }

        Map<Integer, Double> voteCount = new HashMap<>();

        for (VoteRecord vote : votes) {
            Integer targetIdx = vote.getTargetIndex();
            if (targetIdx == null) {
                // 弃权
                continue;
            }

            // 警长票 1.5 票
            double weight = vote.isPoliceVote() ? 1.5 : 1.0;
            voteCount.merge(targetIdx, weight, Double::sum);
        }

        if (voteCount.isEmpty()) {
            return new ArrayList<>();
        }

        // 找最高票
        double maxVotes = 0;
        for (double count : voteCount.values()) {
            if (count > maxVotes) {
                maxVotes = count;
            }
        }

        // 收集所有最高票玩家
        List<Player> topCandidates = new ArrayList<>();
        for (Map.Entry<Integer, Double> entry : voteCount.entrySet()) {
            if (entry.getValue() == maxVotes) {
                Player player = findPlayer(state, entry.getKey());
                if (player != null) {
                    topCandidates.add(player);
                }
            }
        }

        return topCandidates;
    }

    // ========== 私有辅助方法 ==========

    private Player findPlayer(GameState state, int playerIndex) {
        for (Player p : state.getPlayers()) {
            if (p.getPlayerIndex() == playerIndex) {
                return p;
            }
        }
        return null;
    }
}
