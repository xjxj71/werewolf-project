package com.werewolf.ai;

import okhttp3.*;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

public class TTSClient {
    private static final MediaType JSON_TYPE = MediaType.parse("application/json; charset=utf-8");

    private final OkHttpClient httpClient;
    private final ApiConfig config;

    public TTSClient(ApiConfig config) {
        this.config = config;
        this.httpClient = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build();
    }

    public byte[] synthesize(String text, String voiceId) throws TTSException {
        org.json.JSONObject body = new org.json.JSONObject();
        body.put("model", config.getTtsModelId());
        body.put("input", text);
        body.put("voice", voiceId);

        Request request = new Request.Builder()
            .url(config.getTtsApiUrl())
            .addHeader("Authorization", "Bearer " + config.getTtsApiKey())
            .addHeader("Content-Type", "application/json")
            .post(RequestBody.create(body.toString(), JSON_TYPE))
            .build();

        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errBody = response.body() != null ? response.body().string() : "";
                throw new TTSException("TTS request failed: " + errBody);
            }
            ResponseBody respBody = response.body();
            if (respBody == null) {
                throw new TTSException("Empty response body");
            }
            return respBody.bytes();
        } catch (IOException e) {
            throw new TTSException("TTS request error: " + e.getMessage(), e);
        }
    }

    public void synthesizeAsync(String text, String voiceId, Callback callback) {
        org.json.JSONObject body = new org.json.JSONObject();
        body.put("model", config.getTtsModelId());
        body.put("input", text);
        body.put("voice", voiceId);

        Request request = new Request.Builder()
            .url(config.getTtsApiUrl())
            .addHeader("Authorization", "Bearer " + config.getTtsApiKey())
            .addHeader("Content-Type", "application/json")
            .post(RequestBody.create(body.toString(), JSON_TYPE))
            .build();

        httpClient.newCall(request).enqueue(callback);
    }
}

class TTSException extends Exception {
    public TTSException(String message) { super(message); }
    public TTSException(String message, Throwable cause) { super(message, cause); }
}
