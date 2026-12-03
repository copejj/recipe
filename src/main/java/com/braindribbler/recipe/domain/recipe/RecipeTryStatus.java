package com.braindribbler.recipe.domain.recipe;

public enum RecipeTryStatus {
    TRY_AGAIN("Try Again"),
    HAVENT_TRIED("Haven't Tried"),
    NOT_AGAIN("Not Again");

    private final String label;

    RecipeTryStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static RecipeTryStatus fromString(String value) {
        if (value == null || value.isBlank()) {
            return HAVENT_TRIED;
        }
        try {
            return RecipeTryStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return HAVENT_TRIED;
        }
    }
}
