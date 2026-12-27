package com.werewolf.ai;

import org.junit.Test;

import static org.junit.Assert.*;

public class ApiConfigTest {

    private ApiConfig verifiedLlmConfig() {
        ApiConfig config = new ApiConfig();
        config.setLlmApiKey("test-key");
        config.setTestPassed(true);
        config.setLlmVerifiedSignature(config.getLlmConfigSignature());
        return config;
    }

    @Test
    public void readyRequiresCurrentLlmConfigSignature() {
        ApiConfig config = verifiedLlmConfig();
        assertTrue(config.isReady());

        config.setLlmModelId("different-model");

        assertFalse(config.isReady());
        assertFalse(config.isLlmReady());
    }

    @Test
    public void configuredTtsMustAlsoBeVerified() {
        ApiConfig config = verifiedLlmConfig();
        config.setTtsApiKey("tts-key");
        config.setTtsTestPassed(true);

        assertFalse(config.isReady());

        config.setTtsVerifiedSignature(config.getTtsConfigSignature());
        assertTrue(config.isReady());

        config.setTtsApiUrl("https://example.com/v1/chat/completions");
        assertFalse(config.isReady());
    }

    @Test
    public void unconfiguredTtsDoesNotBlockVerifiedLlm() {
        ApiConfig config = verifiedLlmConfig();

        assertTrue(config.isReady());
        assertFalse(config.isTtsReady());
    }

    @Test
    public void blankModelAndUrlUseNormalizedDefaultsEverywhere() {
        ApiConfig config = new ApiConfig();
        config.setLlmApiKey("test-key");
        config.setLlmModelId("");
        config.setLlmApiUrl("");
        config.setTestPassed(true);
        config.setLlmVerifiedSignature(config.getLlmConfigSignature());

        assertEquals(ApiConfig.DEFAULT_LLM_MODEL_ID, config.getLlmModelId());
        assertEquals(ApiConfig.DEFAULT_LLM_API_URL, config.getLlmApiUrl());
        assertTrue(config.isReady());
    }

    @Test
    public void clearingTestStatusClearsVerifiedSignature() {
        ApiConfig config = verifiedLlmConfig();

        config.setTestPassed(false);

        assertEquals("", config.getLlmVerifiedSignature());
        assertFalse(config.isReady());
    }
}
