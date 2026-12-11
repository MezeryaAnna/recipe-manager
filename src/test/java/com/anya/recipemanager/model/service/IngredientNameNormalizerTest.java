package com.anya.recipemanager.model.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

public class IngredientNameNormalizerTest {
    private final IngredientNameNormalizer normalizer = new IngredientNameNormalizer();

    @Test
    void shouldNormalizeCaseAndTrimSpaces() {
        assertEquals("milk", normalizer.normalize("  MILK  "));
        assertEquals("milk", normalizer.normalize("milk"));
    }

    @Test
    void shouldCollapseMultipleInnerSpaces() {
        assertEquals("green onion", normalizer.normalize("  Green    Onion  "));
    }

    @Test
    void shouldReturnEmptyStringForNullOrBlank() {
        assertEquals("", normalizer.normalize(null));
        assertEquals("", normalizer.normalize(""));
        assertEquals("", normalizer.normalize("    "));
    }
}
