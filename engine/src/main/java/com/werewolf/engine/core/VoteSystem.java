package com.werewolf.engine.core;

import com.werewolf.engine.model.Player;
import com.werewolf.engine.model.VoteRecord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 投票系统
 * 负责投票统计、PK 判断
 */
public class VoteSystem {

    /** 警长投票权重 */
    public static final double POLICE_CHIEF_VOTE_WEIGHT = 1.5;

    /**
     * 投票结果
     */
    public static class VoteResult {
        private final Map<Player, Double> voteCount;
        private final List<Player> topCandidates;
        private final boolean tied;

        public VoteResult(Map<Player, Double> voteCount, List<Player> topCandidates, boolean tied) {
            this.voteCount = new HashMap<>(voteCount);
            this.topCandidates = new ArrayList<>(topCandidates);
            this.tied = tied;
        }

        public Map<Player, Double> getVoteCount() {
            return new HashMap<>(voteCount);
        }

        public List<Player> getTopCandidates() {
            return new ArrayList<>(topCandidates);
        }

        public boolean isTied() {
            return tied;
        }
    }

    /**
     * 统计投票结果
     *
     * @param votes        投票记录列表
     * @param policeChief  警长玩家（可为 null）
     * @param alivePlayers 存活玩家列表
     * @return 投票结果
     */
    public VoteResult tallyVotes(List<VoteRecord> votes, Player policeChief, List<Player> alivePlayers) {
        if (votes == null || votes.isEmpty()) {
            return new VoteResult(new HashMap<>(), new ArrayList<>(), false);
        }

        Map<Player, Double> voteCount = new HashMap<>();
        Map<Integer, Player> playerMap = buildPlayerMap(alivePlayers);

        for (VoteRecord vote : votes) {
            Integer targetIdx = vote.getTargetIndex();
            if (targetIdx == null) {
                // 弃权
                continue;
            }

            // 白痴翻牌后不能投票，跳过其投票
            Player voter = findVoterByIndex(alivePlayers, vote.getVoterIndex());
            if (voter != null && voter.isIdiotRevealed()) {
                continue;
            }

            Player target = playerMap.get(targetIdx);
            if (target == null) {
                continue;
            }

            // 警长票权值为 1.5
            double weight = (policeChief != null && policeChief.getPlayerIndex() == vote.getVoterIndex())
                    ? POLICE_CHIEF_VOTE_WEIGHT : 1.0;
            voteCount.merge(target, weight, Double::sum);
        }

        if (voteCount.isEmpty()) {
            return new VoteResult(voteCount, new ArrayList<>(), false);
        }

        // 找最高票
        double maxVotes = Collections.max(voteCount.values());

        // 收集所有最高票候选人
        List<Player> topCandidates = new ArrayList<>();
        for (Map.Entry<Player, Double> entry : voteCount.entrySet()) {
            if (entry.getValue() == maxVotes) {
                topCandidates.add(entry.getKey());
            }
        }

        boolean isTied = topCandidates.size() > 1;

        return new VoteResult(voteCount, topCandidates, isTied);
    }

    /**
     * 判断是否需要 PK
     *
     * @param result 投票结果
     * @return 是否需要 PK
     */
    public boolean needsPK(VoteResult result) {
        return result != null && result.isTied();
    }

    /**
     * PK 投票统计
     * PK 轮仍平票 → 无人出局
     *
     * @param pkVotes     PK 投票记录
     * @param pkCandidates PK 候选人列表
     * @param policeChief 警长玩家（可为 null）
     * @param alivePlayers 存活玩家列表（用于检查白痴翻牌）
     * @return PK 投票结果
     */
    public VoteResult tallyPKVotes(List<VoteRecord> pkVotes, List<Player> pkCandidates, Player policeChief, List<Player> alivePlayers) {
        if (pkVotes == null || pkVotes.isEmpty()) {
            return new VoteResult(new HashMap<>(), new ArrayList<>(), false);
        }

        Map<Player, Double> voteCount = new HashMap<>();
        Map<Integer, Player> candidateMap = buildPlayerMap(pkCandidates);

        for (VoteRecord vote : pkVotes) {
            Integer targetIdx = vote.getTargetIndex();
            if (targetIdx == null) {
                continue;
            }

            // 白痴翻牌后不能投票，跳过其投票
            Player voter = findVoterByIndex(alivePlayers, vote.getVoterIndex());
            if (voter != null && voter.isIdiotRevealed()) {
                continue;
            }

            // PK 投票只能投 PK 候选人
            Player target = candidateMap.get(targetIdx);
            if (target == null) {
                continue;
            }

            double weight = (policeChief != null && policeChief.getPlayerIndex() == vote.getVoterIndex())
                    ? POLICE_CHIEF_VOTE_WEIGHT : 1.0;
            voteCount.merge(target, weight, Double::sum);
        }

        if (voteCount.isEmpty()) {
            return new VoteResult(voteCount, new ArrayList<>(), false);
        }

        double maxVotes = Collections.max(voteCount.values());

        List<Player> topCandidates = new ArrayList<>();
        for (Map.Entry<Player, Double> entry : voteCount.entrySet()) {
            if (entry.getValue() == maxVotes) {
                topCandidates.add(entry.getKey());
            }
        }

        boolean isTied = topCandidates.size() > 1;

        // PK 轮平票 → 无人出局
        if (isTied) {
            return new VoteResult(voteCount, new ArrayList<>(), true);
        }

        return new VoteResult(voteCount, topCandidates, false);
    }

    // ========== 私有辅助方法 ==========

    private Map<Integer, Player> buildPlayerMap(List<Player> players) {
        Map<Integer, Player> map = new HashMap<>();
        if (players != null) {
            for (Player p : players) {
                map.put(p.getPlayerIndex(), p);
            }
        }
        return map;
    }

    private Player findVoterByIndex(List<Player> players, int voterIndex) {
        if (players == null) return null;
        for (Player p : players) {
            if (p.getPlayerIndex() == voterIndex) {
                return p;
            }
        }
        return null;
    }
}
