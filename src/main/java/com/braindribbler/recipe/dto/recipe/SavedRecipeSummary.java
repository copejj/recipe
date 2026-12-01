package com.braindribbler.recipe.dto.recipe;

import java.time.OffsetDateTime;
import java.util.List;

public record SavedRecipeSummary(
    Integer recipeId,
    String title,
    String authorName,
    List<CookbookLink> cookbooks,
    OffsetDateTime createdAt
) {
    public SavedRecipeSummary(
            Integer recipeId,
            String title,
            String authorName,
            String serializedCookbooks,
            OffsetDateTime createdAt) {
        this(recipeId, title, authorName, CookbookLink.parseSerialized(serializedCookbooks), createdAt);
    }
}
