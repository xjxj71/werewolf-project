package com.werewolf.engine.model;

/**
 * 夜晚操作记录
 */
public class NightAction {

    /**
     * 夜晚行动类型
     */
    public enum ActionType {
        KILL,       // 狼人击杀
        GUARD,      // 守卫守护
        CHECK,      // 预言家查验
        SAVE,       // 女巫救人
        POISON,     // 女巫毒人
        SKIP        // 跳过（如女巫不使用药水）
    }

    private int roundNum;
    private int actorIndex;
    private ActionType actionType;

    /** 目标玩家编号（1-based），SKIP时为null */
    private Integer targetIndex;

    /** 操作结果描述 */
    private String result;

    /** 操作是否有效 */
    private boolean isValid;

    /** 操作无效的原因（有效时可为空） */
    private String reason;

    public NightAction() {
    }

    public NightAction(int roundNum, int actorIndex, ActionType actionType, Integer targetIndex) {
        this.roundNum = roundNum;
        this.actorIndex = actorIndex;
        this.actionType = actionType;
        this.targetIndex = targetIndex;
    }

    // ========== Getters & Setters ==========

    public int getRoundNum() {
        return roundNum;
    }

    public void setRoundNum(int roundNum) {
        this.roundNum = roundNum;
    }

    public int getActorIndex() {
        return actorIndex;
    }

    public void setActorIndex(int actorIndex) {
        this.actorIndex = actorIndex;
    }

    public ActionType getActionType() {
        return actionType;
    }

    public void setActionType(ActionType actionType) {
        this.actionType = actionType;
    }

    public Integer getTargetIndex() {
        return targetIndex;
    }

    public void setTargetIndex(Integer targetIndex) {
        this.targetIndex = targetIndex;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public boolean isValid() {
        return isValid;
    }

    public void setValid(boolean valid) {
        isValid = valid;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
