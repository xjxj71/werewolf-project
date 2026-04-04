package com.werewolf.engine.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 游戏状态
 */
public class GameState {

    /**
     * 游戏阶段枚举
     */
    public enum Phase {
        WOLF_NIGHT,     // 狼人行动
        GUARD_NIGHT,    // 守卫行动
        SEER_NIGHT,     // 预言家查验
        WITCH_NIGHT,    // 女巫行动
        DAYBREAK,       // 天亮
        LAST_WORDS,     // 遗言
        DAY_SPEECH,     // 白天发言
        VOTING,         // 投票
        PK_SPEECH,      // PK发言
        PK_VOTING,      // PK投票
        GAME_OVER       // 游戏结束
    }

    private BoardConfig boardConfig;
    private List<Player> players;
    private int currentRound;
    private Phase currentPhase;

    /** 警长（玩家编号，1-based），可为null */
    private Integer policeChief;

    /** 警徽是否已被撕毁 */
    private boolean policeBadgeDestroyed;

    /** 女巫本局是否已使用过解药 */
    private boolean witchSaveUsed;

    /** 女巫本局是否已使用过毒药 */
    private boolean witchPoisonUsed;

    /** 本轮狼人刀人目标（1-based），未刀人时为null */
    private Integer wolfKillTarget;

    /** 本轮女巫救人目标（1-based），未救人时为null */
    private Integer witchSaveTarget;

    /** 本轮女巫毒人目标（1-based），未毒人时为null */
    private Integer witchPoisonTarget;

    /**
     * 12人局首夜不可自救标记
     * true = 首夜女巫不能对自己使用解药
     */
    private boolean witchSaveAvailableRound1;

    /** 守卫上一轮守护的目标（玩家编号），首轮为null，用于防止连续守护 */
    private Integer guardLastTarget;

    /** 胜利阵营 "wolf" / "good"，游戏未结束时为null */
    private String winner;

    /** PK 候选人玩家编号列表（平票进入 PK 的玩家） */
    private List<Integer> pkCandidates;

    /** 本轮是否发生狼人自爆 */
    private boolean wolfExploded;

    /** 本轮自爆的狼人编号 */
    private Integer explodedWolfIndex;

    /** 游戏开始时间戳（毫秒） */
    private long startedAt;

    /** 游戏结束时间戳（毫秒） */
    private long finishedAt;

    public GameState() {
        this.currentRound = 0;
        this.currentPhase = Phase.WOLF_NIGHT;
        this.policeBadgeDestroyed = false;
        this.witchSaveUsed = false;
        this.witchPoisonUsed = false;
        this.witchSaveAvailableRound1 = false;
    }

    // ========== 查询方法 ==========

    /**
     * 获取存活玩家列表
     */
    public List<Player> getAlivePlayers() {
        return players.stream()
                .filter(Player::isAlive)
                .collect(Collectors.toList());
    }

    /**
     * 获取存活狼人列表
     */
    public List<Player> getAliveWolves() {
        return players.stream()
                .filter(p -> p.isAlive() && p.getRole() == Role.WEREWOLF)
                .collect(Collectors.toList());
    }

    /**
     * 获取存活神职列表
     */
    public List<Player> getAliveGods() {
        return players.stream()
                .filter(p -> p.isAlive() && p.getRole().isGod())
                .collect(Collectors.toList());
    }

    /**
     * 获取存活平民列表
     */
    public List<Player> getAliveVillagers() {
        return players.stream()
                .filter(p -> p.isAlive() && p.getRole() == Role.VILLAGER)
                .collect(Collectors.toList());
    }

    /**
     * 重置每轮夜晚的临时目标（每轮开始时调用）
     */
    public void resetNightTargets() {
        this.wolfKillTarget = null;
        this.witchSaveTarget = null;
        this.witchPoisonTarget = null;
    }

    /**
     * 判断游戏是否结束
     * 狼人全部死亡 → 好人胜利
     * 狼人数量 >= 好人数量 → 狼人胜利
     */
    public boolean isGameOver() {
        if (winner != null) return true;
        String result = checkGameOver();
        if (result != null) {
            this.winner = result;
            return true;
        }
        return false;
    }

    /**
     * 标准狼人杀屠边规则：
     * - 所有狼人死亡 → 好人胜利
     * - 所有平民死亡（屠民）或所有神职死亡（屠神）→ 狼人胜利
     * 与 RuleEngine.checkWinner() 逻辑一致
     */
    private String checkGameOver() {
        long aliveWolves = players.stream()
                .filter(p -> p.isAlive() && p.getRole() == Role.WEREWOLF)
                .count();
        long aliveGods = players.stream()
                .filter(p -> p.isAlive() && p.getRole().isGod())
                .count();
        long aliveVillagers = players.stream()
                .filter(p -> p.isAlive() && p.getRole() == Role.VILLAGER)
                .count();

        if (aliveWolves == 0) return "good";
        if (aliveVillagers == 0 || aliveGods == 0) return "wolf";
        return null;
    }

    // ========== Getters & Setters ==========

    public BoardConfig getBoardConfig() {
        return boardConfig;
    }

    public void setBoardConfig(BoardConfig boardConfig) {
        this.boardConfig = boardConfig;
    }

    public List<Player> getPlayers() {
        return Collections.unmodifiableList(players);
    }

    public void setPlayers(List<Player> players) {
        this.players = new ArrayList<>(players);
    }

    public int getCurrentRound() {
        return currentRound;
    }

    public void setCurrentRound(int currentRound) {
        this.currentRound = currentRound;
    }

    public Phase getCurrentPhase() {
        return currentPhase;
    }

    public void setCurrentPhase(Phase currentPhase) {
        this.currentPhase = currentPhase;
    }

    public Integer getPoliceChief() {
        return policeChief;
    }

    public void setPoliceChief(Integer policeChief) {
        this.policeChief = policeChief;
    }

    public boolean isPoliceBadgeDestroyed() {
        return policeBadgeDestroyed;
    }

    public void setPoliceBadgeDestroyed(boolean policeBadgeDestroyed) {
        this.policeBadgeDestroyed = policeBadgeDestroyed;
    }

    public boolean isWitchSaveUsed() {
        return witchSaveUsed;
    }

    public void setWitchSaveUsed(boolean witchSaveUsed) {
        this.witchSaveUsed = witchSaveUsed;
    }

    public boolean isWitchPoisonUsed() {
        return witchPoisonUsed;
    }

    public void setWitchPoisonUsed(boolean witchPoisonUsed) {
        this.witchPoisonUsed = witchPoisonUsed;
    }

    public boolean isWitchSaveAvailableRound1() {
        return witchSaveAvailableRound1;
    }

    public void setWitchSaveAvailableRound1(boolean witchSaveAvailableRound1) {
        this.witchSaveAvailableRound1 = witchSaveAvailableRound1;
    }

    public Integer getGuardLastTarget() {
        return guardLastTarget;
    }

    public void setGuardLastTarget(Integer guardLastTarget) {
        this.guardLastTarget = guardLastTarget;
    }

    public String getWinner() {
        return winner;
    }

    public void setWinner(String winner) {
        this.winner = winner;
    }

    public long getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(long startedAt) {
        this.startedAt = startedAt;
    }

    public long getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(long finishedAt) {
        this.finishedAt = finishedAt;
    }

    public Integer getWolfKillTarget() {
        return wolfKillTarget;
    }

    public void setWolfKillTarget(Integer wolfKillTarget) {
        this.wolfKillTarget = wolfKillTarget;
    }

    public Integer getWitchSaveTarget() {
        return witchSaveTarget;
    }

    public void setWitchSaveTarget(Integer witchSaveTarget) {
        this.witchSaveTarget = witchSaveTarget;
    }

    public Integer getWitchPoisonTarget() {
        return witchPoisonTarget;
    }

    public void setWitchPoisonTarget(Integer witchPoisonTarget) {
        this.witchPoisonTarget = witchPoisonTarget;
    }

    public List<Integer> getPkCandidates() {
        return pkCandidates;
    }

    public void setPkCandidates(List<Integer> pkCandidates) {
        this.pkCandidates = pkCandidates;
    }

    public boolean isWolfExploded() {
        return wolfExploded;
    }

    public void setWolfExploded(boolean wolfExploded) {
        this.wolfExploded = wolfExploded;
    }

    public Integer getExplodedWolfIndex() {
        return explodedWolfIndex;
    }

    public void setExplodedWolfIndex(Integer explodedWolfIndex) {
        this.explodedWolfIndex = explodedWolfIndex;
    }
}
