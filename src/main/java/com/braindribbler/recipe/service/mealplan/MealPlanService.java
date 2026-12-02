package com.braindribbler.recipe.service.mealplan;

import com.braindribbler.recipe.domain.auth.User;
import com.braindribbler.recipe.domain.mealplan.*;
import com.braindribbler.recipe.domain.recipe.AccessLevel;
import com.braindribbler.recipe.domain.recipe.Recipe;
import com.braindribbler.recipe.repository.mealplan.*;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class MealPlanService {

    private final MealPlanRepository mealPlanRepository;
    private final MealPlanRecipeRepository mealPlanRecipeRepository;
    private final MealPlanShareRepository mealPlanShareRepository;
    private final ShoppingListRepository shoppingListRepository;

    public MealPlanService(MealPlanRepository mealPlanRepository,
                           MealPlanRecipeRepository mealPlanRecipeRepository,
                           MealPlanShareRepository mealPlanShareRepository,
                           ShoppingListRepository shoppingListRepository) {
        this.mealPlanRepository = mealPlanRepository;
        this.mealPlanRecipeRepository = mealPlanRecipeRepository;
        this.mealPlanShareRepository = mealPlanShareRepository;
        this.shoppingListRepository = shoppingListRepository;
    }

    public List<MealPlan> getAccessibleMealPlans(Integer userId) {
        return mealPlanRepository.findAllAccessibleByUserId(userId);
    }

    public MealPlan getByPublicId(UUID publicId) {
        return mealPlanRepository.findByPublicId(publicId)
                .orElseThrow(() -> new EntityNotFoundException("Meal plan not found"));
    }

    @Transactional
    public MealPlan createMealPlan(User owner, String planName, String description, LocalDate startDate) {
        MealPlan plan = new MealPlan();
        plan.setUser(owner);
        plan.setPlanName(planName.trim());
        plan.setDescription(description != null ? description.trim() : null);
        plan.setStartDate(startDate);
        return mealPlanRepository.save(plan);
    }

    @Transactional
    public MealPlanRecipe addRecipeToPlan(MealPlan plan, Recipe recipe, LocalDate scheduledDate,
                                          String mealType, Integer servingsOverride,
                                          RecurrenceType recurrenceType, LocalDate recurrenceEndDate) {
        MealPlanRecipe entry = new MealPlanRecipe();
        entry.setMealPlan(plan);
        entry.setRecipe(recipe);
        entry.setScheduledDate(scheduledDate);
        entry.setMealType(mealType);
        entry.setServingsOverride(servingsOverride);
        RecurrenceType effectiveRecurrence = recurrenceType != null ? recurrenceType : RecurrenceType.NONE;
        entry.setRecurrenceType(effectiveRecurrence);
        entry.setRecurrenceEndDate(effectiveRecurrence == RecurrenceType.NONE ? null : recurrenceEndDate);
        entry.setSortOrder((short) (plan.getPlannedRecipes().size() + 1));
        plan.getPlannedRecipes().add(entry);
        return mealPlanRecipeRepository.save(entry);
    }

    @Transactional
    public void scheduleEntry(Integer mealPlanRecipeId, LocalDate occurrenceDate, LocalDate scheduledDate,
                              String mealType, Integer servingsOverride,
                              RecurrenceType recurrenceType, LocalDate recurrenceEndDate) {
        MealPlanRecipe entry = mealPlanRecipeRepository.findById(mealPlanRecipeId)
                .orElseThrow(() -> new EntityNotFoundException("Planned recipe entry not found"));

        RecurrenceType effectiveRecurrence = recurrenceType != null ? recurrenceType : RecurrenceType.NONE;
        boolean wasRecurring = entry.getRecurrenceType() != RecurrenceType.NONE;
        if (wasRecurring
                && effectiveRecurrence == RecurrenceType.NONE
                && occurrenceDate != null
                && entry.getScheduledDate() != null
                && occurrenceDate.isAfter(entry.getScheduledDate())) {
            entry.setRecurrenceEndDate(occurrenceDate.minusDays(1));
            mealPlanRecipeRepository.save(entry);

            addRecipeToPlan(entry.getMealPlan(), entry.getRecipe(), scheduledDate,
                    mealType, servingsOverride, RecurrenceType.NONE, null);
            return;
        }

        entry.setScheduledDate(scheduledDate);
        entry.setMealType(mealType);
        entry.setServingsOverride(servingsOverride);
        entry.setRecurrenceType(effectiveRecurrence);
        entry.setRecurrenceEndDate(effectiveRecurrence == RecurrenceType.NONE ? null : recurrenceEndDate);
        mealPlanRecipeRepository.save(entry);
    }

    public List<ScheduledMealOccurrence> buildProjectedOccurrences(MealPlan plan, int horizonDays) {
        LocalDate today = LocalDate.now();
        int clampedHorizon = Math.max(0, Math.min(horizonDays, 62));
        LocalDate windowEnd = today.plusDays(clampedHorizon);
        List<ScheduledMealOccurrence> results = new ArrayList<>();

        for (MealPlanRecipe entry : plan.getPlannedRecipes()) {
            LocalDate start = entry.getScheduledDate();
            if (start == null) continue;

            RecurrenceType type = entry.getRecurrenceType();
            LocalDate maxDate = (entry.getRecurrenceEndDate() != null && entry.getRecurrenceEndDate().isBefore(windowEnd))
                    ? entry.getRecurrenceEndDate()
                    : windowEnd;

            if (type == RecurrenceType.NONE) {
                results.add(toOccurrence(entry, start, today));
            } else {
                int step = 0;
                while (step < 120) {
                    LocalDate current = advanceDate(start, type, step++);
                    if (current.isAfter(maxDate)) break;
                    results.add(toOccurrence(entry, current, today));
                }
            }
        }

        results.sort(java.util.Comparator.comparingLong((ScheduledMealOccurrence o) -> o.sortRank())
                .thenComparingInt(o -> mealOrder(o.entry().getMealType()))
                .thenComparingInt(o -> o.entry().getSortOrder()));
        return results;
    }

    public List<MealPlanRecipe> expandSelectedOccurrences(MealPlan plan, List<String> selectionTokens) {
        if (selectionTokens == null || selectionTokens.isEmpty()) return List.of();
        java.util.Map<Integer, MealPlanRecipe> byId = plan.getPlannedRecipes().stream()
                .collect(java.util.stream.Collectors.toMap(e -> e.getMealPlanRecipeId(), e -> e));

        List<MealPlanRecipe> expanded = new ArrayList<>();
        for (String token : selectionTokens) {
            String rawId = token.contains(":") ? token.substring(0, token.indexOf(':')) : token;
            try {
                MealPlanRecipe match = byId.get(Integer.parseInt(rawId));
                if (match != null) expanded.add(match);
            } catch (NumberFormatException ignored) { }
        }
        return expanded;
    }

    private ScheduledMealOccurrence toOccurrence(MealPlanRecipe entry, LocalDate date, LocalDate today) {
        boolean isPast = date.isBefore(today);
        boolean isToday = date.isEqual(today);
        long daysDiff = java.time.temporal.ChronoUnit.DAYS.between(today, date);
        long sortRank = isPast ? (100_000L + Math.abs(daysDiff)) : daysDiff;
        String token = entry.getMealPlanRecipeId() + ":" + date;
        return new ScheduledMealOccurrence(entry, date, isPast, isToday, sortRank, token);
    }

    private LocalDate advanceDate(LocalDate start, RecurrenceType type, int step) {
        return switch (type) {
            case NONE -> start;
            case DAILY -> start.plusDays(step);
            case WEEKLY -> start.plusWeeks(step);
            case BIWEEKLY -> start.plusWeeks(step * 2L);
            case MONTHLY -> start.plusMonths(step);
        };
    }

    private int mealOrder(String mealType) {
        if (mealType == null) return 99;
        return switch (mealType.toLowerCase()) {
            case "breakfast" -> 1;
            case "lunch" -> 2;
            case "dinner" -> 3;
            case "snack" -> 4;
            default -> 50;
        };
    }

    @Transactional
    public void removeEntry(MealPlan plan, Integer mealPlanRecipeId) {
        plan.getPlannedRecipes().removeIf(entry -> entry.getMealPlanRecipeId().equals(mealPlanRecipeId));
        mealPlanRepository.save(plan);
    }

    @Transactional
    public void shareWithUser(MealPlan plan, User targetUser, AccessLevel accessLevel) {
        MealPlanShare share = mealPlanShareRepository
                .findByMealPlan_MealPlanIdAndSharedUser_UserId(plan.getMealPlanId(), targetUser.getUserId())
                .orElseGet(MealPlanShare::new);

        share.setMealPlan(plan);
        share.setSharedUser(targetUser);
        share.setAccessLevel(accessLevel);
        mealPlanShareRepository.save(share);
    }

    public boolean canUserView(MealPlan plan, User user) {
        if (user == null) return false;
        if (plan.getUser().getUserId().equals(user.getUserId())) return true;
        return plan.getShares().stream()
                .anyMatch(s -> s.getSharedUser() != null && s.getSharedUser().getUserId().equals(user.getUserId()));
    }

    public boolean canUserEdit(MealPlan plan, User user) {
        if (user == null) return false;
        if (plan.getUser().getUserId().equals(user.getUserId())) return true;
        return plan.getShares().stream()
                .filter(s -> s.getSharedUser() != null && s.getSharedUser().getUserId().equals(user.getUserId()))
                .anyMatch(s -> {
                    String level = s.getAccessLevel() != null ? s.getAccessLevel().getAccessName() : "";
                    return "EDIT".equalsIgnoreCase(level) || "EDITOR".equalsIgnoreCase(level);
                });
    }

    @Transactional
    public void removeShare(MealPlan plan, Integer shareId) {
        plan.getShares().removeIf(s -> s.getMealPlanShareId().equals(shareId));
        mealPlanRepository.save(plan);
    }

    @Transactional
    public void deleteMealPlan(MealPlan plan) {
        shoppingListRepository.findFirstByMealPlan_MealPlanIdOrderByCreatedAtDesc(plan.getMealPlanId())
                .ifPresent(shoppingListRepository::delete);
        mealPlanRepository.delete(plan);
    }
}
