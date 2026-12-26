package com.werewolf.ai;

import okhttp3.*;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * TTS 客户端
 * 支持两种协议：
 *  - 小米 MiMo（mimo-* 模型，OpenAI chat/completions 风格，audio 直接返回 base64/音频）
 *  - 阿里云 tokenplan（qwen-audio-* 模型，SpeechSynthesizer 接口，返回 output.audio.url 需再下载）
 */
public class TTSClient {
    private static final MediaType JSON_TYPE = MediaType.parse("application/json; charset=utf-8");
    private static final String DEFAULT_MODEL = "mimo-v2-tts";
    private static final String QWEN_MODEL_PREFIX = "qwen-audio";
    private static final String DEFAULT_QWEN_VOICE = "longanhuan_v3.6";
    private static final String QWEN_MALE_VOICE = "longanlufeng";
    private static final String QWEN_FEMALE_VOICE = "longanlingxin";

    private final OkHttpClient httpClient;
    private final ApiConfig config;

    public TTSClient(ApiConfig config) {
        this.config = config;
        okhttp3.Dispatcher dispatcher = new okhttp3.Dispatcher();
        dispatcher.setMaxRequests(32);
        dispatcher.setMaxRequestsPerHost(16);
        this.httpClient = new OkHttpClient.Builder()
            .dispatcher(dispatcher)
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
            Request.Builder builder = new Request.Builder()
                .url(apiUrl)
                .addHeader("Content-Type", "application/json")
                .post(RequestBody.create(body.toString(), JSON_TYPE));
            if (isQwenModel(modelId)) {
                builder.addHeader("Authorization", "Bearer " + apiKey);
            } else {
                builder.addHeader("api-key", apiKey);
            }
            request = builder.build();
        } catch (Exception e) {
            throw new TTSException("TTS 请求构建失败: " + e.getMessage());
        }

        try (Response response = httpClient.newCall(request).execute()) {
            return parseTTSResponse(response);
        } catch (TTSException e) {
            throw e;
        } catch (Exception e) {
            String errMsg = e.getMessage() != null ? e.getMessage() : "未知网络错误";
            if (errMsg.contains("timeout") || errMsg.contains("Timeout")) {
                throw new TTSException("TTS 连接超时: " + errMsg);
            } else if (errMsg.contains("Unable to resolve host") || errMsg.contains("Failed to connect")) {
                throw new TTSException("无法连接 TTS 服务器，请检查地址和网络: " + errMsg);
            }
            throw new TTSException("TTS 网络错误: " + errMsg);
        }
    }

    public void synthesizeAsync(String text, String voiceId, Callback callback) {
        try {
            String apiUrl = getApiUrl();
            String apiKey = getApiKey();
            String modelId = getModelId();

            JSONObject body = buildTTSRequestBody(text, voiceId, modelId);

            Request.Builder builder = new Request.Builder()
                .url(apiUrl)
                .addHeader("Content-Type", "application/json")
                .post(RequestBody.create(body.toString(), JSON_TYPE));
            if (isQwenModel(modelId)) {
                builder.addHeader("Authorization", "Bearer " + apiKey);
            } else {
                builder.addHeader("api-key", apiKey);
            }
            Request request = builder.build();

            httpClient.newCall(request).enqueue(callback);
        } catch (TTSException e) {
            callback.onFailure(null, new IOException(e.getMessage(), e));
        }
    }

    /** 关闭 HTTP 客户端，释放连接池和线程池 */
    public void close() {
        httpClient.dispatcher().executorService().shutdown();
        httpClient.connectionPool().evictAll();
    }

    // ========== 内部方法 ==========

    private String getApiUrl() throws TTSException {
        String url = config.getTtsApiUrl();
        if (url == null || url.trim().isEmpty()) {
            throw new TTSException("TTS API 地址未配置");
        }
        url = url.trim();
        String model = getModelId();
        if (isQwenModel(model)) {
            // qwen-audio 系列强制使用阿里云 tokenplan 地址（该地址是完整接口路径，不补 /chat/completions）
            if (!url.contains("maas.aliyuncs.com")) {
                return ApiConfig.DEFAULT_TTS_QWEN_API_URL;
            }
            return url;
        }
        if (model.startsWith("mimo-")) {
            String key = config.getTtsApiKey();
            boolean isTokenPlanKey = key != null && key.trim().startsWith("tp-");
            // 小米 tokenplan key 只在 token-plan-cn.xiaomimimo.com 上有效
            if (isTokenPlanKey && !url.contains("token-plan-cn.xiaomimimo.com")) {
                return ApiConfig.DEFAULT_MIMO_TOKEN_PLAN_API_URL;
            }
            if (!url.contains("xiaomimimo.com")) {
                url = ApiConfig.DEFAULT_TTS_API_URL;
            }
            return ApiConfig.ensureChatCompletionsUrl(url);
        }
        return ApiConfig.ensureChatCompletionsUrl(url);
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
     * 构建 TTS 请求体
     *  - qwen-audio 系列走阿里云 tokenplan 的 SpeechSynthesizer 协议
     *  - 其他（mimo）走 OpenAI chat/completions 风格，audio 固定 mimo_default
     */
    private JSONObject buildTTSRequestBody(String text, String voiceId, String modelId) {
        if (isQwenModel(modelId)) {
            return buildQwenTTSRequestBody(text, voiceId, modelId);
        }
        JSONObject body = new JSONObject();
        body.put("model", modelId);

        // messages: user + assistant（assistant 需要有内容）
        org.json.JSONArray messages = new org.json.JSONArray();
        messages.put(new JSONObject().put("role", "user").put("content", text));
        messages.put(new JSONObject().put("role", "assistant").put("content", text));
        body.put("messages", messages);

        // audio — 旧版 mimo-v2-tts 只支持 mimo_default；mimo-v2.5-tts 使用预置音色（冰糖/茉莉/苏打/白桦...）
        JSONObject audio = new JSONObject();
        audio.put("format", "wav");
        audio.put("voice", resolveMimoVoice(voiceId, modelId));
        body.put("audio", audio);

        return body;
    }

    /**
     * 将人设 voiceId / 设置页默认值映射为 mimo 音色
     * - mimo-v2.5-tts 系列：支持 冰糖/茉莉/苏打/白桦/Mia/Chloe/Milo/Dean 预置音色
     * - 旧版 mimo-v2-tts：只支持 mimo_default
     */
    private String resolveMimoVoice(String voiceId, String modelId) {
        boolean supportsPresets = modelId != null && modelId.startsWith("mimo-v2.5");
        if (!supportsPresets) return "mimo_default";
        String v = voiceId == null ? "" : voiceId.trim();
        String[] presets = {"冰糖", "茉莉", "苏打", "白桦", "Mia", "Chloe", "Milo", "Dean"};
        for (String p : presets) {
            if (p.equalsIgnoreCase(v)) return p;
        }
        if (v.startsWith("female_young")) return "冰糖";
        if (v.startsWith("female_gentle") || v.startsWith("female_warm")) return "茉莉";
        if (v.startsWith("male_fierce") || v.startsWith("male_suspicious")) return "苏打";
        if (v.startsWith("male_intellectual") || v.startsWith("male_neutral")) return "白桦";
        if (v.startsWith("female")) return "冰糖";
        if (v.startsWith("male")) return "白桦";
        return "冰糖";
    }

    private boolean isQwenModel(String modelId) {
        return modelId != null && modelId.startsWith(QWEN_MODEL_PREFIX);
    }

    /**
     * 阿里云 tokenplan SpeechSynthesizer 请求体
     * {
     *   "model": "qwen-audio-3.0-tts-plus",
     *   "input": {"text": "...", "voice": "longanhuan_v3.6", "format": "wav", "sample_rate": 24000}
     * }
     */
    private JSONObject buildQwenTTSRequestBody(String text, String voiceId, String modelId) {
        JSONObject input = new JSONObject();
        input.put("text", text);
        input.put("voice", resolveQwenVoice(voiceId));
        input.put("format", "wav");
        input.put("sample_rate", 24000);

        JSONObject body = new JSONObject();
        body.put("model", modelId);
        body.put("input", input);
        return body;
    }

    /**
     * 将人设 voiceId 映射为 qwen-audio 支持的音色
     *  - 已是 qwen 音色（longan / loong / xunanchuan / qwen-audio 开头）直接使用
     *  - 人设按性别标记（female_ / male_ 开头）映射到男女系统音色
     *  - 其余（如 mimo_default / 空）使用默认音色
     */
    private String resolveQwenVoice(String voiceId) {
        if (voiceId == null) return DEFAULT_QWEN_VOICE;
        String v = voiceId.trim();
        if (v.isEmpty() || v.equals("mimo_default")) return DEFAULT_QWEN_VOICE;
        if (v.startsWith("longan") || v.startsWith("loong") || v.startsWith("xunanchuan")
            || v.startsWith("qwen-audio")) {
            return v;
        }
        if (v.startsWith("female")) return QWEN_FEMALE_VOICE;
        if (v.startsWith("male")) return QWEN_MALE_VOICE;
        return DEFAULT_QWEN_VOICE;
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

                    // 阿里云 qwen-audio-tts：output.audio.url（需下载）或 output.audio.data（base64）
                    JSONObject output = json.optJSONObject("output");
                    if (output != null) {
                        JSONObject audioObj = output.optJSONObject("audio");
                        if (audioObj != null) {
                            String url = audioObj.optString("url", "");
                            if (!url.isEmpty()) {
                                return downloadAudio(url);
                            }
                            String data = audioObj.optString("data", "");
                            if (!data.isEmpty()) {
                                return java.util.Base64.getDecoder().decode(data);
                            }
                        }
                    }

                    // OpenAI 兼容 chat/completions 音频响应：choices[0].message.audio.data（base64）/ audio.url
                    org.json.JSONArray choices = json.optJSONArray("choices");
                    if (choices != null && choices.length() > 0) {
                        JSONObject choice = choices.optJSONObject(0);
                        JSONObject msg = choice != null ? choice.optJSONObject("message") : null;
                        JSONObject audioObj = msg != null ? msg.optJSONObject("audio") : null;
                        if (audioObj != null) {
                            String data = audioObj.optString("data", "");
                            if (!data.isEmpty()) {
                                return java.util.Base64.getDecoder().decode(data);
                            }
                            String audioUrl = audioObj.optString("url", "");
                            if (!audioUrl.isEmpty()) {
                                return downloadAudio(audioUrl);
                            }
                        }
                    }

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
                } catch (TTSException downloadEx) {
                    throw downloadEx;
                } catch (Exception parseEx) {
                    // JSON 解析失败，降级返回原始字节
                }
            }

            return rawBytes;
        } catch (TTSException e) {
            throw e;
        } catch (Exception e) {
            throw new TTSException("TTS 响应处理失败: " + e.getMessage());
        }
    }

    /**
     * 下载 TTS 返回的音频 URL。
     * 阿里云 OSS 给出的地址可能是 http，Android 9+ 默认禁止明文流量，统一升级为 https。
     */
    private byte[] downloadAudio(String url) throws TTSException {
        String httpsUrl = url.startsWith("http://")
            ? "https://" + url.substring("http://".length())
            : url;
        Request req = new Request.Builder().url(httpsUrl).get().build();
        try (Response resp = httpClient.newCall(req).execute()) {
            if (!resp.isSuccessful()) {
                throw new TTSException("TTS 音频下载失败 (HTTP " + resp.code() + ")");
            }
            ResponseBody body = resp.body();
            if (body == null) {
                throw new TTSException("TTS 音频下载为空");
            }
            byte[] bytes = body.bytes();
            if (bytes.length == 0) {
                throw new TTSException("TTS 音频下载为空");
            }
            return bytes;
        } catch (TTSException e) {
            throw e;
        } catch (Exception e) {
            throw new TTSException("TTS 音频下载失败: " + e.getMessage());
        }
    }
}

class TTSException extends Exception {
    public TTSException(String message) { super(message); }
    public TTSException(String message, Throwable cause) { super(message, cause); }
}
