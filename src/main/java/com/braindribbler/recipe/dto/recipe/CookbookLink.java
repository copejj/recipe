package com.braindribbler.recipe.dto.recipe;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record CookbookLink(UUID publicId, String title) {

    public static List<CookbookLink> parseSerialized(String raw) {
        if (raw == null || raw.isBlank()) {
            return Collections.emptyList();
        }
        return Arrays.stream(raw.split("\\|\\|"))
                .map(entry -> entry.split("::", 2))
                .filter(parts -> parts.length == 2 && !parts[0].isBlank() && !parts[1].isBlank())
                .map(parts -> {
                    try {
                        return new CookbookLink(UUID.fromString(parts[0].trim()), parts[1].trim());
                    } catch (IllegalArgumentException e) {
                        return null;
                    }
                })
                .filter(Objects::nonNull)
                .toList();
    }
}
