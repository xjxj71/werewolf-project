package com.werewolf.ai;

/**
 * API 配置
 * LLM: 默认智谱 GLM-4.7
 * TTS: 默认小米 MiMo + mimo-v2-tts
 * 所有参数均可通过设置页覆盖
 */
public class ApiConfig {
    // 默认值
    public static final String DEFAULT_LLM_MODEL_ID = "glm-4.7";
    public static final String DEFAULT_LLM_API_URL = "https://open.bigmodel.cn/api/paas/v4/chat/completions";
    public static final String DEFAULT_TTS_MODEL_ID = "mimo-v2-tts";
    public static final String DEFAULT_TTS_API_URL = "https://api.xiaomimimo.com/v1/chat/completions";

    // 可配置字段（有默认值）
    private String llmModelId = DEFAULT_LLM_MODEL_ID;
    private String llmApiUrl = DEFAULT_LLM_API_URL;
    private String llmApiKey = "";

    private String ttsModelId = DEFAULT_TTS_MODEL_ID;
    private String ttsApiUrl = DEFAULT_TTS_API_URL;
    private String ttsApiKey = "";

    private int maxTokens = 2048;
    private float temperature = 0.8f;
    private boolean testPassed = false;
    private boolean ttsTestPassed = false;

    public ApiConfig() {}

    // ========== LLM ==========

    public String getLlmModelId() { return llmModelId; }
    public void setLlmModelId(String llmModelId) { this.llmModelId = llmModelId; }

    public String getLlmApiUrl() { return llmApiUrl; }
    public void setLlmApiUrl(String llmApiUrl) { this.llmApiUrl = llmApiUrl; }

    public String getLlmApiKey() { return llmApiKey; }
    public void setLlmApiKey(String llmApiKey) { this.llmApiKey = llmApiKey; }

    // ========== TTS ==========

    public String getTtsModelId() { return ttsModelId; }
    public void setTtsModelId(String ttsModelId) { this.ttsModelId = ttsModelId; }

    public String getTtsApiUrl() { return ttsApiUrl; }
    public void setTtsApiUrl(String ttsApiUrl) { this.ttsApiUrl = ttsApiUrl; }

    public String getTtsApiKey() { return ttsApiKey; }
    public void setTtsApiKey(String ttsApiKey) { this.ttsApiKey = ttsApiKey; }

    // ========== 通用 ==========

    public int getMaxTokens() { return maxTokens; }
    public void setMaxTokens(int maxTokens) { this.maxTokens = maxTokens; }

    public float getTemperature() { return temperature; }
    public void setTemperature(float temperature) { this.temperature = temperature; }

    public boolean isTestPassed() { return testPassed; }
    public void setTestPassed(boolean testPassed) { this.testPassed = testPassed; }

    public boolean isTtsTestPassed() { return ttsTestPassed; }
    public void setTtsTestPassed(boolean ttsTestPassed) { this.ttsTestPassed = ttsTestPassed; }

    // ========== 状态判断 ==========

    /** LLM 配置是否完整（API Key 非空） */
    public boolean isValid() {
        return llmApiKey != null && !llmApiKey.isEmpty();
    }

    /** TTS 是否已配置（API Key 非空） */
    public boolean isTtsConfigured() {
        return ttsApiKey != null && !ttsApiKey.isEmpty();
    }

    /**
     * TTS 是否就绪（未配置则纯文字模式，配置了必须测试通过）
     */
    public boolean isTtsReady() {
        return !isTtsConfigured() || ttsTestPassed;
    }

    /**
     * LLM 是否就绪（配置完整 + 测试通过）
     */
    public boolean isLlmReady() {
        return isValid() && testPassed;
    }

    /**
     * 整体是否可以开始游戏
     */
    public boolean isReady() {
        return isLlmReady() && isTtsReady();
    }

    /**
     * 重置 LLM 为默认配置
     */
    public void resetLlmDefaults() {
        this.llmModelId = DEFAULT_LLM_MODEL_ID;
        this.llmApiUrl = DEFAULT_LLM_API_URL;
    }

    /**
     * 重置 TTS 为默认配置
     */
    public void resetTtsDefaults() {
        this.ttsModelId = DEFAULT_TTS_MODEL_ID;
        this.ttsApiUrl = DEFAULT_TTS_API_URL;
    }
}
