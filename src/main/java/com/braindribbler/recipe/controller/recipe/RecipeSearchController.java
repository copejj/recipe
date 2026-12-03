package com.braindribbler.recipe.controller.recipe;

import com.braindribbler.recipe.domain.recipe.Recipe;
import com.braindribbler.recipe.domain.recipe.RecipeTryStatus;
import com.braindribbler.recipe.service.recipe.CookbookService;
import com.braindribbler.recipe.service.recipe.RecipeCategoryService;
import com.braindribbler.recipe.service.recipe.RecipeService;
import com.braindribbler.recipe.domain.auth.User;
import com.braindribbler.recipe.security.RecipeUserDetails;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Controller
public class RecipeSearchController {

    private final RecipeService recipeService;
    private final RecipeCategoryService recipeCategoryService;
    private final CookbookService cookbookService;

    public RecipeSearchController(RecipeService recipeService,
                                  RecipeCategoryService recipeCategoryService,
                                  CookbookService cookbookService) {
        this.recipeService = recipeService;
        this.recipeCategoryService = recipeCategoryService;
        this.cookbookService = cookbookService;
    }

    @GetMapping("/search")
    public String unifiedSearchConsole(
            @RequestParam(value = "ingredientIds", required = false) List<Integer> ingredientIds,
            @RequestParam(value = "recipeCategoryId", required = false) Integer recipeCategoryId,
            @RequestParam(value = "tab", defaultValue = "recipes") String activeTab,
            Model model,
            @AuthenticationPrincipal RecipeUserDetails currentUser) {

        User userProfile = (currentUser != null) ? currentUser.getUserProfile() : null;

        model.addAttribute("ingredientPool", recipeService.getAllIngredientsAlphabetical());
        model.addAttribute("categoryPool", recipeCategoryService.getAllCategories());

        List<Recipe> tableRowsPool;
        boolean isFilteredView = false;

        if (ingredientIds != null && !ingredientIds.isEmpty()) {
            tableRowsPool = recipeService.searchByIngredientsOnHand(ingredientIds, userProfile);
            isFilteredView = true;
            model.addAttribute("activeFilterIds", ingredientIds);
        } else if (recipeCategoryId != null) {
            tableRowsPool = recipeService.getRecipesByCategoryId(recipeCategoryId);
            isFilteredView = true;
            model.addAttribute("selectedCategoryId", recipeCategoryId);
        } else {
            tableRowsPool = recipeService.getGeneralBrowsingPool(userProfile);
        }

        Map<Integer, RecipeTryStatus> userTryStatusMap = (userProfile != null)
                ? recipeService.getUserTryStatusMap(userProfile.getUserId(), tableRowsPool)
                : Collections.emptyMap();

        model.addAttribute("currentUser", userProfile);
        model.addAttribute("userTryStatusMap", userTryStatusMap);
        model.addAttribute("recipesIndexPool", tableRowsPool);
        model.addAttribute("publicCookbooksPool", cookbookService.getPublicCookbooks());
        model.addAttribute("activeTab", "cookbooks".equalsIgnoreCase(activeTab) ? "cookbooks" : "recipes");
        model.addAttribute("isFilteredView", isFilteredView);

        return "search/view";
    }

    @PreAuthorize("hasAuthority('can_hide_any_recipe')")
    @PostMapping("/view/{publicId}/hide")
    public String hideRecipeByPublicUuid(@PathVariable UUID publicId) {
        recipeService.forceRecipePrivateByPublicUuid(publicId);
        return "redirect:/view/" + publicId;
    }
}
