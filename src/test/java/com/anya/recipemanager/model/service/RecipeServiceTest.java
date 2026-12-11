package com.anya.recipemanager.model.service;

import com.anya.recipemanager.model.entity.Recipe;
import com.anya.recipemanager.model.entity.RecipeItem;
import com.anya.recipemanager.model.repository.RecipeRepository;
import com.anya.recipemanager.model.strategy.ByFewestMissingStrategy;
import com.anya.recipemanager.model.strategy.ByPercentStrategy;
import com.anya.recipemanager.model.strategy.RankingStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RecipeServiceTest {
    private InMemoryRecipeRepository repository;
    private RecipeService service;

    @BeforeEach
    void setUp() {
        repository = new InMemoryRecipeRepository();
        service = new RecipeService(repository, new IngredientNameNormalizer(), new MatchCalculator());
    }

    @Test
    void shouldCreateFindUpdateAndDeleteRecipe() {
        Recipe created = service.createRecipe(Recipe.builder()
                .title("Soup")
                .instruction("Boil water")
                .items(List.of(new RecipeItem("Potato", 2, "pcs")))
                .build());

        assertTrue(service.getRecipeById(created.getId()).isPresent());
        assertEquals(1, service.getAllRecipes().size());

        Recipe updated = service.updateRecipe(created.getId(), Recipe.builder()
                .title("Updated soup")
                .instruction("Cook 40 min")
                .items(List.of(new RecipeItem("Potato", 3, "pcs")))
                .build());

        assertEquals("Updated soup", updated.getTitle());
        assertEquals("Cook 40 min", updated.getInstruction());

        service.deleteRecipe(created.getId());
        assertTrue(service.getRecipeById(created.getId()).isEmpty());
    }

    @Test
    void shouldRejectBlankRecipeTitle() {
        Recipe invalid = Recipe.builder()
                .title("   ")
                .instruction("Cook")
                .items(List.of(new RecipeItem("Salt", 1, "g")))
                .build();

        assertThrows(IllegalArgumentException.class, () -> service.createRecipe(invalid));
    }

    @Test
    void shouldRankMatchingRecipesWithBothStrategies() {
        service.createRecipe(Recipe.builder()
                .title("Recipe A")
                .items(List.of(
                        new RecipeItem("Egg", 2, "pcs"),
                        new RecipeItem("Milk", 50, "g")
                ))
                .build());

        service.createRecipe(Recipe.builder()
                .title("Recipe B")
                .items(List.of(
                        new RecipeItem("Egg", 2, "pcs"),
                        new RecipeItem("Milk", 50, "g"),
                        new RecipeItem("Flour", 1, "pc"),
                        new RecipeItem("Sugar", 1, "pc")
                ))
                .build());

        List<RankingStrategy.RankedRecipe> byPercent =
                service.findMatchingRecipes(List.of("Egg", "Milk"), new ByPercentStrategy());
        assertEquals("Recipe A", byPercent.get(0).recipe().getTitle());
        assertEquals(100.0, byPercent.get(0).matchResult().matchPercentage(), 0.01);

        List<RankingStrategy.RankedRecipe> byFewestMissing =
                service.findMatchingRecipes(List.of("Egg", "Milk"), new ByFewestMissingStrategy());
        assertEquals("Recipe A", byFewestMissing.get(0).recipe().getTitle());
        assertEquals(0, byFewestMissing.get(0).matchResult().missingIngredients().size());
    }

    @Test
    void shouldUseDefaultStrategyAndIgnoreUnknownIngredients() {
        service.createRecipe(Recipe.builder()
                .title("Salad")
                .items(List.of(
                        new RecipeItem("Egg", 2, "pcs"),
                        new RecipeItem("Cheese", 100, "g")
                ))
                .build());

        List<RankingStrategy.RankedRecipe> result =
                service.findMatchingRecipes(List.of("Egg", "  Cheese  ", "Butter"));

        assertEquals(1, result.size());
        assertEquals("Salad", result.get(0).recipe().getTitle());
        assertEquals(100.0, result.get(0).matchResult().matchPercentage(), 0.01);
        assertTrue(result.get(0).matchResult().missingIngredients().isEmpty());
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
