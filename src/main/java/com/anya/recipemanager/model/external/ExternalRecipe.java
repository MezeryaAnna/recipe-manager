package com.anya.recipemanager.model.external;

import java.util.List;

public record ExternalRecipe(
        String externalId,
        String title,
        String instruction,
        String imageUrl,
        List<ExternalIngredient> ingredients
) {
    public record ExternalIngredient(String name, String measure) {
    }
}
