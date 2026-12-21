package com.github.daoyou.simplestbook;

import android.util.Log;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class AutoCategoryClient {

    private static final String TAG = "AutoCategory";
    static final String DECISIONS_MODEL = "gpt-6-luna";
    static final String DEFAULT_API_URL = "https://api.openai.com/v1/decisions";

    static boolean isDecisionsEndpoint(String url) {
        return url != null && url.trim().replaceAll("/+$", "").endsWith("/decisions");
    }
    private AutoCategoryClient() {
    }

    public static String requestAutoCategory(String apiKey, String apiUrl, String model,
                                             int amount, String note, List<String> options) {
        if (options == null || options.isEmpty()
                || apiKey == null || apiKey.trim().isEmpty()
                || apiUrl == null || apiUrl.trim().isEmpty()
                || model == null || model.trim().isEmpty()) {
            Log.d(TAG, "Missing api info or options");
            return null;
        }
        String endpoint = normalizeApiUrl(apiUrl);
        if (isDecisionsEndpoint(endpoint)) model = DECISIONS_MODEL;
        String token = normalizeToken(apiKey);
        if (token.isEmpty()) {
            Log.d(TAG, "Missing token after normalization");
            return null;
        }
        try {
            Log.d(TAG, "Selected model=" + model.trim());
            Response response = requestOnce(endpoint, token, model.trim(), amount, note, options);
            if (response.isSuccessful()) {
                return isDecisionsEndpoint(endpoint)
                        ? parseDecision(response.body, options)
                        : parseCategoryFromResponse(response.body, options);
            }
            logFailure(response);
            return null;
        } catch (Exception e) {
            Log.d(TAG, "Request failed: " + e.getMessage());
            return null;
        }
    }

    private static String normalizeToken(String apiKey) {
        String trimmed = apiKey == null ? "" : apiKey.trim();
        if (trimmed.startsWith("Bearer ")) {
            return trimmed.substring("Bearer ".length()).trim();
        }
        if (trimmed.startsWith("token ")) {
            return trimmed.substring("token ".length()).trim();
        }
        return trimmed;
    }

    static List<String> fetchModels(String apiKey, String apiUrl) throws Exception {
        String token = normalizeToken(apiKey);
        if (token.isEmpty()) {
            throw new IllegalArgumentException("API Key 不可空白");
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(modelsEndpoint(apiUrl)).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            if (apiUrl != null && apiUrl.contains("models.github.ai")) {
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                connection.setRequestProperty("X-GitHub-Api-Version", "2026-03-10");
            } else {
                connection.setRequestProperty("Accept", "application/json");
            }
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setRequestProperty("User-Agent", "SimplestBookAndroid");
            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String response = stream == null ? "" : readAll(stream);
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("取得模型失敗 (HTTP " + code + ")");
            }
            List<String> models = parseModelIds(response);
            if (models.isEmpty()) {
                throw new IllegalStateException("端點沒有回傳可用模型");
            }
            Collections.sort(models, String.CASE_INSENSITIVE_ORDER);
            return models;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String modelsEndpoint(String apiUrl) {
        String endpoint = apiUrl == null ? "" : apiUrl.trim();
        while (endpoint.endsWith("/")) {
            endpoint = endpoint.substring(0, endpoint.length() - 1);
        }
        if (endpoint.contains("models.github.ai")) {
            return "https://models.github.ai/catalog/models";
        }
        if (endpoint.endsWith("/chat/completions")) {
            return endpoint.substring(0, endpoint.length() - "/chat/completions".length()) + "/models";
        }
        if (endpoint.endsWith("/decisions")) {
            return endpoint.substring(0, endpoint.length() - "/decisions".length()) + "/models";
        }
        if (endpoint.endsWith("/responses")) {
            return endpoint.substring(0, endpoint.length() - "/responses".length()) + "/models";
        }
        if (endpoint.endsWith("/v1")) {
            return endpoint + "/models";
        }
        return endpoint + "/v1/models";
    }

    private static List<String> parseModelIds(String response) {
        List<String> result = new ArrayList<>();
        JsonElement root = JsonParser.parseString(response);
        JsonArray models;
        if (root.isJsonArray()) {
            models = root.getAsJsonArray();
        } else if (root.isJsonObject() && root.getAsJsonObject().has("data")
                && root.getAsJsonObject().get("data").isJsonArray()) {
            models = root.getAsJsonObject().getAsJsonArray("data");
        } else {
            return result;
        }
        for (JsonElement item : models) {
            if (item.isJsonObject() && item.getAsJsonObject().has("id")) {
                String id = item.getAsJsonObject().get("id").getAsString().trim();
                if (!id.isEmpty() && !result.contains(id)) {
                    result.add(id);
                }
            }
        }
        return result;
    }

    private static Response requestOnce(String endpoint, String token, String model, int amount, String note,
                                        List<String> options) throws Exception {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(endpoint);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(60000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "SimplestBookAndroid");
            connection.setRequestProperty("Authorization", "Bearer " + token);

            JsonObject body = new JsonObject();
            body.addProperty("model", model);
            if (isDecisionsEndpoint(endpoint)) {
                body.addProperty("input", "金額：" + amount + "，描述：" + note);
                JsonObject question = new JsonObject();
                question.addProperty("type", "choice");
                question.addProperty("name", "category");
                question.addProperty("instructions", "選擇最適合這筆記帳紀錄的類別。");
                JsonArray choices = new JsonArray();
                for (String option : options) {
                    JsonObject choice = new JsonObject();
                    choice.addProperty("value", option);
                    choices.add(choice);
                }
                question.add("choices", choices);
                JsonArray questions = new JsonArray();
                questions.add(question);
                body.add("questions", questions);
            } else {
                if (DECISIONS_MODEL.equals(model)) {
                    body.addProperty("reasoning_effort", "none");
                }

                JsonArray messages = new JsonArray();
                JsonObject systemMessage = new JsonObject();
                systemMessage.addProperty("role", "developer");
                systemMessage.addProperty("content", "你是一個記帳助手，請從提供的類別中選出最合適的一個。只輸出 JSON。");
                messages.add(systemMessage);

                StringBuilder optionsText = new StringBuilder();
                for (int i = 0; i < options.size(); i++) {
                    if (i > 0) optionsText.append("、");
                    optionsText.append(options.get(i));
                }
                JsonObject userMessage = new JsonObject();
                userMessage.addProperty("role", "user");
                userMessage.addProperty("content", "金額：" + amount + "，描述：" + note
                        + "。可選類別：" + optionsText
                        + "。請輸出 {\"category\":\"類別名稱\"}，只能使用可選類別的其中之一。");
                messages.add(userMessage);
                body.add("messages", messages);
            }

            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(payload.length);
            try (OutputStream os = connection.getOutputStream()) {
                os.write(payload);
            }

            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
            if (stream == null) {
                Log.d(TAG, "Empty response stream, code=" + code);
                return new Response(code, "");
            }
            String response = readAll(stream);
            Log.d(TAG, "Response code=" + code + ", length=" + response.length());
            if (code >= 400) {
                Log.d(TAG, "Response body=" + response);
            }
            return new Response(code, response);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static void logFailure(Response response) {
        Log.d(TAG, "Request failed, code=" + response.code);
    }

    private static class Response {
        final int code;
        final String body;

        Response(int code, String body) {
            this.code = code;
            this.body = body;
        }

        boolean isSuccessful() {
            return code >= 200 && code < 300;
        }
    }

    private static String normalizeApiUrl(String apiUrl) {
        String trimmed = apiUrl == null ? "" : apiUrl.trim();
        if (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        if (isDecisionsEndpoint(trimmed)) return trimmed.replaceAll("/+$", "");
        if (trimmed.endsWith("/inference/chat/completions")) {
            return trimmed;
        }
        if (trimmed.endsWith("/chat/completions") || trimmed.endsWith("/responses")) {
            return trimmed;
        }
        if (trimmed.endsWith("/v1")) {
            return trimmed + "/chat/completions";
        }
        if (trimmed.contains("/v1/")) {
            return trimmed + "/chat/completions";
        }
        return trimmed + "/v1/chat/completions";
    }

    static String parseDecision(String response, List<String> options) {
        try {
            JsonArray answers = JsonParser.parseString(response).getAsJsonObject().getAsJsonArray("answers");
            for (JsonElement item : answers) {
                JsonObject answer = item.getAsJsonObject();
                if ("category".equals(answer.get("name").getAsString())
                        && "choice".equals(answer.get("type").getAsString())) {
                    String choice = answer.get("choice").getAsString();
                    return options.contains(choice) ? choice : null;
                }
            }
        } catch (Exception e) {
            Log.d(TAG, "Decision parse failed: " + e.getMessage());
        }
        return null;
    }

    private static String parseCategoryFromResponse(String response, List<String> options) {
        if (response == null || response.trim().isEmpty()) {
            return null;
        }
        try {
            JsonElement rootElement = JsonParser.parseString(response);
            if (rootElement.isJsonObject()) {
                JsonObject root = rootElement.getAsJsonObject();
                if (root.has("choices") && root.get("choices").isJsonArray()) {
                    JsonArray choices = root.getAsJsonArray("choices");
                    if (choices.size() > 0) {
                        JsonObject choice = choices.get(0).getAsJsonObject();
                        String content = "";
                        if (choice.has("message") && choice.get("message").isJsonObject()) {
                            JsonObject message = choice.getAsJsonObject("message");
                            if (message.has("content")) {
                                content = message.get("content").getAsString();
                            }
                        } else if (choice.has("text")) {
                            content = choice.get("text").getAsString();
                        }
                        String parsed = extractCategoryFromContent(content, options);
                        if (parsed != null) return parsed;
                    }
                }
                if (root.has("output") && root.get("output").isJsonArray()) {
                    JsonArray output = root.getAsJsonArray("output");
                    for (int i = 0; i < output.size(); i++) {
                        JsonObject item = output.get(i).isJsonObject() ? output.get(i).getAsJsonObject() : null;
                        if (item == null || !item.has("content") || !item.get("content").isJsonArray()) {
                            continue;
                        }
                        JsonArray content = item.getAsJsonArray("content");
                        for (int j = 0; j < content.size(); j++) {
                            JsonObject part = content.get(j).isJsonObject() ? content.get(j).getAsJsonObject() : null;
                            if (part == null) continue;
                            String text = part.has("text") ? part.get("text").getAsString() : "";
                            String parsed = extractCategoryFromContent(text, options);
                            if (parsed != null) return parsed;
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.d(TAG, "Parse failed: " + e.getMessage());
        }
        return null;
    }

    private static String extractCategoryFromContent(String content, List<String> options) {
        if (content == null) {
            return null;
        }
        String trimmed = content.trim();
        if (!trimmed.isEmpty()) {
            try {
                JsonElement parsed = JsonParser.parseString(trimmed);
                JsonObject obj = parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
                String candidate = obj != null && obj.has("category") ? obj.get("category").getAsString().trim() : "";
                if (!candidate.isEmpty()) {
                    for (String option : options) {
                        if (option.equals(candidate)) {
                            return option;
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            int start = trimmed.indexOf('{');
            int end = trimmed.lastIndexOf('}');
            if (start >= 0 && end > start) {
                try {
                    JsonElement parsed = JsonParser.parseString(trimmed.substring(start, end + 1));
                    JsonObject obj = parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
                    String candidate = obj != null && obj.has("category") ? obj.get("category").getAsString().trim() : "";
                    if (!candidate.isEmpty()) {
                        for (String option : options) {
                            if (option.equals(candidate)) {
                                return option;
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            for (String option : options) {
                if (trimmed.equals(option)) {
                    return option;
                }
            }
        }
        return null;
    }

    private static String readAll(InputStream stream) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }
}
