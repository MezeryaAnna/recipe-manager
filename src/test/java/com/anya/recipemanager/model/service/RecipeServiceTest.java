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
                .title("????")
                .instruction("???????")
                .items(List.of(new RecipeItem("?????", 2, "??")))
                .build());

        assertTrue(service.getRecipeById(created.getId()).isPresent());
        assertEquals(1, service.getAllRecipes().size());

        Recipe updated = service.updateRecipe(created.getId(), Recipe.builder()
                .title("???????? ????")
                .instruction("?????? 40 ??")
                .items(List.of(new RecipeItem("?????", 3, "??")))
                .build());

        assertEquals("???????? ????", updated.getTitle());
        assertEquals("?????? 40 ??", updated.getInstruction());

        service.deleteRecipe(created.getId());
        assertTrue(service.getRecipeById(created.getId()).isEmpty());
    }

    @Test
    void shouldRejectBlankRecipeTitle() {
        Recipe invalid = Recipe.builder()
                .title("   ")
                .instruction("????")
                .items(List.of(new RecipeItem("????", 1, "?")))
                .build();

        assertThrows(IllegalArgumentException.class, () -> service.createRecipe(invalid));
    }

    @Test
    void shouldRankMatchingRecipesWithBothStrategies() {
        service.createRecipe(Recipe.builder()
                .title("?????? ?")
                .items(List.of(
                        new RecipeItem("????", 2, "??"),
                        new RecipeItem("???", 50, "?")
                ))
                .build());

        service.createRecipe(Recipe.builder()
                .title("?????? ?")
                .items(List.of(
                        new RecipeItem("????", 2, "??"),
                        new RecipeItem("???", 50, "?"),
                        new RecipeItem("???????", 1, "??"),
                        new RecipeItem("??????", 1, "??")
                ))
                .build());

        List<RankingStrategy.RankedRecipe> byPercent =
                service.findMatchingRecipes(List.of("????", "???"), new ByPercentStrategy());
        assertEquals("?????? ?", byPercent.get(0).recipe().getTitle());
        assertEquals(100.0, byPercent.get(0).matchResult().matchPercentage(), 0.01);

        List<RankingStrategy.RankedRecipe> byFewestMissing =
                service.findMatchingRecipes(List.of("????", "???"), new ByFewestMissingStrategy());
        assertEquals("?????? ?", byFewestMissing.get(0).recipe().getTitle());
        assertEquals(0, byFewestMissing.get(0).matchResult().missingIngredients().size());
    }

    @Test
    void shouldUseDefaultStrategyAndIgnoreUnknownIngredients() {
        service.createRecipe(Recipe.builder()
                .title("?????")
                .items(List.of(
                        new RecipeItem("????", 2, "??"),
                        new RecipeItem("??????", 100, "??")
                ))
                .build());

        List<RankingStrategy.RankedRecipe> result =
                service.findMatchingRecipes(List.of("????", "  ??????  ", "???????"));

        assertEquals(1, result.size());
        assertEquals("?????", result.get(0).recipe().getTitle());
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
