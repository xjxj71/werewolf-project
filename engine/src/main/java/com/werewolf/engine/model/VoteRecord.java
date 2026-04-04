package com.werewolf.engine.model;

/**
 * 投票记录
 */
public class VoteRecord {

    /**
     * 投票类型
     */
    public enum VoteType {
        NORMAL,             // 普通投票
        PK,                 // PK投票
        POLICE_ELECTION     // 警长竞选投票
    }

    private int roundNum;
    private VoteType voteType;
    private int voterIndex;

    /** 目标玩家编号（1-based），null表示弃权 */
    private Integer targetIndex;

    /** 是否为警长投票（警长票权值为1.5） */
    private boolean isPoliceVote;

    public VoteRecord() {
    }

    public VoteRecord(int roundNum, VoteType voteType, int voterIndex,
                      Integer targetIndex, boolean isPoliceVote) {
        this.roundNum = roundNum;
        this.voteType = voteType;
        this.voterIndex = voterIndex;
        this.targetIndex = targetIndex;
        this.isPoliceVote = isPoliceVote;
    }

    // ========== Getters & Setters ==========

    public int getRoundNum() {
        return roundNum;
    }

    public void setRoundNum(int roundNum) {
        this.roundNum = roundNum;
    }

    public VoteType getVoteType() {
        return voteType;
    }

    public void setVoteType(VoteType voteType) {
        this.voteType = voteType;
    }

    public int getVoterIndex() {
        return voterIndex;
    }

    public void setVoterIndex(int voterIndex) {
        this.voterIndex = voterIndex;
    }

    public Integer getTargetIndex() {
        return targetIndex;
    }

    public void setTargetIndex(Integer targetIndex) {
        this.targetIndex = targetIndex;
    }

    public boolean isPoliceVote() {
        return isPoliceVote;
    }

    public void setPoliceVote(boolean policeVote) {
        isPoliceVote = policeVote;
    }
}
