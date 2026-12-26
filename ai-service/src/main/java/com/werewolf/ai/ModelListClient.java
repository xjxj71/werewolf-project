package com.werewolf.ai;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 模型列表客户端
 * 通过 OpenAI 兼容的 GET {base}/models 获取可用模型 ID，供设置页下拉选择
 */
public class ModelListClient {

    private final OkHttpClient httpClient;

    public ModelListClient() {
        okhttp3.Dispatcher dispatcher = new okhttp3.Dispatcher();
        dispatcher.setMaxRequests(16);
        dispatcher.setMaxRequestsPerHost(8);
        this.httpClient = new OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build();
    }

    /**
     * 获取模型 ID 列表
     *
     * @param apiUrl 设置页填写的 LLM 或 TTS 接口地址（自动推导为 .../models）
     * @param apiKey API Key
     * @return 去重后的模型 ID 列表
     */
    public List<String> fetchModels(String apiUrl, String apiKey) throws LLMException {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new LLMException("请先填写 API Key", 0, "config_error");
        }
        String modelsUrl = ApiConfig.toModelsUrl(apiUrl);
        if (modelsUrl.equals("/models")) {
            throw new LLMException("请先填写 API 地址", 0, "config_error");
        }
        Request request = new Request.Builder()
            .url(modelsUrl)
            .addHeader("Authorization", "Bearer " + apiKey.trim())
            .get()
            .build();

        try (Response resp = httpClient.newCall(request).execute()) {
            ResponseBody body = resp.body();
            String text = body != null ? body.string() : "";
            if (!resp.isSuccessful()) {
                throw new LLMException("获取模型列表失败 (HTTP " + resp.code() + "): "
                    + text.substring(0, Math.min(200, text.length())), resp.code(), "api_error");
            }
            return parseModels(text);
        } catch (LLMException e) {
            throw e;
        } catch (Exception e) {
            String msg = e.getMessage() != null ? e.getMessage() : "未知网络错误";
            throw new LLMException("获取模型列表失败: " + msg, 0, "network_error");
        }
    }

    private List<String> parseModels(String text) throws LLMException {
        Set<String> ids = new LinkedHashSet<>();
        try {
            String t = text.trim();
            if (t.startsWith("[")) {
                collectFromArray(new JSONArray(t), ids);
            } else {
                JSONObject root = new JSONObject(t);
                JSONArray data = root.optJSONArray("data");
                if (data == null) data = root.optJSONArray("models");
                if (data != null) collectFromArray(data, ids);
            }
        } catch (Exception e) {
            throw new LLMException("解析模型列表失败: " + e.getMessage(), 0, "parse_error");
        }
        if (ids.isEmpty()) {
            throw new LLMException("模型列表为空", 0, "parse_error");
        }
        return new ArrayList<>(ids);
    }

    private void collectFromArray(JSONArray arr, Set<String> ids) {
        for (int i = 0; i < arr.length(); i++) {
            Object o = arr.opt(i);
            if (o instanceof String) {
                String s = ((String) o).trim();
                if (!s.isEmpty()) ids.add(s);
            } else if (o instanceof JSONObject) {
                JSONObject obj = (JSONObject) o;
                String id = obj.optString("id", "");
                if (id.isEmpty()) id = obj.optString("model", "");
                if (!id.isEmpty()) ids.add(id.trim());
            }
        }
    }

    public void close() {
        httpClient.dispatcher().executorService().shutdown();
        httpClient.connectionPool().evictAll();
    }
}
