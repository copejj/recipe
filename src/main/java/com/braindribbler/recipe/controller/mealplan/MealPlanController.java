package com.braindribbler.recipe.controller.mealplan;

import com.braindribbler.recipe.domain.auth.User;
import com.braindribbler.recipe.domain.mealplan.MealPlan;
import com.braindribbler.recipe.domain.mealplan.MealPlanRecipe;
import com.braindribbler.recipe.domain.mealplan.ShoppingList;
import com.braindribbler.recipe.domain.recipe.AccessLevel;
import com.braindribbler.recipe.domain.recipe.Recipe;
import com.braindribbler.recipe.repository.auth.UserRepository;
import com.braindribbler.recipe.repository.recipe.AccessLevelRepository;
import com.braindribbler.recipe.security.RecipeUserDetails;
import com.braindribbler.recipe.domain.mealplan.RecurrenceType;
import com.braindribbler.recipe.domain.mealplan.ScheduledMealOccurrence;
import com.braindribbler.recipe.domain.recipe.Cookbook;
import com.braindribbler.recipe.service.mealplan.MealPlanService;
import com.braindribbler.recipe.service.mealplan.ShoppingListService;
import com.braindribbler.recipe.service.recipe.CookbookService;
import com.braindribbler.recipe.service.recipe.RecipeService;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Controller
@RequestMapping("/meal-plans")
public class MealPlanController {

    private final MealPlanService mealPlanService;
    private final ShoppingListService shoppingListService;
    private final RecipeService recipeService;
    private final CookbookService cookbookService;
    private final UserRepository userRepository;
    private final AccessLevelRepository accessLevelRepository;

    public record RecipeOptionDto(Integer recipeId, String title) {}

    public MealPlanController(MealPlanService mealPlanService,
                              ShoppingListService shoppingListService,
                              RecipeService recipeService,
                              CookbookService cookbookService,
                              UserRepository userRepository,
                              AccessLevelRepository accessLevelRepository) {
        this.mealPlanService = mealPlanService;
        this.shoppingListService = shoppingListService;
        this.recipeService = recipeService;
        this.cookbookService = cookbookService;
        this.userRepository = userRepository;
        this.accessLevelRepository = accessLevelRepository;
    }

    @GetMapping
    public String listMealPlans(Model model, @AuthenticationPrincipal RecipeUserDetails currentUser) {
        if (currentUser == null) return "redirect:/login";
        User user = currentUser.getUserProfile();

        model.addAttribute("mealPlans", mealPlanService.getAccessibleMealPlans(user.getUserId()));
        model.addAttribute("currentUser", user);
        return "meal-plans/index";
    }

    @PostMapping("/create")
    public String createMealPlan(@RequestParam String planName,
                                 @RequestParam(required = false) String description,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                 @AuthenticationPrincipal RecipeUserDetails currentUser,
                                 RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";

        MealPlan created = mealPlanService.createMealPlan(
                currentUser.getUserProfile(), planName, description, startDate);
        redirectAttributes.addFlashAttribute("successMessage", "Meal plan created!");
        return "redirect:/meal-plans/" + created.getPublicId();
    }

    @GetMapping("/{publicId}")
    public String viewMealPlan(@PathVariable UUID publicId,
                               @RequestParam(defaultValue = "30") int horizonDays,
                               Model model,
                               @AuthenticationPrincipal RecipeUserDetails currentUser) {
        if (currentUser == null) return "redirect:/login";
        User user = currentUser.getUserProfile();
        MealPlan plan = mealPlanService.getByPublicId(publicId);

        if (!mealPlanService.canUserView(plan, user)) {
            return "redirect:/meal-plans?unauthorized";
        }

        Set<Integer> alreadySharedIds = plan.getShares().stream()
                .filter(s -> s.getSharedUser() != null)
                .map(s -> s.getSharedUser().getUserId())
                .collect(java.util.stream.Collectors.toSet());

        List<User> shareableUsers = userRepository.findShareableUsers(user.getUserId()).stream()
                .filter(u -> !alreadySharedIds.contains(u.getUserId()))
                .toList();

        java.util.Comparator<Cookbook> byTitleAsc =
                java.util.Comparator.comparing(cb -> cb.getTitle(), String.CASE_INSENSITIVE_ORDER);

        List<Cookbook> myCookbooks = cookbookService.getAccessibleCookbooks(user).stream()
                .sorted(byTitleAsc)
                .toList();

        Set<Integer> myCookbookIds = myCookbooks.stream()
                .map(cb -> cb.getCookbookId())
                .collect(java.util.stream.Collectors.toSet());

        List<Cookbook> publicCookbooks = cookbookService.getPublicCookbooks().stream()
                .filter(cb -> !myCookbookIds.contains(cb.getCookbookId()))
                .sorted(byTitleAsc)
                .toList();

        java.util.Map<Integer, Recipe> recipeMap = new java.util.LinkedHashMap<>();
        for (Recipe r : recipeService.getRecipesByUserId(user.getUserId())) {
            recipeMap.put(r.getRecipeId(), r);
        }
        for (Cookbook cb : myCookbooks) {
            for (Recipe r : cookbookService.getVisibleRecipesInCookbook(cb, user)) {
                recipeMap.putIfAbsent(r.getRecipeId(), r);
            }
        }
        List<Recipe> availableRecipes = recipeMap.values().stream()
                .sorted(java.util.Comparator.comparing(r -> r.getTitle(), String.CASE_INSENSITIVE_ORDER))
                .toList();

        int safeHorizon = List.of(0, 7, 14, 30).contains(horizonDays) ? horizonDays : 30;
        List<ScheduledMealOccurrence> scheduledMeals = mealPlanService.buildProjectedOccurrences(plan, safeHorizon);
        long pastMealsCount = scheduledMeals.stream().filter(occ -> occ.past()).count();

        model.addAttribute("plan", plan);
        model.addAttribute("currentUserId", user.getUserId());
        model.addAttribute("canEdit", mealPlanService.canUserEdit(plan, user));
        model.addAttribute("isOwner", plan.getUser().getUserId().equals(user.getUserId()));
        model.addAttribute("scheduledMeals", scheduledMeals);
        model.addAttribute("pastMealsCount", pastMealsCount);
        model.addAttribute("horizonDays", safeHorizon);
        model.addAttribute("recurrenceTypes", RecurrenceType.values());
        model.addAttribute("myCookbooks", myCookbooks);
        model.addAttribute("publicCookbooks", publicCookbooks);
        model.addAttribute("availableRecipes", availableRecipes);
        model.addAttribute("shareableUsers", shareableUsers);
        model.addAttribute("accessLevels", accessLevelRepository.findAll());

        return "meal-plans/view";
    }

    @GetMapping("/cookbooks/{cookbookId}/recipes")
    @ResponseBody
    public org.springframework.http.ResponseEntity<List<RecipeOptionDto>> getCookbookRecipes(
            @PathVariable Integer cookbookId,
            @AuthenticationPrincipal RecipeUserDetails currentUser) {
        if (currentUser == null) {
            return org.springframework.http.ResponseEntity.status(401).build();
        }
        User user = currentUser.getUserProfile();
        Cookbook cookbook = cookbookService.getAccessibleCookbooks(user).stream()
                .filter(cb -> cb.getCookbookId().equals(cookbookId))
                .findFirst()
                .orElseGet(() -> cookbookService.getPublicCookbooks().stream()
                        .filter(cb -> cb.getCookbookId().equals(cookbookId))
                        .findFirst()
                        .orElse(null));

        if (cookbook == null || !cookbookService.canUserView(cookbook, user)) {
            return org.springframework.http.ResponseEntity.status(403).build();
        }

        List<RecipeOptionDto> options = cookbookService.getVisibleRecipesInCookbook(cookbook, user).stream()
                .sorted(java.util.Comparator.comparing(r -> r.getTitle(), String.CASE_INSENSITIVE_ORDER))
                .map(r -> new RecipeOptionDto(r.getRecipeId(), r.getTitle()))
                .toList();

        return org.springframework.http.ResponseEntity.ok(options);
    }

    @PostMapping("/{publicId}/recipes/add")
    public String addRecipeToPlan(@PathVariable UUID publicId,
                                  @RequestParam Integer recipeId,
                                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate scheduledDate,
                                  @RequestParam(required = false) String mealType,
                                  @RequestParam(required = false) Integer servingsOverride,
                                  @RequestParam(defaultValue = "NONE") RecurrenceType recurrenceType,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate recurrenceEndDate,
                                  @RequestParam(defaultValue = "30") int horizonDays,
                                  @AuthenticationPrincipal RecipeUserDetails currentUser,
                                  RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        User user = currentUser.getUserProfile();
        MealPlan plan = mealPlanService.getByPublicId(publicId);

        if (!mealPlanService.canUserEdit(plan, user)) {
            redirectAttributes.addFlashAttribute("errorMessage", "You do not have edit access to this plan.");
            return "redirect:/meal-plans/" + publicId + "?horizonDays=" + horizonDays;
        }

        Recipe recipe = recipeService.getRecipeById(recipeId);
        int visId = recipe.getRecipeVisibility().getRecipeVisibilityId();
        boolean isAuthor = recipe.getUser().getUserId().equals(user.getUserId());
        if (visId != 1 && !isAuthor) {
            redirectAttributes.addFlashAttribute("errorMessage", "You do not have permission to schedule that recipe.");
            return "redirect:/meal-plans/" + publicId + "?horizonDays=" + horizonDays;
        }

        mealPlanService.addRecipeToPlan(plan, recipe, scheduledDate, mealType, servingsOverride, recurrenceType, recurrenceEndDate);
        shoppingListService.syncIfExistsForMealPlan(plan, user);

        redirectAttributes.addFlashAttribute("successMessage", "Added \"" + recipe.getTitle() + "\" to meal plan.");
        return "redirect:/meal-plans/" + publicId + "?horizonDays=" + horizonDays;
    }

    @PostMapping("/{publicId}/entries/{entryId}/schedule")
    public String scheduleEntry(@PathVariable UUID publicId,
                                @PathVariable Integer entryId,
                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate occurrenceDate,
                                @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate scheduledDate,
                                @RequestParam(required = false) String mealType,
                                @RequestParam(required = false) Integer servingsOverride,
                                @RequestParam(defaultValue = "NONE") RecurrenceType recurrenceType,
                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate recurrenceEndDate,
                                @RequestParam(defaultValue = "30") int horizonDays,
                                @AuthenticationPrincipal RecipeUserDetails currentUser,
                                RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        MealPlan plan = mealPlanService.getByPublicId(publicId);

        if (!mealPlanService.canUserEdit(plan, currentUser.getUserProfile())) {
            return "redirect:/meal-plans/" + publicId + "?unauthorized";
        }

        mealPlanService.scheduleEntry(entryId, occurrenceDate, scheduledDate, mealType, servingsOverride, recurrenceType, recurrenceEndDate);
        shoppingListService.syncIfExistsForMealPlan(plan, currentUser.getUserProfile());
        redirectAttributes.addFlashAttribute("successMessage", "Schedule updated.");
        return "redirect:/meal-plans/" + publicId + "?horizonDays=" + horizonDays;
    }
    
    @PostMapping("/{publicId}/entries/{entryId}/remove")
    public String removeEntry(@PathVariable UUID publicId,
                              @PathVariable Integer entryId,
                              @AuthenticationPrincipal RecipeUserDetails currentUser,
                              RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        MealPlan plan = mealPlanService.getByPublicId(publicId);

        if (mealPlanService.canUserEdit(plan, currentUser.getUserProfile())) {
            mealPlanService.removeEntry(plan, entryId);
            shoppingListService.syncIfExistsForMealPlan(plan, currentUser.getUserProfile());
            redirectAttributes.addFlashAttribute("successMessage", "Removed recipe from meal plan.");
        }
        return "redirect:/meal-plans/" + publicId;
    }

    @PostMapping("/{publicId}/share")
    public String shareMealPlan(@PathVariable UUID publicId,
                                @RequestParam Integer targetUserId,
                                @RequestParam Integer accessLevelId,
                                @AuthenticationPrincipal RecipeUserDetails currentUser,
                                RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        User owner = currentUser.getUserProfile();
        MealPlan plan = mealPlanService.getByPublicId(publicId);

        if (!plan.getUser().getUserId().equals(owner.getUserId())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Only the owner can share this meal plan.");
            return "redirect:/meal-plans/" + publicId;
        }

        if (targetUserId.equals(owner.getUserId())) {
            redirectAttributes.addFlashAttribute("errorMessage", "You already own this meal plan.");
            return "redirect:/meal-plans/" + publicId;
        }

        userRepository.findById(targetUserId).ifPresentOrElse(targetUser -> {
            AccessLevel level = accessLevelRepository.findById(accessLevelId).orElseThrow();
            mealPlanService.shareWithUser(plan, targetUser, level);
            redirectAttributes.addFlashAttribute("successMessage", "Shared meal plan with " + targetUser.getDisplayName() + ".");
        }, () -> redirectAttributes.addFlashAttribute("errorMessage", "Selected user not found."));

        return "redirect:/meal-plans/" + publicId;
    }

    @PostMapping("/{publicId}/shares/{shareId}/remove")
    public String removeShare(@PathVariable UUID publicId,
                              @PathVariable Integer shareId,
                              RedirectAttributes redirectAttributes,
                              @AuthenticationPrincipal RecipeUserDetails currentUser) {
        if (currentUser == null) {
            return "redirect:/login";
        }

        User domainUser = currentUser.getUserProfile();
        MealPlan plan = mealPlanService.getByPublicId(publicId);

        boolean isOwner = plan.getUser().getUserId().equals(domainUser.getUserId());
        boolean isSelfRemoval = plan.getShares().stream()
                .anyMatch(s -> s.getMealPlanShareId().equals(shareId)
                        && s.getSharedUser() != null
                        && s.getSharedUser().getUserId().equals(domainUser.getUserId()));

        if (!isOwner && !isSelfRemoval) {
            redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to remove this share.");
            return "redirect:/meal-plans/" + publicId;
        }

        mealPlanService.removeShare(plan, shareId);

        if (isSelfRemoval && !isOwner) {
            redirectAttributes.addFlashAttribute("successMessage", "You have left \"" + plan.getPlanName() + "\".");
            return "redirect:/meal-plans";
        }

        redirectAttributes.addFlashAttribute("successMessage", "Collaborator removed.");
        return "redirect:/meal-plans/" + publicId;
    }

    @PostMapping("/{publicId}/shopping-list/generate")
    public String generateShoppingList(@PathVariable UUID publicId,
                                       @RequestParam(required = false) List<String> selectedEntryIds,
                                       @AuthenticationPrincipal RecipeUserDetails currentUser,
                                       RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        User user = currentUser.getUserProfile();
        MealPlan plan = mealPlanService.getByPublicId(publicId);

        if (!mealPlanService.canUserView(plan, user)) {
            return "redirect:/meal-plans?unauthorized";
        }

        List<MealPlanRecipe> targetEntries = mealPlanService.expandSelectedOccurrences(plan, selectedEntryIds);
        if (targetEntries.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Please select at least one meal to include in the shopping list.");
            return "redirect:/meal-plans/" + publicId;
        }

        ShoppingList shoppingList = shoppingListService.generateOrSyncFromMealPlan(plan, targetEntries, user);
        return "redirect:/shopping-lists/" + shoppingList.getPublicId();
    }

    @PostMapping("/{publicId}/delete")
    public String deleteMealPlan(@PathVariable UUID publicId,
                                 @AuthenticationPrincipal RecipeUserDetails currentUser,
                                 RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        User user = currentUser.getUserProfile();
        MealPlan plan = mealPlanService.getByPublicId(publicId);

        if (!plan.getUser().getUserId().equals(user.getUserId())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Only the owner can delete this meal plan.");
            return "redirect:/meal-plans/" + publicId;
        }

        String planName = plan.getPlanName();
        shoppingListService.deleteIfExistsForMealPlan(plan);
        mealPlanService.deleteMealPlan(plan);
        redirectAttributes.addFlashAttribute("successMessage", "Deleted meal plan \"" + planName + "\".");
        return "redirect:/meal-plans";
    }

    @ExceptionHandler(jakarta.persistence.EntityNotFoundException.class)
    public String handleMealPlanNotFound(RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("errorMessage", "That meal plan could not be found or was deleted.");
        return "redirect:/";
    }

}
