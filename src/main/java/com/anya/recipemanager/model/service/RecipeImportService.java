package com.anya.recipemanager.model.service;

import com.anya.recipemanager.model.entity.Recipe;
import com.anya.recipemanager.model.entity.RecipeItem;
import com.anya.recipemanager.model.external.DeepLTranslator;
import com.anya.recipemanager.model.external.ExternalRecipe;
import com.anya.recipemanager.model.external.TheMealDbClient;
import com.anya.recipemanager.model.repository.ImportedRecipeRepository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class RecipeImportService {
    public static final String SOURCE_THEMEALDB = "themealdb";

    private static final Pattern AMOUNT_PATTERN = Pattern.compile("^\\s*(\\d+\\s+\\d+/\\d+|\\d+/\\d+|\\d+(?:[.,]\\d+)?)\\s*(.*)$");

    private final TheMealDbClient mealDbClient;
    private final DeepLTranslator translator;
    private final RecipeService recipeService;
    private final ImportedRecipeRepository importedRecipeRepository;

    public RecipeImportService(TheMealDbClient mealDbClient,
                               DeepLTranslator translator,
                               RecipeService recipeService,
                               ImportedRecipeRepository importedRecipeRepository) {
        this.mealDbClient = mealDbClient;
        this.translator = translator;
        this.recipeService = recipeService;
        this.importedRecipeRepository = importedRecipeRepository;
    }

    public List<ExternalRecipe> searchExternalRecipes(String query, boolean ukrainianQuery) {
        String effectiveQuery = query;
        if (ukrainianQuery) {
            effectiveQuery = safeTranslate(query, "UK", "EN");
        }
        return mealDbClient.searchByName(effectiveQuery);
    }

    public List<ExternalRecipe> randomExternalRecipe() {
        return mealDbClient.random();
    }

    public boolean isTranslationConfigured() {
        return translator.isConfigured();
    }

    public Recipe importFromTheMealDb(String externalId) {
        Optional<Long> existing = importedRecipeRepository.findLocalRecipeId(SOURCE_THEMEALDB, externalId);
        if (existing.isPresent()) {
            return recipeService.getRecipeById(existing.get())
                    .orElseThrow(() -> new IllegalStateException("Cached local recipe not found: " + existing.get()));
        }

        ExternalRecipe external = mealDbClient.lookupById(externalId);
        Recipe translated = translateAndMap(external);
        Recipe saved = recipeService.createRecipe(translated);
        importedRecipeRepository.saveMapping(SOURCE_THEMEALDB, externalId, saved.getId());
        return saved;
    }

    Recipe translateAndMap(ExternalRecipe external) {
        String title = safeTranslate(external.title(), "EN", "UK");
        String instruction = safeTranslate(external.instruction(), "EN", "UK");

        List<String> ingredientNames = new ArrayList<>();
        List<String> measures = new ArrayList<>();
        for (ExternalRecipe.ExternalIngredient ingredient : external.ingredients()) {
            ingredientNames.add(ingredient.name());
            measures.add(ingredient.measure() == null ? "" : ingredient.measure());
        }
        List<String> translatedNames = safeTranslateBatch(ingredientNames, "EN", "UK");
        List<String> translatedMeasures = safeTranslateBatch(measures, "EN", "UK");

        List<RecipeItem> items = new ArrayList<>();
        for (int i = 0; i < external.ingredients().size(); i++) {
            ExternalRecipe.ExternalIngredient ingredient = external.ingredients().get(i);
            String translatedName = i < translatedNames.size() ? translatedNames.get(i) : ingredient.name();
            String translatedMeasure = i < translatedMeasures.size() ? translatedMeasures.get(i) : ingredient.measure();
            items.add(toRecipeItem(translatedName, translatedMeasure));
        }

        return Recipe.builder()
                .title(title)
                .instruction(instruction)
                .items(items)
                .build();
    }

    RecipeItem toRecipeItem(String ingredientName, String measure) {
        ParsedMeasure parsed = parseMeasure(measure);
        String safeName = (ingredientName == null || ingredientName.isBlank()) ? "Інгредієнт" : ingredientName.trim();
        String safeUnit = (parsed.unit() == null || parsed.unit().isBlank()) ? "шт" : parsed.unit().trim();
        BigDecimal safeAmount = parsed.amount() == null ? BigDecimal.ONE : parsed.amount();
        if (safeName.length() > 255) {
            safeName = safeName.substring(0, 255);
        }
        if (safeUnit.length() > 64) {
            safeUnit = safeUnit.substring(0, 64);
        }
        return new RecipeItem(safeName, safeAmount, safeUnit);
    }

    ParsedMeasure parseMeasure(String measure) {
        if (measure == null || measure.isBlank()) {
            return new ParsedMeasure(BigDecimal.ONE, "за смаком");
        }
        String normalized = measure.trim().replace(',', '.');
        Matcher matcher = AMOUNT_PATTERN.matcher(normalized);
        if (!matcher.matches()) {
            return new ParsedMeasure(BigDecimal.ONE, normalized);
        }
        BigDecimal amount = parseAmount(matcher.group(1));
        String unit = matcher.group(2).trim();
        if (unit.isEmpty()) {
            unit = "шт";
        }
        return new ParsedMeasure(amount, unit);
    }

    private BigDecimal parseAmount(String raw) {
        String value = raw.trim();
        if (value.contains(" ")) {
            String[] parts = value.split("\\s+");
            if (parts.length == 2 && parts[1].contains("/")) {
                return parseFraction(parts[0]).add(parseFraction(parts[1]));
            }
        }
        if (value.contains("/")) {
            return parseFraction(value);
        }
        return new BigDecimal(value);
    }

    private BigDecimal parseFraction(String value) {
        String[] parts = value.split("/");
        if (parts.length != 2) {
            return new BigDecimal(value);
        }
        BigDecimal numerator = new BigDecimal(parts[0].trim());
        BigDecimal denominator = new BigDecimal(parts[1].trim());
        if (denominator.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ONE;
        }
        return numerator.divide(denominator, 2, java.math.RoundingMode.HALF_UP);
    }

    private String safeTranslate(String text, String sourceLang, String targetLang) {
        try {
            return translator.translate(text, sourceLang, targetLang);
        } catch (RuntimeException e) {
            return text;
        }
    }

    private List<String> safeTranslateBatch(List<String> texts, String sourceLang, String targetLang) {
        try {
            return translator.translateBatch(texts, sourceLang, targetLang);
        } catch (RuntimeException e) {
            return texts;
        }
    }

    record ParsedMeasure(BigDecimal amount, String unit) {
    }
}
