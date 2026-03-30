package com.werewolf.ai;

import okhttp3.*;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * TTS 客户端 — 小米 MiMo
 * 参考: /mnt/d/zop-temp/tts.md 测试案例
 */
public class TTSClient {
    private static final MediaType JSON_TYPE = MediaType.parse("application/json; charset=utf-8");
    private static final String DEFAULT_MODEL = "mimo-v2-tts";

    private final OkHttpClient httpClient;
    private final ApiConfig config;

    public TTSClient(ApiConfig config) {
        this.config = config;
        this.httpClient = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build();
    }

    // ========== 公共方法 ==========

    public byte[] synthesize(String text, String voiceId) throws TTSException {
        String apiUrl = getApiUrl();
        String apiKey = getApiKey();
        String modelId = getModelId();

        JSONObject body = buildTTSRequestBody(text, voiceId, modelId);

        Request request;
        try {
            request = new Request.Builder()
                .url(apiUrl)
                .addHeader("api-key", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(RequestBody.create(body.toString(), JSON_TYPE))
                .build();
        } catch (Exception e) {
            throw new TTSException("TTS 请求构建失败: " + e.getMessage());
        }

        Response response;
        try {
            response = httpClient.newCall(request).execute();
        } catch (Exception e) {
            String errMsg = e.getMessage() != null ? e.getMessage() : "未知网络错误";
            if (errMsg.contains("timeout") || errMsg.contains("Timeout")) {
                throw new TTSException("TTS 连接超时: " + errMsg);
            } else if (errMsg.contains("Unable to resolve host") || errMsg.contains("Failed to connect")) {
                throw new TTSException("无法连接 TTS 服务器，请检查地址和网络: " + errMsg);
            }
            throw new TTSException("TTS 网络错误: " + errMsg);
        }

        return parseTTSResponse(response);
    }

    public void synthesizeAsync(String text, String voiceId, Callback callback) {
        try {
            String apiUrl = getApiUrl();
            String apiKey = getApiKey();
            String modelId = getModelId();

            JSONObject body = buildTTSRequestBody(text, voiceId, modelId);

            Request request = new Request.Builder()
                .url(apiUrl)
                .addHeader("api-key", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(RequestBody.create(body.toString(), JSON_TYPE))
                .build();

            httpClient.newCall(request).enqueue(callback);
        } catch (TTSException e) {
            callback.onFailure(null, new IOException(e.getMessage(), e));
        }
    }

    // ========== 内部方法 ==========

    private String getApiUrl() throws TTSException {
        String url = config.getTtsApiUrl();
        if (url == null || url.trim().isEmpty()) {
            throw new TTSException("TTS API 地址未配置");
        }
        url = url.trim();
        // mimo 系列强制使用小米地址
        String model = getModelId();
        if (model.startsWith("mimo-") && !url.contains("xiaomimimo.com")) {
            return ApiConfig.DEFAULT_TTS_API_URL;
        }
        return url;
    }

    private String getApiKey() throws TTSException {
        String key = config.getTtsApiKey();
        if (key == null || key.trim().isEmpty()) {
            throw new TTSException("TTS API Key 未配置");
        }
        return key.trim();
    }

    private String getModelId() {
        String model = config.getTtsModelId();
        if (model == null || model.trim().isEmpty()) {
            return DEFAULT_MODEL;
        }
        return model.trim();
    }

    /**
     * 构建 TTS 请求体 — 对照 tts.md 测试案例
     *
     * {
     *   "model": "mimo-v2-tts",
     *   "messages": [
     *     {"role": "user", "content": "Hello, MiMo, have you had lunch?"},
     *     {"role": "assistant", "content": "Yes, I had a sandwich."}
     *   ],
     *   "audio": {"format": "wav", "voice": "mimo_default"}
     * }
     */
    private JSONObject buildTTSRequestBody(String text, String voiceId, String modelId) {
        JSONObject body = new JSONObject();
        body.put("model", modelId);

        // messages: user + assistant（assistant 需要有内容）
        org.json.JSONArray messages = new org.json.JSONArray();
        messages.put(new JSONObject().put("role", "user").put("content", text));
        messages.put(new JSONObject().put("role", "assistant").put("content", text));
        body.put("messages", messages);

        // audio — voice 强制 mimo_default（小米 MiMo 目前只支持这一个音色）
        JSONObject audio = new JSONObject();
        audio.put("format", "wav");
        audio.put("voice", "mimo_default");
        body.put("audio", audio);

        return body;
    }

    /**
     * 解析 TTS 响应，兼容 JSON（提取 audio base64）和直接音频两种格式
     */
    private byte[] parseTTSResponse(Response response) throws TTSException {
        try {
            if (!response.isSuccessful()) {
                ResponseBody errBody = response.body();
                String errText = (errBody != null) ? errBody.string() : "";
                throw new TTSException("TTS API 错误 (HTTP " + response.code() + "): " + errText.substring(0, Math.min(200, errText.length())));
            }
            ResponseBody respBody = response.body();
            if (respBody == null) {
                throw new TTSException("TTS 返回空响应");
            }

            byte[] rawBytes = respBody.bytes();
            if (rawBytes.length == 0) {
                throw new TTSException("TTS 返回空数据");
            }

            // 检查是否为 JSON 格式
            String contentType = response.header("Content-Type", "");
            boolean isJson = contentType.contains("json") || (rawBytes[0] == '{');

            if (isJson) {
                try {
                    String jsonStr = new String(rawBytes, java.nio.charset.StandardCharsets.UTF_8);
                    JSONObject json = new JSONObject(jsonStr);
                    // 尝试常见字段：audio, data.audio, result.audio
                    String audioBase64 = json.optString("audio", "");
                    if (audioBase64.isEmpty()) {
                        JSONObject data = json.optJSONObject("data");
                        if (data != null) audioBase64 = data.optString("audio", "");
                    }
                    if (audioBase64.isEmpty()) {
                        JSONObject result = json.optJSONObject("result");
                        if (result != null) audioBase64 = result.optString("audio", "");
                    }
                    if (!audioBase64.isEmpty()) {
                        return java.util.Base64.getDecoder().decode(audioBase64);
                    }
                    // JSON 但找不到音频字段，降级返回原始字节
                } catch (Exception parseEx) {
                    // JSON 解析失败，降级返回原始字节
                }
            }

            return rawBytes;
        } catch (TTSException e) {
            throw e;
        } catch (Exception e) {
            throw new TTSException("TTS 响应处理失败: " + e.getMessage());
        } finally {
            try { response.close(); } catch (Exception ignored) {}
        }
    }
}

class TTSException extends Exception {
    public TTSException(String message) { super(message); }
    public TTSException(String message, Throwable cause) { super(message, cause); }
}
