package com.braindribbler.recipe.controller.recipe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.braindribbler.recipe.domain.auth.User;
import com.braindribbler.recipe.domain.recipe.Cookbook;
import com.braindribbler.recipe.domain.recipe.IngredientClassification;
import com.braindribbler.recipe.domain.recipe.Measurement;
import com.braindribbler.recipe.domain.recipe.Recipe;
import com.braindribbler.recipe.domain.recipe.RecipeStepIngredient;
import com.braindribbler.recipe.domain.recipe.RecipeTryStatus;
import com.braindribbler.recipe.domain.recipe.UserRecipeNote;
import com.braindribbler.recipe.dto.recipe.RecipeForm;
import com.braindribbler.recipe.security.RecipeUserDetails;
import com.braindribbler.recipe.service.mealplan.MealPlanService;
import com.braindribbler.recipe.service.mealplan.ShoppingListService;
import com.braindribbler.recipe.service.recipe.CookbookService;
import com.braindribbler.recipe.service.recipe.IngredientService;
import com.braindribbler.recipe.service.recipe.MetadataLookupService;
import com.braindribbler.recipe.service.recipe.RecipeCategoryService;
import com.braindribbler.recipe.service.recipe.RecipeService;
import com.braindribbler.recipe.util.RecipeUtility;

import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpSession;

@Controller
public class RecipeController {
    private final RecipeService recipeService;
    private final CookbookService cookbookService;
    private final IngredientService ingredientService;
    private final RecipeCategoryService recipeCategoryService;
    private final MetadataLookupService metadataLookupService;
    private final MealPlanService mealPlanService;
    private final ShoppingListService shoppingListService;

    public RecipeController(RecipeService recipeService,
                            CookbookService cookbookService,
                            IngredientService ingredientService,
                            RecipeCategoryService recipeCategoryService,
                            MetadataLookupService metadataLookupService,
                            MealPlanService mealPlanService,
                            ShoppingListService shoppingListService) {
        this.recipeService = recipeService;
        this.cookbookService = cookbookService;
        this.ingredientService = ingredientService;
        this.recipeCategoryService = recipeCategoryService;
        this.metadataLookupService = metadataLookupService;
        this.mealPlanService = mealPlanService;
        this.shoppingListService = shoppingListService;
    }

    @GetMapping("/")
    public String home(Model model, @AuthenticationPrincipal RecipeUserDetails currentUser) {
        if (currentUser == null) {
            return showLandingPage(model);
        }
        return showDashboard(model, currentUser);
    }

    private String showLandingPage(Model model) {
        Recipe sampleRecipe = new Recipe();
        sampleRecipe.setTitle("Chocolate Chip Cookies");
        sampleRecipe.setDescription("Mix, bake, and enjoy!");
        model.addAttribute("recipe", sampleRecipe);
        return "index";
    }

    private String showDashboard(Model model, RecipeUserDetails currentUser) {
        User domainUser = currentUser.getUserProfile();
        Integer userId = domainUser.getUserId();
        model.addAttribute("userDisplayName", domainUser.getDisplayName());

        long myRecipesCount = recipeService.getRecipeCountByUserId(userId);
        int pendingIngredients = ingredientService.getUnverifiedIngredients().size();
        int freshCount = (int) ingredientService.getFreshIngredientsCount(userId);

        model.addAttribute("freshIngredientsCount", freshCount);
        model.addAttribute("myRecipesCount", myRecipesCount);
        model.addAttribute("pendingIngredientsCount", pendingIngredients);
        model.addAttribute("totalRecipesCount", recipeService.getTotalRecipesCount());

        model.addAttribute("activeMessages", ingredientService.getActiveMessagesForUser(userId));

        List<String> dashboardAlerts = new ArrayList<>();
        boolean canModerate = currentUser.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("can_moderate_recipe_metadata"));

        if (canModerate && pendingIngredients > 0) {
            dashboardAlerts.add("There are " + pendingIngredients
                    + " unverified ingredients in the master pool requiring moderator review.");
        }
        model.addAttribute("dashboardAlerts", dashboardAlerts);

        model.addAttribute("currentUserId", userId);
        model.addAttribute("cookbooks", cookbookService.getAccessibleCookbooks(domainUser));
        model.addAttribute("mealPlans", mealPlanService.getAccessibleMealPlans(userId));
        model.addAttribute("shoppingLists", shoppingListService.getAccessibleShoppingLists(userId));

        return "recipes/dashboard";
    }

    @GetMapping("/recipes/create")
    public String showCreateForm(Model model, @AuthenticationPrincipal RecipeUserDetails currentUser) {
        model.addAttribute("recipeForm", new RecipeForm());
        model.addAttribute("isEditMode", false);
        populateFormMetadataDirectly(model, currentUser);
        return "recipes/create";
    }

    @PostMapping("/recipes/create")
    @ResponseBody
    public ResponseEntity<?> handleRecipeSubmission(
            @ModelAttribute("recipeForm") RecipeForm recipeForm,
            @RequestParam(value = "actionType", defaultValue = "SAVE") String actionType,
            @AuthenticationPrincipal RecipeUserDetails currentUser) {

        Map<String, Object> jsonResponse = new HashMap<>();

        if (currentUser == null) {
            jsonResponse.put("success", false);
            jsonResponse.put("redirectUrl", "/login");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(jsonResponse);
        }

        Recipe savedRecipe = recipeService.saveOrUpdateRecipe(recipeForm, currentUser.getUserProfile());

        jsonResponse.put("success", true);
        jsonResponse.put("recipeId", savedRecipe.getRecipeId());

        if ("FINISH".equalsIgnoreCase(actionType)) {
            jsonResponse.put("redirectUrl", "/view/" + savedRecipe.getRecipeId());
        } else {
            jsonResponse.put("redirectUrl", null);
        }

        return ResponseEntity.ok(jsonResponse);
    }

    @GetMapping("/recipes/cookbook")
    public String showMyRecipesList(@AuthenticationPrincipal RecipeUserDetails currentUser) {
        if (currentUser == null) {
            return "redirect:/login";
        }
        return "redirect:/cookbooks";
    }
    @PreAuthorize("hasAuthority('can_hide_any_recipe')")
    @PostMapping("/recipes/view/{recipeId}/hide")
    public String hideRecipeByNumericId(@PathVariable Integer recipeId) {
        recipeService.forceRecipePrivateBySequenceId(recipeId);
        return "redirect:/view/" + recipeId;
    }

    @GetMapping("/recipes/edit/{id}")
    public String showEditRecipeForm(@PathVariable("id") String id, Model model,
            @AuthenticationPrincipal RecipeUserDetails currentUser) {
        if (currentUser == null) {
            return "redirect:/login";
        }

        try {
            Integer numericRecipeId = Integer.parseInt(id.trim());
            Recipe recipe = recipeService.getRecipeById(numericRecipeId);

            if (!recipe.getUser().getUserId().equals(currentUser.getUserProfile().getUserId())) {
                return "redirect:/cookbooks?unauthorized";
            }

            RecipeForm recipeForm = recipeService.prepareFormFromRecipe(recipe);
            recipeForm.setRecipeId(numericRecipeId);

            model.addAttribute("recipeForm", recipeForm);
            model.addAttribute("isEditMode", true);
            populateFormMetadataDirectly(model, currentUser);

            return "recipes/create";
        } catch (NumberFormatException e) {
            return "redirect:/cookbooks?error=invalidRecipeId";
        }
    }

    @PostMapping("/recipes/delete/{id}")
    public String deleteRecipe(@PathVariable("id") String id,
            RedirectAttributes redirectAttributes,
            @AuthenticationPrincipal RecipeUserDetails currentUser) {
        if (currentUser == null) {
            return "redirect:/login";
        }

        try {
            Integer numericRecipeId = Integer.parseInt(id.trim());
            Recipe recipe = recipeService.getRecipeById(numericRecipeId);

            if (!recipe.getUser().getUserId().equals(currentUser.getUserProfile().getUserId())) {
                redirectAttributes.addFlashAttribute("errorMessage", "Unauthorized action.");
                return "redirect:/cookbooks";
            }

            recipeService.deleteRecipeById(numericRecipeId);
            redirectAttributes.addFlashAttribute("successMessage", "Recipe deleted successfully.");
            return "redirect:/cookbooks";

        } catch (NumberFormatException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Invalid recipe ID reference.");
            return "redirect:/cookbooks";
        }
    }

    @GetMapping({"/view/{id}", "/view/{id}/"})
    public String viewPublicRecipe(
            @PathVariable("id") Integer id,
            @RequestHeader(value = "User-Agent", defaultValue = "") String userAgent,
            HttpSession session,
            Model model,
            @AuthenticationPrincipal RecipeUserDetails currentUser) {
        try {
            Recipe recipe = recipeService.getRecipeById(id);
            if (recipe == null) return "redirect:/search?notFound";

            return populateAndRenderProfileView(recipe, model, currentUser, userAgent, session, false);
        } catch (IllegalArgumentException e) {
            return "redirect:/search?notFound";
        }
    }

    @GetMapping({"/view/{id}/share", "/view/{id}/share/"})
    public String viewSharedRecipe(
            @PathVariable("id") Integer id,
            @RequestHeader(value = "User-Agent", defaultValue = "") String userAgent,
            HttpSession session,
            Model model,
            @AuthenticationPrincipal RecipeUserDetails currentUser) {
        try {
            Recipe recipe = recipeService.getRecipeById(id);
            if (recipe == null) return "redirect:/search?notFound";

            return populateAndRenderProfileView(recipe, model, currentUser, userAgent, session, true);
        } catch (IllegalArgumentException e) {
            return "redirect:/search?notFound";
        }
    }

    @PostMapping("/view/{id}/share")
    @ResponseBody
    public ResponseEntity<Void> trackRecipeShareClick(
            @PathVariable("id") Integer id,
            HttpSession session,
            @AuthenticationPrincipal RecipeUserDetails currentUser) {
        Recipe recipe = recipeService.getRecipeById(id);
        if (recipe == null || recipe.getRecipeVisibility().getRecipeVisibilityId() == 2) {
            return ResponseEntity.badRequest().build();
        }

        User userProfile = (currentUser != null) ? currentUser.getUserProfile() : null;
        boolean isOwner = (userProfile != null) && recipe.getUser().getUserId().equals(userProfile.getUserId());

        if (!isOwner) {
            recipeService.recordRecipeShare(id, session);
        }

        return ResponseEntity.ok().build();
    }

    private String populateAndRenderProfileView(Recipe recipe, Model model, RecipeUserDetails currentUser, String userAgent, HttpSession session, boolean isSharedLink) {
        User userProfile = (currentUser != null) ? currentUser.getUserProfile() : null;

        boolean canEdit = (userProfile != null) && recipe.getUser().getUserId().equals(userProfile.getUserId());
        boolean hasHidePermission = (currentUser != null) && currentUser.getAuthorities().stream()
                .anyMatch(auth -> auth.getAuthority().equals("can_hide_any_recipe"));

        int visibilityId = recipe.getRecipeVisibility().getRecipeVisibilityId();

        if (visibilityId == 2 && !canEdit && !hasHidePermission) return "redirect:/search?unauthorized";

        if (!canEdit) {
            recipeService.recordRecipeView(recipe.getRecipeId(), isSharedLink, userAgent, session);
        }

        boolean isSaved = false;
        List<Cookbook> editableCookbooks = Collections.emptyList();
        Set<Integer> savedCookbookIds = Collections.emptySet();
        RecipeTryStatus userTryStatus = RecipeTryStatus.HAVENT_TRIED;
        String userPrivateNote = "";

        if (userProfile != null) {
            if (canEdit) {
                cookbookService.ensureAuthorRecipeInDefaultCookbook(recipe, userProfile);
            }
            editableCookbooks = cookbookService.getEditableCookbooks(userProfile);
            savedCookbookIds = cookbookService.getSavedCookbookIdsForRecipe(recipe.getRecipeId(), userProfile.getUserId());
            isSaved = !savedCookbookIds.isEmpty();

            UserRecipeNote personalNote = recipeService
                    .getUserRecipeNote(userProfile.getUserId(), recipe.getRecipeId())
                    .orElse(null);
            if (personalNote != null) {
                userTryStatus = personalNote.getTryStatus();
                userPrivateNote = (personalNote.getPrivateNote() != null) ? personalNote.getPrivateNote() : "";
            }
        }


        List<Cookbook> visibleCookbooks = cookbookService.getVisibleCookbooksForRecipe(recipe, userProfile);

        List<Measurement> measurementsPool = metadataLookupService.getAllMeasurements();
        List<Recipe> singleRecipeSelection = Collections.singletonList(recipe);

        Map<String, List<RecipeStepIngredient>> lineItemIngredients = RecipeUtility
                .groupIngredientsByGroceryCategory(singleRecipeSelection);
        Map<String, List<RecipeStepIngredient>> combinedShoppingList = RecipeUtility
                .aggregateAndPromoteShoppingList(singleRecipeSelection, measurementsPool);

        model.addAttribute("recipe", recipe);
        model.addAttribute("canEdit", canEdit);
        model.addAttribute("isOwner", canEdit);
        model.addAttribute("canHide", hasHidePermission && visibilityId != 2);
        model.addAttribute("isSaved", isSaved);
        model.addAttribute("editableCookbooks", editableCookbooks);
        model.addAttribute("savedCookbookIds", savedCookbookIds);
        model.addAttribute("visibleCookbooks", visibleCookbooks);
        model.addAttribute("currentUser", currentUser);
        model.addAttribute("userTryStatus", userTryStatus.name());
        model.addAttribute("userPrivateNote", userPrivateNote);
        model.addAttribute("singleRecipeAggregatedIngredients", lineItemIngredients);
        model.addAttribute("shoppingListAggregatedIngredients", combinedShoppingList);

        return "recipes/view";
    }
    
    private void populateFormMetadataDirectly(Model model, RecipeUserDetails currentUser) {
        User userEntity = (currentUser != null) ? currentUser.getUserProfile() : null;

        model.addAttribute("recipeCategories", recipeCategoryService.getAllCategories());
        model.addAttribute("allIngredients", ingredientService.getAllIngredientsSorted(userEntity));
        model.addAttribute("measurements", metadataLookupService.getAllMeasurements());
        model.addAttribute("visibilities", metadataLookupService.getAllVisibilities());
        model.addAttribute("classifications", IngredientClassification.values());
        model.addAttribute("groceryCategories", ingredientService.getIngredientCategoriesAlphabetical());

    }


    @PostMapping("/recipes/save/{id}")
    public String toggleRecipeSave(
            @PathVariable("id") Integer recipeId,
            @RequestParam(value = "cookbookIds", required = false) List<Integer> cookbookIds,
            @RequestParam(value = "selectionMode", defaultValue = "toggle") String selectionMode,
            @RequestParam(value = "redirectContext", defaultValue = "view") String redirectContext,
            RedirectAttributes redirectAttributes,
            @AuthenticationPrincipal RecipeUserDetails currentUser) {

        if (currentUser == null) {
            return "redirect:/login";
        }

        try {
            User domainUser = currentUser.getUserProfile();

            if ("modal".equalsIgnoreCase(selectionMode)) {
                List<String> publicMismatchWarnings = cookbookService.setRecipeCookbooks(recipeId, cookbookIds, domainUser);
                redirectAttributes.addFlashAttribute("successMessage", "Cookbook selections updated!");
                if (!publicMismatchWarnings.isEmpty()) {
                    redirectAttributes.addFlashAttribute("warningMessage",
                            "Note: Because this recipe is not set to Public, it will not appear publicly inside: "
                            + String.join(", ", publicMismatchWarnings) + ".");
                }
            } else {
                boolean isSaved = recipeService.toggleRecipeSaveStatus(recipeId, domainUser);
                if (isSaved) {
                    redirectAttributes.addFlashAttribute("successMessage", "Recipe added to your cookbook!");
                } else {
                    redirectAttributes.addFlashAttribute("successMessage", "Recipe removed from your cookbook.");
                }
            }
        } catch (IllegalArgumentException | EntityNotFoundException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }

        if ("list".equalsIgnoreCase(redirectContext)) {
            return "redirect:/cookbooks";
        }
        return "redirect:/view/" + recipeId;
    }

    @PostMapping("/recipes/{id}/personal-note")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> savePersonalRecipeNote(
            @PathVariable("id") Integer recipeId,
            @RequestBody Map<String, String> payload,
            @AuthenticationPrincipal RecipeUserDetails currentUser) {

        Map<String, Object> response = new HashMap<>();
        if (currentUser == null || currentUser.getUserProfile() == null) {
            response.put("success", false);
            response.put("message", "Authentication required.");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
        }

        try {
            RecipeTryStatus tryStatus = RecipeTryStatus.fromString(payload.get("tryStatus"));
            String privateNote = payload.get("privateNote");

            UserRecipeNote saved = recipeService.saveUserRecipeNote(
                    currentUser.getUserProfile(),
                    recipeId,
                    tryStatus,
                    privateNote);

            response.put("success", true);
            response.put("tryStatus", saved.getTryStatus().name());
            response.put("privateNote", saved.getPrivateNote() != null ? saved.getPrivateNote() : "");
            return ResponseEntity.ok(response);
        } catch (EntityNotFoundException e) {
            response.put("success", false);
            response.put("message", e.getMessage());
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
        } catch (IllegalArgumentException e) {
            response.put("success", false);
            response.put("message", e.getMessage());
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
        }
    }
}
