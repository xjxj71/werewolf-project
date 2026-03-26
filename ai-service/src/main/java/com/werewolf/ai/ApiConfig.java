package com.werewolf.ai;

public class ApiConfig {
    private String llmModelId;
    private String llmApiUrl;
    private String llmApiKey;
    private String ttsModelId;
    private String ttsApiUrl;
    private String ttsApiKey;
    private int maxTokens;
    private float temperature;

    public ApiConfig() {
        this.maxTokens = 500;
        this.temperature = 0.8f;
    }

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

    public boolean isValid() {
        return llmModelId != null && !llmModelId.isEmpty()
            && llmApiUrl != null && !llmApiUrl.isEmpty()
            && llmApiKey != null && !llmApiKey.isEmpty();
    }
}
