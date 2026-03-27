package com.werewolf.ai;

/**
 * API 配置
 * 默认接入 OpenRouter，使用 mimo-v2-pro 做 LLM
 */
public class ApiConfig {
    // LLM 默认值 — OpenRouter
    private String llmModelId = "xiaomi/mimo-v2-pro";
    private String llmApiUrl = "https://openrouter.ai/api/v1/chat/completions";
    private String llmApiKey = "";

    // TTS 默认值（可选，不填则纯文字模式）
    private String ttsModelId = "mimo-v2-tts";
    private String ttsApiUrl = "";
    private String ttsApiKey = "";

    private int maxTokens = 500;
    private float temperature = 0.8f;
    private boolean testPassed = false;       // LLM 测试通过
    private boolean ttsTestPassed = false;    // TTS 测试通过

    public ApiConfig() {}

    public String getLlmModelId() { return llmModelId; }
    public void setLlmModelId(String llmModelId) { this.llmModelId = llmModelId; }

    public String getLlmApiUrl() { return llmApiUrl; }
    public void setLlmApiUrl(String llmApiUrl) { this.llmApiUrl = llmApiUrl; }

    public String getLlmApiKey() { return llmApiKey; }
    public void setLlmApiKey(String llmApiKey) { this.llmApiKey = llmApiKey; }

    public String getTtsModelId() { return ttsModelId; }
    public void setTtsModelId(String ttsModelId) { this.ttsModelId = ttsModelId; }

    public String getTtsApiUrl() { return ttsApiUrl; }
    public void setTtsApiUrl(String ttsApiUrl) { this.ttsApiUrl = ttsApiUrl; }

    public String getTtsApiKey() { return ttsApiKey; }
    public void setTtsApiKey(String ttsApiKey) { this.ttsApiKey = ttsApiKey; }

    public int getMaxTokens() { return maxTokens; }
    public void setMaxTokens(int maxTokens) { this.maxTokens = maxTokens; }

    public float getTemperature() { return temperature; }
    public void setTemperature(float temperature) { this.temperature = temperature; }

    /**
     * LLM 配置是否完整可用
     */
    public boolean isValid() {
        return llmModelId != null && !llmModelId.isEmpty()
            && llmApiUrl != null && !llmApiUrl.isEmpty()
            && llmApiKey != null && !llmApiKey.isEmpty();
    }

    /**
     * TTS 是否已配置
     */
    public boolean isTtsConfigured() {
        return ttsModelId != null && !ttsModelId.isEmpty()
            && ttsApiUrl != null && !ttsApiUrl.isEmpty()
            && ttsApiKey != null && !ttsApiKey.isEmpty();
    }

    /**
     * LLM 测试是否通过
     */
    public boolean isTestPassed() { return testPassed; }
    public void setTestPassed(boolean testPassed) { this.testPassed = testPassed; }

    /**
     * TTS 测试是否通过
     */
    public boolean isTtsTestPassed() { return ttsTestPassed; }
    public void setTtsTestPassed(boolean ttsTestPassed) { this.ttsTestPassed = ttsTestPassed; }

    /**
     * LLM 是否就绪（配置完整 + 测试通过）
     */
    public boolean isLlmReady() {
        return isValid() && testPassed;
    }

    /**
     * TTS 是否就绪（未配置则视为就绪，配置了必须测试通过）
     */
    public boolean isTtsReady() {
        return !isTtsConfigured() || ttsTestPassed;
    }

    /**
     * 整体是否可以开始游戏：LLM 就绪 + TTS 就绪
     */
    public boolean isReady() {
        return isLlmReady() && isTtsReady();
    }
}
