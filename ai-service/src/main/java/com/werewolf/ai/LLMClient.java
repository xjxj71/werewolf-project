package com.werewolf.ai;

import okhttp3.*;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * LLM 客户端 — 兼容 OpenAI 格式（OpenRouter / 直连均可）
 */
public class LLMClient {
    private static final MediaType JSON_TYPE = MediaType.parse("application/json; charset=utf-8");

    private final OkHttpClient httpClient;
    private final ApiConfig config;

    public LLMClient(ApiConfig config) {
        this.config = config;
        this.httpClient = new OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build();
    }

    public String chat(String systemPrompt, String userMessage) throws LLMException {
        // 前置校验
        String apiUrl = config.getLlmApiUrl();
        String apiKey = config.getLlmApiKey();
        if (apiUrl == null || apiUrl.trim().isEmpty()) {
            throw new LLMException("API URL 未配置", 0, "config_error");
        }
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new LLMException("API Key 未配置", 0, "config_error");
        }

        JSONObject body = new JSONObject();
        body.put("model", config.getLlmModelId() != null ? config.getLlmModelId() : "xiaomi/mimo-v2-pro");
        body.put("max_tokens", config.getMaxTokens());
        body.put("temperature", config.getTemperature());

        JSONArray messages = new JSONArray();
        messages.put(new JSONObject().put("role", "system").put("content", systemPrompt));
        messages.put(new JSONObject().put("role", "user").put("content", userMessage));
        body.put("messages", messages);

        Request.Builder reqBuilder = new Request.Builder()
            .url(apiUrl.trim())
            .addHeader("Authorization", "Bearer " + apiKey.trim())
            .addHeader("Content-Type", "application/json")
            .post(RequestBody.create(body.toString(), JSON_TYPE));

        addOpenRouterHeaders(reqBuilder);

        try (Response response = httpClient.newCall(reqBuilder.build()).execute()) {
            String respBody = response.body() != null ? response.body().string() : "";
            if (!response.isSuccessful()) {
                throw new LLMException("LLM request failed: " + respBody, response.code(), "api_error");
            }
            JSONObject json = new JSONObject(respBody);
            var choices = json.optJSONArray("choices");
            if (choices == null || choices.length() == 0) {
                throw new LLMException("No choices in response: " + respBody, 200, "parse_error");
            }
            var choice = choices.optJSONObject(0);
            if (choice == null) choice = new JSONObject();
            var message = choice.optJSONObject("message");
            if (message == null) message = new JSONObject();
            String content = message.optString("content", "");
            if (content.isEmpty()) {
                throw new LLMException("Empty content in response", 200, "parse_error");
            }
            return content;
        } catch (LLMException e) {
            throw e;
        } catch (Exception e) {
            throw new LLMException("LLM request error: " + e.getClass().getSimpleName() + ": " + e.getMessage(), 0, "network_error");
        }
    }

    public void chatAsync(String systemPrompt, String userMessage, Callback callback) {
        JSONObject body = new JSONObject();
        body.put("model", config.getLlmModelId());
        body.put("max_tokens", config.getMaxTokens());
        body.put("temperature", config.getTemperature());

        JSONArray messages = new JSONArray();
        messages.put(new JSONObject().put("role", "system").put("content", systemPrompt));
        messages.put(new JSONObject().put("role", "user").put("content", userMessage));
        body.put("messages", messages);

        Request.Builder reqBuilder = new Request.Builder()
            .url(config.getLlmApiUrl())
            .addHeader("Authorization", "Bearer " + config.getLlmApiKey())
            .addHeader("Content-Type", "application/json")
            .post(RequestBody.create(body.toString(), JSON_TYPE));

        addOpenRouterHeaders(reqBuilder);

        httpClient.newCall(reqBuilder.build()).enqueue(callback);
    }

    /**
     * 如果目标是 OpenRouter，添加推荐的可选头
     */
    private void addOpenRouterHeaders(Request.Builder builder) {
        String url = config.getLlmApiUrl();
        if (url != null && url.contains("openrouter.ai")) {
            builder.addHeader("HTTP-Referer", "https://werewolf-app.local");
            builder.addHeader("X-Title", "AI Werewolf");
        }
    }
}

class LLMException extends Exception {
    private final int statusCode;
    private final String errorType;

    public LLMException(String message, int statusCode, String errorType) {
        super(message);
        this.statusCode = statusCode;
        this.errorType = errorType;
    }

    public int getStatusCode() { return statusCode; }
    public String getErrorType() { return errorType; }
}
