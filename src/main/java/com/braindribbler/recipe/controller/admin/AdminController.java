package com.braindribbler.recipe.controller.admin;

import com.braindribbler.recipe.repository.auth.UserMessageRepository;
import com.braindribbler.recipe.service.feedback.FeedbackAndChangelogService;
import com.braindribbler.recipe.service.recipe.IngredientService;
import com.braindribbler.recipe.service.recipe.RecipeCategoryService;

import java.time.OffsetDateTime;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/admin")
@PreAuthorize("hasAuthority('can_moderate_recipe_metadata')")
public class AdminController {

    private final IngredientService ingredientService;
    private final RecipeCategoryService recipeCategoryService;
    private final UserMessageRepository userMessageRepository;
    private final FeedbackAndChangelogService feedbackService;

    public AdminController(IngredientService ingredientService,
                           RecipeCategoryService recipeCategoryService,
                           UserMessageRepository userMessageRepository,
                           FeedbackAndChangelogService feedbackService) {
        this.ingredientService = ingredientService;
        this.recipeCategoryService = recipeCategoryService;
        this.userMessageRepository = userMessageRepository;
        this.feedbackService = feedbackService;
    }

    @GetMapping
    public String showExecutiveDashboard(Model model) {
        int pendingItems = ingredientService.getUnverifiedIngredients().size();
        int verifiedItems = ingredientService.getAllIngredientsSorted(null).size();
        int groceryAisles = ingredientService.getAllGroceryCategories().size();
        int recipeCategoriesCount = recipeCategoryService.getAllCategories().size();
        long activeMessageCount = userMessageRepository.countByExpiresAtAfter(OffsetDateTime.now());
        long openFeedbackCount = feedbackService.getOpenFeedbackCount();
        long errorLogCount = feedbackService.getErrorLogCount();

        model.addAttribute("pendingCount", pendingItems);
        model.addAttribute("totalCount", verifiedItems);
        model.addAttribute("categoryCount", groceryAisles);
        model.addAttribute("recipeCategoriesCount", recipeCategoriesCount);
        model.addAttribute("activeMessagesCount", activeMessageCount);
        model.addAttribute("openFeedbackCount", openFeedbackCount);
        model.addAttribute("errorLogCount", errorLogCount);

        return "admin/dashboard";
    }
}
