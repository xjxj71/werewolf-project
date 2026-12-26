package com.werewolf.engine.model;

/**
 * 玩家模型
 */
public class Player {

    /** 玩家编号（1-based） */
    private int playerIndex;

    /** 是否为人类玩家 */
    private boolean isHuman;

    /** 分配的角色 */
    private Role role;

    /** 阵营 "wolf" / "good" */
    private String camp;

    /** AI人设ID，人类玩家为null */
    private String personaId;

    /** 是否存活 */
    private boolean isAlive;

    /** 死亡轮次，存活时为null */
    private Integer diedRound;

    /**
     * 死亡原因
     * 可选值: "killed"(狼杀) / "voted"(投票) / "poisoned"(毒杀) / "shot"(猎人开枪) / "exploded"(自爆)
     */
    private String diedReason;

    /** 是否为警长 */
    private boolean isPolice;

    /** 是否持有警徽 */
    private boolean hasPoliceBadge;

    /** 狼王是否已经带走一名玩家 */
    private boolean wolfKingTookSomeone = false;

    /** 白痴是否已经翻牌（翻牌后失去投票权） */
    private boolean idiotRevealed = false;
    /** 猎人是否已经开过枪 */
    private boolean hunterShot = false;

    public Player() {
        this.isAlive = true;
        this.isPolice = false;
        this.hasPoliceBadge = false;
        this.wolfKingTookSomeone = false;
        this.idiotRevealed = false;
    }

    public Player(int playerIndex, boolean isHuman, Role role, String personaId) {
        this.playerIndex = playerIndex;
        this.isHuman = isHuman;
        this.role = role;
        this.camp = role.getCamp();
        this.personaId = personaId;
        this.isAlive = true;
        this.isPolice = false;
        this.hasPoliceBadge = false;
        this.wolfKingTookSomeone = false;
        this.idiotRevealed = false;
    }

    // ========== Getters & Setters ==========

    public int getPlayerIndex() {
        return playerIndex;
    }

    public void setPlayerIndex(int playerIndex) {
        this.playerIndex = playerIndex;
    }

    public boolean isHuman() {
        return isHuman;
    }

    public void setHuman(boolean human) {
        isHuman = human;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public String getCamp() {
        return camp;
    }

    public void setCamp(String camp) {
        this.camp = camp;
    }

    public String getPersonaId() {
        return personaId;
    }

    public void setPersonaId(String personaId) {
        this.personaId = personaId;
    }

    public boolean isAlive() {
        return isAlive;
    }

    public void setAlive(boolean alive) {
        isAlive = alive;
    }

    public Integer getDiedRound() {
        return diedRound;
    }

    public void setDiedRound(Integer diedRound) {
        this.diedRound = diedRound;
    }

    public String getDiedReason() {
        return diedReason;
    }

    public void setDiedReason(String diedReason) {
        this.diedReason = diedReason;
    }

    public boolean isPolice() {
        return isPolice;
    }

    public void setPolice(boolean police) {
        isPolice = police;
    }

    public boolean isHasPoliceBadge() {
        return hasPoliceBadge;
    }

    public void setHasPoliceBadge(boolean hasPoliceBadge) {
        this.hasPoliceBadge = hasPoliceBadge;
    }

    public boolean isWolfKingTookSomeone() {
        return wolfKingTookSomeone;
    }

    public void setWolfKingTookSomeone(boolean wolfKingTookSomeone) {
        this.wolfKingTookSomeone = wolfKingTookSomeone;
    }

    public boolean isIdiotRevealed() {
        return idiotRevealed;
    }

    public void setIdiotRevealed(boolean idiotRevealed) {
        this.idiotRevealed = idiotRevealed;
    }

    /**
     * 判断该玩家是否可以投票
     * 白痴翻牌后失去投票权
     */
    public boolean canVote() {
        if (!isAlive) return false;
        if (idiotRevealed) return false;
        return true;
    }

    /** 猎人是否已经开过枪（防止被射杀/被带走后二次触发） */
    public boolean isHunterShot() {
        return hunterShot;
    }

    public void setHunterShot(boolean hunterShot) {
        this.hunterShot = hunterShot;
    }
}
