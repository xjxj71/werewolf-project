package com.werewolf.engine.model;

/**
 * 狼人杀角色枚举
 */
public enum Role {

    WEREWOLF("wolf", "狼人", "夜晚可以击杀一名玩家", "🐺"),
    WOLF_KING("wolf", "狼王", "死亡时可带走一名玩家；被毒杀或白天自爆时不可带人", "👑"),
    SEER("good", "预言家", "每晚可以查验一名玩家的身份（好人/狼人）", "🔮"),
    WITCH("good", "女巫", "拥有一瓶解药和一瓶毒药，各只能使用一次", "🧪"),
    HUNTER("good", "猎人", "死亡时可以开枪带走一名玩家（被毒杀除外）", "🔫"),
    GUARD("good", "守卫", "每晚可以守护一名玩家，使其免受狼人击杀", "🛡️"),
    IDIOT("good", "白痴", "被投票出局时可以亮明身份免死，但失去投票权", "🤡"),
    VILLAGER("good", "平民", "没有特殊技能，通过白天讨论投票找出狼人", "👤");

    private final String camp;
    private final String displayName;
    private final String description;
    private final String emoji;

    Role(String camp, String displayName, String description, String emoji) {
        this.camp = camp;
        this.displayName = displayName;
        this.description = description;
        this.emoji = emoji;
    }

    public String getCamp() {
        return camp;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    public String getEmoji() {
        return emoji;
    }

    /**
     * 判断是否为神职
     */
    public boolean isGod() {
        return this == SEER || this == WITCH || this == HUNTER
                || this == GUARD || this == IDIOT;
    }
}
