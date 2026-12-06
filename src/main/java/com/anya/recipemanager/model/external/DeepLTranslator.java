package com.anya.recipemanager.model.external;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class DeepLTranslator {
    public static final String ENV_API_KEY = "DEEPL_API_KEY";
    private static final String DEFAULT_API_URL = "https://api-free.deepl.com/v2/translate";

    private final HttpClient httpClient;
    private final String apiKey;
    private final String apiUrl;

    public DeepLTranslator() {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
                System.getenv(ENV_API_KEY),
                System.getenv().getOrDefault("DEEPL_API_URL", DEFAULT_API_URL));
    }

    public DeepLTranslator(HttpClient httpClient, String apiKey, String apiUrl) {
        this.httpClient = httpClient;
        this.apiKey = apiKey;
        this.apiUrl = apiUrl == null || apiUrl.isBlank() ? DEFAULT_API_URL : apiUrl;
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    public String translate(String text, String sourceLang, String targetLang) {
        if (text == null || text.isBlank()) {
            return text;
        }
        List<String> result = translateBatch(List.of(text), sourceLang, targetLang);
        return result.isEmpty() ? text : result.get(0);
    }

    public List<String> translateBatch(List<String> texts, String sourceLang, String targetLang) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Environment variable " + ENV_API_KEY + " is not set");
        }

        JsonObject payload = new JsonObject();
        JsonArray textArray = new JsonArray();
        for (String text : texts) {
            textArray.add(text == null ? "" : text);
        }
        payload.add("text", textArray);
        payload.addProperty("source_lang", sourceLang);
        payload.addProperty("target_lang", targetLang);

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(apiUrl))
                    .timeout(Duration.ofSeconds(30))
                    .header("Authorization", "DeepL-Auth-Key " + apiKey)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new RuntimeException("DeepL request failed with status " + response.statusCode() + ": " + response.body());
            }
            return parseTranslations(response.body());
        } catch (IOException e) {
            throw new RuntimeException("Failed to call DeepL: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("DeepL request interrupted", e);
        }
    }

    List<String> parseTranslations(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonArray translations = root.getAsJsonArray("translations");
        List<String> result = new ArrayList<>();
        if (translations == null) {
            return result;
        }
        for (int i = 0; i < translations.size(); i++) {
            JsonObject item = translations.get(i).getAsJsonObject();
            result.add(item.get("text").getAsString());
        }
        return result;
    }
}
