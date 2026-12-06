package com.anya.recipemanager.model.external;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class TheMealDbClient {
    private static final String BASE_URL = "https://www.themealdb.com/api/json/v1/1";
    private static final int MAX_INGREDIENTS = 20;

    private final HttpClient httpClient;

    public TheMealDbClient() {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
    }

    public TheMealDbClient(HttpClient httpClient) {
        this.httpClient = httpClient;
    }

    public List<ExternalRecipe> searchByName(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        String encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8);
        return fetchMeals(BASE_URL + "/search.php?s=" + encoded);
    }

    public List<ExternalRecipe> random() {
        return fetchMeals(BASE_URL + "/random.php");
    }

    public ExternalRecipe lookupById(String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("External recipe id must not be blank");
        }
        String encoded = URLEncoder.encode(id.trim(), StandardCharsets.UTF_8);
        List<ExternalRecipe> meals = fetchMeals(BASE_URL + "/lookup.php?i=" + encoded);
        if (meals.isEmpty()) {
            throw new IllegalArgumentException("External recipe not found: " + id);
        }
        return meals.get(0);
    }

    private List<ExternalRecipe> fetchMeals(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .GET()
                    .header("Accept", "application/json")
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new RuntimeException("TheMealDB request failed with status " + response.statusCode());
            }
            return parseMeals(response.body());
        } catch (IOException e) {
            throw new RuntimeException("Failed to call TheMealDB: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("TheMealDB request interrupted", e);
        }
    }

    List<ExternalRecipe> parseMeals(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonElement mealsElement = root.get("meals");
        if (mealsElement == null || mealsElement.isJsonNull() || !mealsElement.isJsonArray()) {
            return List.of();
        }
        JsonArray meals = mealsElement.getAsJsonArray();
        List<ExternalRecipe> result = new ArrayList<>();
        for (JsonElement element : meals) {
            result.add(parseMeal(element.getAsJsonObject()));
        }
        return result;
    }

    private ExternalRecipe parseMeal(JsonObject meal) {
        String id = getString(meal, "idMeal");
        String title = getString(meal, "strMeal");
        String instruction = getString(meal, "strInstructions");
        String imageUrl = getString(meal, "strMealThumb");
        List<ExternalRecipe.ExternalIngredient> ingredients = new ArrayList<>();
        for (int i = 1; i <= MAX_INGREDIENTS; i++) {
            String name = getString(meal, "strIngredient" + i);
            String measure = getString(meal, "strMeasure" + i);
            if (name == null || name.isBlank()) {
                continue;
            }
            ingredients.add(new ExternalRecipe.ExternalIngredient(name.trim(), measure == null ? "" : measure.trim()));
        }
        return new ExternalRecipe(id, title, instruction, imageUrl, ingredients);
    }

    private String getString(JsonObject obj, String key) {
        JsonElement value = obj.get(key);
        if (value == null || value.isJsonNull()) {
            return null;
        }
        String text = value.getAsString();
        return text == null ? null : text.trim();
    }
}
