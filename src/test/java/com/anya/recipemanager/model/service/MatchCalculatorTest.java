package com.anya.recipemanager.model.service;

import com.anya.recipemanager.model.entity.Recipe;
import com.anya.recipemanager.model.entity.RecipeItem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class MatchCalculatorTest {
    private final MatchCalculator calculator = new MatchCalculator();

    @Test
    void shouldReturnZeroPercentWhenNoIngredientsMatch() {
        Recipe recipe = Recipe.builder()
                .title("Salad")
                .items(List.of(
                        new RecipeItem("Carrot", 2, "pcs"),
                        new RecipeItem("Cabbage", 100, "g")
                ))
                .build();

        MatchCalculator.MatchResult result = calculator.calculate(recipe, List.of("Kefir", "Rice"));

        assertEquals(0.0, result.matchPercentage(), 0.01);
        assertEquals(List.of("Carrot", "Cabbage"), result.missingIngredients());
    }

    @Test
    void shouldReturnHundredPercentWhenAllIngredientsAvailable() {
        Recipe recipe = Recipe.builder()
                .title("Omelette")
                .items(List.of(
                        new RecipeItem("egg", 2, "pcs"),
                        new RecipeItem("milk", 20, "ml")
                ))
                .build();

        MatchCalculator.MatchResult result = calculator.calculate(recipe, Set.of("Egg", "MILK"));

        assertEquals(100.0, result.matchPercentage(), 0.01);
        assertTrue(result.missingIngredients().isEmpty());
    }

    @Test
    void shouldHandleEmptyRecipeGracefully() {
        Recipe recipe = Recipe.builder()
                .title("Empty recipe")
                .items(List.of())
                .build();

        MatchCalculator.MatchResult result = calculator.calculate(recipe, List.of("Egg"));

        assertEquals(0.0, result.matchPercentage(), 0.01);
        assertTrue(result.missingIngredients().isEmpty());
    }

    @Test
    void shouldIgnoreExtraIngredientsInFridge() {
        Recipe recipe = Recipe.builder()
                .title("Sandwich")
                .items(List.of(
                        new RecipeItem("Tomato", 1, "pcs"),
                        new RecipeItem("Cucumber", 1, "pcs")
                ))
                .build();

        MatchCalculator.MatchResult result = calculator.calculate(
                recipe,
                List.of("Tomato", "Sour cream", "Cheese", "Onion")
        );

        assertEquals(50.0, result.matchPercentage(), 0.01);
        assertEquals(List.of("Cucumber"), result.missingIngredients());
    }

}
