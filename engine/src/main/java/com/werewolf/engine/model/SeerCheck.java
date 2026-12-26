package com.werewolf.engine.model;

/**
 * 预言家的一次查验记录
 */
public class SeerCheck {

    /** 查验发生的夜晚轮次 */
    private final int round;
    /** 被查验的玩家编号（1-based） */
    private final int targetIndex;
    /** 查验结果："wolf" 或 "good" */
    private final String camp;

    public SeerCheck(int round, int targetIndex, String camp) {
        this.round = round;
        this.targetIndex = targetIndex;
        this.camp = camp;
    }

    public int getRound() {
        return round;
    }

    public int getTargetIndex() {
        return targetIndex;
    }

    public String getCamp() {
        return camp;
    }
}
