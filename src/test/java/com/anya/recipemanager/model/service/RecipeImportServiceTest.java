package com.anya.recipemanager.model.service;

import com.anya.recipemanager.model.entity.Recipe;
import com.anya.recipemanager.model.entity.RecipeItem;
import com.anya.recipemanager.model.external.DeepLTranslator;
import com.anya.recipemanager.model.external.ExternalRecipe;
import com.anya.recipemanager.model.external.TheMealDbClient;
import com.anya.recipemanager.model.repository.ImportedRecipeRepository;
import com.anya.recipemanager.model.repository.RecipeRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeImportServiceTest {

    @Test
    void shouldParseMeasuresAndFallbackToDefaultUnit() {
        RecipeImportService service = newService(new FakeTheMealDbClient(), new FakeTranslator(), new InMemoryRecipeRepository(), new InMemoryImportedRecipeRepository());

        RecipeImportService.ParsedMeasure grams = service.parseMeasure("200 g");
        RecipeImportService.ParsedMeasure fraction = service.parseMeasure("1/2 cup");
        RecipeImportService.ParsedMeasure mixed = service.parseMeasure("1 1/2 tsp");
        RecipeImportService.ParsedMeasure empty = service.parseMeasure("");
        RecipeImportService.ParsedMeasure plain = service.parseMeasure("2");

        assertEquals(new BigDecimal("200"), grams.amount());
        assertEquals("g", grams.unit());

        assertEquals(new BigDecimal("0.50"), fraction.amount());
        assertEquals("cup", fraction.unit());

        assertEquals(new BigDecimal("1.50"), mixed.amount());
        assertEquals("tsp", mixed.unit());

        assertEquals(BigDecimal.ONE, empty.amount());
        assertEquals("за смаком", empty.unit());

        assertEquals(new BigDecimal("2"), plain.amount());
        assertEquals("шт", plain.unit());
    }

    @Test
    void shouldUseCachedLocalRecipeWithoutCallingExternalApis() {
        InMemoryRecipeRepository recipeRepository = new InMemoryRecipeRepository();
        Recipe existing = recipeRepository.save(Recipe.builder()
                .title("Локальний рецепт")
                .instruction("...")
                .items(List.of(new RecipeItem("Яйце", BigDecimal.ONE, "шт")))
                .build());

        InMemoryImportedRecipeRepository mappingRepository = new InMemoryImportedRecipeRepository();
        mappingRepository.saveMapping(RecipeImportService.SOURCE_THEMEALDB, "123", existing.getId());

        CountingTheMealDbClient mealDbClient = new CountingTheMealDbClient();
        CountingTranslator translator = new CountingTranslator();
        RecipeImportService service = newService(mealDbClient, translator, recipeRepository, mappingRepository);

        Recipe result = service.importFromTheMealDb("123");

        assertEquals(existing.getId(), result.getId());
        assertEquals(0, mealDbClient.lookupCalls);
        assertEquals(0, translator.translateCalls);
    }

    @Test
    void shouldMapAndTranslateImportedRecipe() {
        InMemoryRecipeRepository recipeRepository = new InMemoryRecipeRepository();
        InMemoryImportedRecipeRepository mappingRepository = new InMemoryImportedRecipeRepository();
        FakeTheMealDbClient mealDbClient = new FakeTheMealDbClient();
        FakeTranslator translator = new FakeTranslator();
        RecipeImportService service = newService(mealDbClient, translator, recipeRepository, mappingRepository);

        Recipe imported = service.importFromTheMealDb("777");

        assertEquals("Омлет", imported.getTitle());
        assertEquals("Збийте яйця і смажте.", imported.getInstruction());
        assertEquals(2, imported.getItems().size());
        assertEquals("Яйце", imported.getItems().get(0).getIngredientName());
        assertEquals(new BigDecimal("2"), imported.getItems().get(0).getAmount());
        assertEquals("шт", imported.getItems().get(0).getUnit());
        assertTrue(mappingRepository.findLocalRecipeId(RecipeImportService.SOURCE_THEMEALDB, "777").isPresent());
    }

    private RecipeImportService newService(TheMealDbClient mealDbClient,
                                           DeepLTranslator translator,
                                           RecipeRepository recipeRepository,
                                           ImportedRecipeRepository importedRecipeRepository) {
        RecipeService recipeService = new RecipeService(recipeRepository, new IngredientNameNormalizer(), new MatchCalculator());
        return new RecipeImportService(mealDbClient, translator, recipeService, importedRecipeRepository);
    }

    private static class FakeTheMealDbClient extends TheMealDbClient {
        @Override
        public ExternalRecipe lookupById(String id) {
            return new ExternalRecipe(
                    id,
                    "Omelette",
                    "Beat eggs and fry.",
                    "https://example.com/omelette.jpg",
                    List.of(
                            new ExternalRecipe.ExternalIngredient("Egg", "2"),
                            new ExternalRecipe.ExternalIngredient("Milk", "100 ml")
                    )
            );
        }
    }

    private static class CountingTheMealDbClient extends TheMealDbClient {
        int lookupCalls;

        @Override
        public ExternalRecipe lookupById(String id) {
            lookupCalls++;
            return super.lookupById(id);
        }
    }

    private static class FakeTranslator extends DeepLTranslator {
        FakeTranslator() {
            super(null, "test-key", "http://localhost");
        }

        @Override
        public String translate(String text, String sourceLang, String targetLang) {
            return switch (text) {
                case "Omelette" -> "Омлет";
                case "Beat eggs and fry." -> "Збийте яйця і смажте.";
                case "Egg" -> "Яйце";
                case "Milk" -> "Молоко";
                default -> text;
            };
        }

        @Override
        public List<String> translateBatch(List<String> texts, String sourceLang, String targetLang) {
            return texts.stream().map(t -> translate(t, sourceLang, targetLang)).toList();
        }
    }

    private static class CountingTranslator extends DeepLTranslator {
        int translateCalls;

        CountingTranslator() {
            super(null, "test-key", "http://localhost");
        }

        @Override
        public String translate(String text, String sourceLang, String targetLang) {
            translateCalls++;
            return text;
        }

        @Override
        public List<String> translateBatch(List<String> texts, String sourceLang, String targetLang) {
            translateCalls++;
            return texts;
        }
    }

    private static final class InMemoryImportedRecipeRepository implements ImportedRecipeRepository {
        private final Map<String, Long> storage = new LinkedHashMap<>();

        @Override
        public Optional<Long> findLocalRecipeId(String source, String externalId) {
            return Optional.ofNullable(storage.get(source + "|" + externalId));
        }

        @Override
        public void saveMapping(String source, String externalId, long localRecipeId) {
            storage.put(source + "|" + externalId, localRecipeId);
        }
    }

    private static final class InMemoryRecipeRepository implements RecipeRepository {
        private final Map<Long, Recipe> storage = new LinkedHashMap<>();
        private final AtomicLong seq = new AtomicLong(1);

        @Override
        public Recipe save(Recipe recipe) {
            long id = recipe.getId() != null ? recipe.getId() : seq.getAndIncrement();
            Recipe copy = Recipe.builder()
                    .id(id)
                    .title(recipe.getTitle())
                    .instruction(recipe.getInstruction())
                    .items(recipe.getItems())
                    .build();
            storage.put(id, copy);
            return copy;
        }

        @Override
        public Optional<Recipe> findById(long id) {
            return Optional.ofNullable(storage.get(id));
        }

        @Override
        public List<Recipe> findAll() {
            return new ArrayList<>(storage.values());
        }

        @Override
        public void deleteById(long id) {
            storage.remove(id);
        }
    }
}
