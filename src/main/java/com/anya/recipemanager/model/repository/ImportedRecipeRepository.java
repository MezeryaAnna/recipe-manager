package com.anya.recipemanager.model.repository;

import java.util.Optional;

public interface ImportedRecipeRepository {
    Optional<Long> findLocalRecipeId(String source, String externalId);

    void saveMapping(String source, String externalId, long localRecipeId);
}
