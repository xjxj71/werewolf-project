package com.werewolf.ai;

import java.util.Objects;

/**
 * API 配置
 * LLM: 默认智谱 GLM-4.7
 * TTS: 默认小米 MiMo + mimo-v2-tts；也支持阿里云 tokenplan 的 qwen-audio-3.0-tts-plus
 * 所有参数均可通过设置页覆盖
 */
public class ApiConfig {
    // 默认值
    public static final String DEFAULT_LLM_MODEL_ID = "glm-4.7";
    public static final String DEFAULT_LLM_API_URL = "https://open.bigmodel.cn/api/paas/v4/chat/completions";
    public static final String DEFAULT_TTS_MODEL_ID = "mimo-v2-tts";
    public static final String DEFAULT_TTS_API_URL = "https://api.xiaomimimo.com/v1/chat/completions";

    // 阿里云 tokenplan TTS（qwen-audio 系列，模型名以 qwen-audio 开头时自动使用该地址）
    public static final String DEFAULT_TTS_QWEN_MODEL_ID = "qwen-audio-3.0-tts-plus";
    public static final String DEFAULT_TTS_QWEN_API_URL = "https://token-plan.cn-beijing.maas.aliyuncs.com/api/v1/services/audio/tts/SpeechSynthesizer";

    // 小米 tokenplan（tp- 开头的 Key 只在 token-plan-cn.xiaomimimo.com 上有效，LLM/TTS 共用 /chat/completions）
    public static final String DEFAULT_MIMO_TOKEN_PLAN_API_URL = "https://token-plan-cn.xiaomimimo.com/v1/chat/completions";

    // 阿里云 tokenplan 的 LLM 地址（OpenAI 兼容模式）；TTS 地址即 DEFAULT_TTS_QWEN_API_URL
    public static final String ALIBABA_TOKEN_PLAN_LLM_URL = "https://token-plan.cn-beijing.maas.aliyuncs.com/compatible-mode/v1/chat/completions";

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
    private String llmVerifiedSignature = "";
    private String ttsVerifiedSignature = "";

    public ApiConfig() {}

    // ========== LLM ==========

    public String getLlmModelId() { return llmModelId; }
    public void setLlmModelId(String llmModelId) {
        this.llmModelId = llmModelId == null || llmModelId.trim().isEmpty() ? DEFAULT_LLM_MODEL_ID : llmModelId;
    }

    public String getLlmApiUrl() { return llmApiUrl; }
    public void setLlmApiUrl(String llmApiUrl) {
        this.llmApiUrl = llmApiUrl == null || llmApiUrl.trim().isEmpty() ? DEFAULT_LLM_API_URL : llmApiUrl;
    }

    public String getLlmApiKey() { return llmApiKey; }
    public void setLlmApiKey(String llmApiKey) { this.llmApiKey = llmApiKey; }

    // ========== TTS ==========

    public String getTtsModelId() { return ttsModelId; }
    public void setTtsModelId(String ttsModelId) {
        this.ttsModelId = ttsModelId == null || ttsModelId.trim().isEmpty() ? DEFAULT_TTS_MODEL_ID : ttsModelId;
    }

    public String getTtsApiUrl() { return ttsApiUrl; }
    public void setTtsApiUrl(String ttsApiUrl) {
        this.ttsApiUrl = ttsApiUrl == null || ttsApiUrl.trim().isEmpty() ? DEFAULT_TTS_API_URL : ttsApiUrl;
    }

    public String getTtsApiKey() { return ttsApiKey; }
    public void setTtsApiKey(String ttsApiKey) { this.ttsApiKey = ttsApiKey; }

    // ========== 通用 ==========

    public int getMaxTokens() { return maxTokens; }
    public void setMaxTokens(int maxTokens) { this.maxTokens = maxTokens; }

    public float getTemperature() { return temperature; }
    public void setTemperature(float temperature) { this.temperature = temperature; }

    public boolean isTestPassed() { return testPassed; }
    public void setTestPassed(boolean testPassed) {
        this.testPassed = testPassed;
        if (!testPassed) this.llmVerifiedSignature = "";
    }

    public boolean isTtsTestPassed() { return ttsTestPassed; }
    public void setTtsTestPassed(boolean ttsTestPassed) {
        this.ttsTestPassed = ttsTestPassed;
        if (!ttsTestPassed) this.ttsVerifiedSignature = "";
    }

    public String getLlmConfigSignature() {
        return signature(llmApiKey, llmModelId, llmApiUrl);
    }

    public String getTtsConfigSignature() {
        return signature(ttsApiKey, ttsModelId, ttsApiUrl);
    }

    public String getLlmVerifiedSignature() { return llmVerifiedSignature; }
    public void setLlmVerifiedSignature(String signature) {
        this.llmVerifiedSignature = signature == null ? "" : signature;
    }

    public String getTtsVerifiedSignature() { return ttsVerifiedSignature; }
    public void setTtsVerifiedSignature(String signature) {
        this.ttsVerifiedSignature = signature == null ? "" : signature;
    }

    public static String configSignature(String key, String model, String url) {
        return Integer.toHexString(Objects.hash(key, model, url));
    }

    private static String signature(String key, String model, String url) {
        return configSignature(key, model, url);
    }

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
     * TTS 是否就绪（配置了 Key 即可使用，不需要预先测试通过）
     * 未配置 → false（跳过 TTS，纯文字模式）
     * 已配置 → true（直接尝试播放，失败自然降级）
     */
    public boolean isTtsReady() {
        return isTtsConfigured() && ttsTestPassed && getTtsConfigSignature().equals(ttsVerifiedSignature);
    }

    /**
     * LLM 是否就绪（配置完整 + 当前配置测试通过）
     */
    public boolean isLlmReady() {
        return isValid() && testPassed && getLlmConfigSignature().equals(llmVerifiedSignature);
    }

    /**
     * 整体是否可以开始游戏（TTS 未配置时允许纯文字模式）
     */
    public boolean isReady() {
        return isLlmReady() && (!isTtsConfigured() || isTtsReady());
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

    /**
     * 补全 OpenAI 兼容接口路径：用户常填 Base URL（如 https://host/v1），直接 POST 会 404，
     * 这里统一补成 .../chat/completions；已经是完整路径则原样返回。
     */
    public static String ensureChatCompletionsUrl(String url) {
        String u = url.trim();
        while (u.endsWith("/")) {
            u = u.substring(0, u.length() - 1);
        }
        if (u.endsWith("/chat/completions")) {
            return u;
        }
        return u + "/chat/completions";
    }

    /**
     * 由任意 LLM/TTS 接口地址推导出同服务的模型列表地址（GET .../models）
     * 例如：
     *  https://token-plan-cn.xiaomimimo.com/v1/chat/completions → https://token-plan-cn.xiaomimimo.com/v1/models
     *  https://token-plan.cn-beijing.maas.aliyuncs.com/api/v1/services/audio/tts/SpeechSynthesizer
     *      → https://token-plan.cn-beijing.maas.aliyuncs.com/compatible-mode/v1/models
     */
    public static String toModelsUrl(String apiUrl) {
        String u = apiUrl == null ? "" : apiUrl.trim();
        while (u.endsWith("/")) {
            u = u.substring(0, u.length() - 1);
        }
        if (u.endsWith("/chat/completions")) {
            u = u.substring(0, u.length() - "/chat/completions".length());
        }
        int svcIdx = u.indexOf("/api/v1/services/");
        if (svcIdx > 0) {
            u = u.substring(0, svcIdx) + "/compatible-mode/v1";
        }
        if (u.endsWith("/models")) {
            return u;
        }
        return u + "/models";
    }
}
