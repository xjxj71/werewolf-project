package com.werewolf.engine.model;

/**
 * AI 人设
 */
public class AIPersona {

    private String id;
    private String name;
    private String emoji;
    private Personality personality;
    private String voiceId;

    public AIPersona() {
    }

    public AIPersona(String id, String name, String emoji, Personality personality, String voiceId) {
        this.id = id;
        this.name = name;
        this.emoji = emoji;
        this.personality = personality;
        this.voiceId = voiceId;
    }

    /**
     * AI性格特征
     */
    public static class Personality {
        /** 性格标签，如 "冷静理性"、"冲动热血" */
        private String trait;

        /** 说话风格，如 "毒舌"、"话痨"、"寡言" */
        private String speechStyle;

        /** 怀疑敏感度 0.0-1.0，越高越容易怀疑别人 */
        private float suspicionSensitivity;

        /** 虚张声势倾向 0.0-1.0，越高越喜欢唬人 */
        private float bluffTendency;

        /** 结盟积极性 0.0-1.0，越高越主动找盟友 */
        private float allianceEagerness;

        /** 情绪反应强度 0.0-1.0，越高越容易情绪化 */
        private float emotionalReactivity;

        public Personality() {
        }

        public Personality(String trait, String speechStyle,
                           float suspicionSensitivity, float bluffTendency,
                           float allianceEagerness, float emotionalReactivity) {
            this.trait = trait;
            this.speechStyle = speechStyle;
            this.suspicionSensitivity = suspicionSensitivity;
            this.bluffTendency = bluffTendency;
            this.allianceEagerness = allianceEagerness;
            this.emotionalReactivity = emotionalReactivity;
        }

        public String getTrait() {
            return trait;
        }

        public void setTrait(String trait) {
            this.trait = trait;
        }

        public String getSpeechStyle() {
            return speechStyle;
        }

        public void setSpeechStyle(String speechStyle) {
            this.speechStyle = speechStyle;
        }

        public float getSuspicionSensitivity() {
            return suspicionSensitivity;
        }

        public void setSuspicionSensitivity(float suspicionSensitivity) {
            this.suspicionSensitivity = suspicionSensitivity;
        }

        public float getBluffTendency() {
            return bluffTendency;
        }

        public void setBluffTendency(float bluffTendency) {
            this.bluffTendency = bluffTendency;
        }

        public float getAllianceEagerness() {
            return allianceEagerness;
        }

        public void setAllianceEagerness(float allianceEagerness) {
            this.allianceEagerness = allianceEagerness;
        }

        public float getEmotionalReactivity() {
            return emotionalReactivity;
        }

        public void setEmotionalReactivity(float emotionalReactivity) {
            this.emotionalReactivity = emotionalReactivity;
        }
    }

    // ========== Getters & Setters ==========

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmoji() {
        return emoji;
    }

    public void setEmoji(String emoji) {
        this.emoji = emoji;
    }

    public Personality getPersonality() {
        return personality;
    }

    public void setPersonality(Personality personality) {
        this.personality = personality;
    }

    public String getVoiceId() {
        return voiceId;
    }

    public void setVoiceId(String voiceId) {
        this.voiceId = voiceId;
    }
}
