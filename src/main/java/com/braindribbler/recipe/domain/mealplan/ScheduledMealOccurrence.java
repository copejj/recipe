package com.braindribbler.recipe.domain.mealplan;

import java.time.LocalDate;

public record ScheduledMealOccurrence(
        MealPlanRecipe entry,
        LocalDate occurrenceDate,
        boolean past,
        boolean today,
        long sortRank,
        String selectionToken
) {
    public int effectiveServings() {
        if (entry.getServingsOverride() != null) {
            return entry.getServingsOverride();
        }
        return entry.getRecipe().getServings() != null ? entry.getRecipe().getServings() : 1;
    }

    public boolean isRecurringSeries() {
        return entry.getRecurrenceType() != RecurrenceType.NONE;
    }
}
