package com.werewolf.ai;

import okhttp3.*;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * LLM 客户端 — 智谱 GLM-4.7
 * 参考: /mnt/d/zop-temp/glm47.md 测试案例
 */
public class LLMClient {
    private static final MediaType JSON_TYPE = MediaType.parse("application/json; charset=utf-8");
    private static final String DEFAULT_MODEL = "glm-4.7";
    private static final int DEFAULT_MAX_TOKENS = 65536;
    private static final double DEFAULT_TEMPERATURE = 1.0;

    private final OkHttpClient httpClient;
    private final ApiConfig config;

    public LLMClient(ApiConfig config) {
        this.config = config;
        // 投票阶段会同时给所有 AI 发请求（12人局最多 11 个并发），
        // OkHttp 默认 maxRequestsPerHost=5 会把后面的请求排队，导致投票慢很多
        okhttp3.Dispatcher dispatcher = new okhttp3.Dispatcher();
        dispatcher.setMaxRequests(64);
        dispatcher.setMaxRequestsPerHost(32);
        this.httpClient = new OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build();
    }

    // ========== 公共方法 ==========

    public String chat(String systemPrompt, String userMessage) throws LLMException {
        String apiUrl = getApiUrl();
        String apiKey = getApiKey();
        String modelId = getModelId();

        JSONObject body = buildChatRequestBody(systemPrompt, userMessage, modelId);

        Request request;
        try {
            request = new Request.Builder()
                .url(apiUrl)
                .addHeader("Content-Type", "application/json")
                .addHeader("Authorization", "Bearer " + apiKey)
                .post(RequestBody.create(body.toString(), JSON_TYPE))
                .build();
        } catch (Exception e) {
            throw new LLMException("请求构建失败: " + e.getMessage(), 0, "config_error");
        }

        try (Response response = httpClient.newCall(request).execute()) {
            return parseChatResponse(response);
        } catch (LLMException e) {
            throw e;
        } catch (Exception e) {
            String errMsg = e.getMessage() != null ? e.getMessage() : "未知网络错误";
            if (errMsg.contains("timeout") || errMsg.contains("Timeout")) {
                throw new LLMException("连接超时，请检查网络或 API 地址是否正确: " + errMsg, 0, "timeout");
            } else if (errMsg.contains("Unable to resolve host") || errMsg.contains("Failed to connect")) {
                throw new LLMException("无法连接到服务器，请检查 API 地址和网络: " + errMsg, 0, "network_error");
            }
            throw new LLMException("网络请求失败: " + errMsg, 0, "network_error");
        }
    }

    public void chatAsync(String systemPrompt, String userMessage, Callback callback) {
        try {
            String apiUrl = getApiUrl();
            String apiKey = getApiKey();
            String modelId = getModelId();

            JSONObject body = buildChatRequestBody(systemPrompt, userMessage, modelId);

            Request request = new Request.Builder()
                .url(apiUrl)
                .addHeader("Content-Type", "application/json")
                .addHeader("Authorization", "Bearer " + apiKey)
                .post(RequestBody.create(body.toString(), JSON_TYPE))
                .build();

            httpClient.newCall(request).enqueue(callback);
        } catch (LLMException e) {
            callback.onFailure(null, new IOException(e.getMessage(), e));
        }
    }

    /** 关闭 HTTP 客户端，释放连接池和线程池 */
    public void close() {
        httpClient.dispatcher().executorService().shutdown();
        httpClient.connectionPool().evictAll();
    }

    // ========== 内部方法 ==========

    /**
     * 获取 API URL
     * - GLM-4.7 强制使用智谱地址，避免 Room 里的旧 OpenRouter 地址干扰
     * - 小米 tokenplan key（tp- 开头）强制走 token-plan-cn.xiaomimimo.com
     * - 只填了 Base URL（.../v1）时自动补全 /chat/completions，避免 404
     */
    private String getApiUrl() throws LLMException {
        String url = config.getLlmApiUrl();
        if (url == null || url.trim().isEmpty()) {
            throw new LLMException("API URL 未配置", 0, "config_error");
        }
        url = url.trim();
        String model = getModelId();
        if (model.startsWith("glm-") && url.contains("openrouter.ai")) {
            url = ApiConfig.DEFAULT_LLM_API_URL;
        }
        String key = config.getLlmApiKey();
        if (key != null && key.trim().startsWith("tp-")
                && !url.contains("token-plan-cn.xiaomimimo.com")) {
            url = ApiConfig.DEFAULT_MIMO_TOKEN_PLAN_API_URL;
        }
        return ApiConfig.ensureChatCompletionsUrl(url);
    }

    /**
     * 获取 API Key
     */
    private String getApiKey() throws LLMException {
        String key = config.getLlmApiKey();
        if (key == null || key.trim().isEmpty()) {
            throw new LLMException("API Key 未配置", 0, "config_error");
        }
        return key.trim();
    }

    /**
     * 获取模型 ID，为空则使用默认值
     */
    private String getModelId() {
        String model = config.getLlmModelId();
        if (model == null || model.trim().isEmpty()) {
            return DEFAULT_MODEL;
        }
        return model.trim();
    }

    /**
     * 构建 chat 请求体 — 对照 glm47.md 测试案例
     *
     * {
     *   "model": "glm-4.7",
     *   "messages": [...],
     *   "thinking": {"type": "enabled"},
     *   "max_tokens": 65536,
     *   "temperature": 1.0
     * }
     */
    private JSONObject buildChatRequestBody(String systemPrompt, String userMessage, String modelId) {
        JSONObject body = new JSONObject();
        body.put("model", modelId);
        body.put("max_tokens", DEFAULT_MAX_TOKENS);
        body.put("temperature", DEFAULT_TEMPERATURE);

        // thinking: {"type": "enabled"} — GLM-4.7 深度思考模式
        body.put("thinking", new JSONObject().put("type", "enabled"));

        // messages
        JSONArray messages = new JSONArray();
        messages.put(new JSONObject().put("role", "system").put("content", systemPrompt));
        messages.put(new JSONObject().put("role", "user").put("content", userMessage));
        body.put("messages", messages);

        return body;
    }

    /**
     * 解析 chat 响应，提取内容
     */
    private String parseChatResponse(Response response) throws LLMException {
        try {
            ResponseBody respBody = response.body();
            String respText = (respBody != null) ? respBody.string() : "";
            int code = response.code();

            if (!response.isSuccessful()) {
                String detail = respText;
                try {
                    JSONObject errJson = new JSONObject(respText);
                    if (errJson.has("error")) {
                        Object errObj = errJson.get("error");
                        if (errObj instanceof JSONObject) {
                            JSONObject errDetail = (JSONObject) errObj;
                            detail = errDetail.optString("message", respText);
                            String apiCode = errDetail.optString("code", "");
                            if (!apiCode.isEmpty()) {
                                detail = "[" + apiCode + "] " + detail;
                            }
                        } else {
                            detail = errObj.toString();
                        }
                    }
                } catch (Exception ignored) {}
                throw new LLMException("HTTP " + code + ": " + detail, code, "api_error");
            }

            if (respText.isEmpty()) {
                throw new LLMException("API 返回空响应", code, "parse_error");
            }

            JSONObject json = new JSONObject(respText);
            var choices = json.optJSONArray("choices");
            if (choices == null || choices.length() == 0) {
                throw new LLMException("响应中无 choices 字段: " + respText.substring(0, Math.min(200, respText.length())), code, "parse_error");
            }
            var choice = choices.optJSONObject(0);
            if (choice == null) choice = new JSONObject();
            var message = choice.optJSONObject("message");
            if (message == null) message = new JSONObject();
            String content = message.optString("content", "");
            if (content.isEmpty()) {
                content = message.optString("reasoning_content", "");
                if (content.isEmpty()) {
                    throw new LLMException("响应内容为空", code, "parse_error");
                }
            }
            return content;
        } catch (LLMException e) {
            throw e;
        } catch (Exception e) {
            throw new LLMException("解析响应失败: " + e.getClass().getSimpleName() + ": " + e.getMessage(), 0, "parse_error");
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
