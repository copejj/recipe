package com.braindribbler.recipe.domain.mealplan;

public enum RecurrenceType {
    NONE("One-time"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    BIWEEKLY("Biweekly"),
    MONTHLY("Monthly");

    private final String label;

    RecurrenceType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
