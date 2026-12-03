package com.braindribbler.recipe.controller.recipe;

import com.braindribbler.recipe.domain.auth.User;
import com.braindribbler.recipe.domain.recipe.AccessLevel;
import com.braindribbler.recipe.domain.recipe.Cookbook;
import com.braindribbler.recipe.domain.recipe.Recipe;
import com.braindribbler.recipe.domain.recipe.RecipeTryStatus;
import com.braindribbler.recipe.repository.auth.UserRepository;
import com.braindribbler.recipe.repository.recipe.AccessLevelRepository;
import com.braindribbler.recipe.security.RecipeUserDetails;
import com.braindribbler.recipe.service.recipe.CookbookService;
import com.braindribbler.recipe.service.recipe.MetadataLookupService;
import com.braindribbler.recipe.service.recipe.RecipeService;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/cookbooks")
public class CookbookController {

    private final CookbookService cookbookService;
    private final RecipeService recipeService;
    private final MetadataLookupService metadataLookupService;
    private final UserRepository userRepository;
    private final AccessLevelRepository accessLevelRepository;

    public CookbookController(CookbookService cookbookService,
                              RecipeService recipeService,
                              MetadataLookupService metadataLookupService,
                              UserRepository userRepository,
                              AccessLevelRepository accessLevelRepository) {
        this.cookbookService = cookbookService;
        this.recipeService = recipeService;
        this.metadataLookupService = metadataLookupService;
        this.userRepository = userRepository;
        this.accessLevelRepository = accessLevelRepository;
    }

    @GetMapping
    public String listCookbooks(Model model, @AuthenticationPrincipal RecipeUserDetails currentUser) {
        User user = (currentUser != null) ? currentUser.getUserProfile() : null;

        if (user != null) {
            model.addAttribute("ownedCookbooks", cookbookService.getOwnedCookbooks(user));
            model.addAttribute("sharedCookbooks", cookbookService.getSharedWithMeCookbooks(user.getUserId()));
            model.addAttribute("myCreatedRecipesCount", recipeService.getRecipesByUserId(user.getUserId()).size());
        }

        model.addAttribute("publicCookbooks", cookbookService.getPublicCookbooks());
        model.addAttribute("visibilities", metadataLookupService.getAllVisibilities());
        model.addAttribute("currentUser", user);
        return "cookbooks/index";
    }

    @PostMapping("/create")
    public String createCookbook(@RequestParam String title,
                                 @RequestParam(required = false) String description,
                                 @RequestParam(required = false) Integer visibilityId,
                                 @AuthenticationPrincipal RecipeUserDetails currentUser,
                                 RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        if (title == null || title.isBlank()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Please enter a title for your cookbook.");
            return "redirect:/cookbooks";
        }

        Cookbook created = cookbookService.createCookbook(
                currentUser.getUserProfile(), title, description, visibilityId);
        redirectAttributes.addFlashAttribute("successMessage", "Created cookbook \"" + created.getTitle() + "\".");
        return "redirect:/cookbooks/" + created.getPublicId();
    }

    @GetMapping("/{publicId}")
    public String viewCookbook(@PathVariable UUID publicId,
                               Model model,
                               @AuthenticationPrincipal RecipeUserDetails currentUser,
                               RedirectAttributes redirectAttributes) {
        User user = (currentUser != null) ? currentUser.getUserProfile() : null;
        Cookbook cookbook = cookbookService.getByPublicId(publicId);

        if (!cookbookService.canUserView(cookbook, user)) {
            redirectAttributes.addFlashAttribute("errorMessage", "You do not have access to that cookbook.");
            return "redirect:/cookbooks";
        }

        boolean isOwner = (user != null) && cookbook.getUser().getUserId().equals(user.getUserId());
        boolean canEdit = cookbookService.canUserEdit(cookbook, user);
        List<Recipe> recipes = cookbookService.getVisibleRecipesInCookbook(cookbook, user);

        if (isOwner && user != null) {
            Set<Integer> alreadySharedIds = cookbook.getShares().stream()
                    .filter(s -> s.getSharedUser() != null)
                    .map(s -> s.getSharedUser().getUserId())
                    .collect(Collectors.toSet());

            List<User> shareableUsers = userRepository.findShareableUsers(user.getUserId()).stream()
                    .filter(u -> !alreadySharedIds.contains(u.getUserId()))
                    .toList();

            model.addAttribute("shareableUsers", shareableUsers);
            model.addAttribute("accessLevels", accessLevelRepository.findAll());
            model.addAttribute("visibilities", metadataLookupService.getAllVisibilities());
        }

        Map<Integer, RecipeTryStatus> userTryStatusMap = (user != null)
                ? recipeService.getUserTryStatusMap(user.getUserId(), recipes)
                : Collections.emptyMap();

        model.addAttribute("cookbook", cookbook);
        model.addAttribute("recipes", recipes);
        model.addAttribute("userTryStatusMap", userTryStatusMap);
        model.addAttribute("isOwner", isOwner);
        model.addAttribute("canEdit", canEdit);
        model.addAttribute("currentUser", user);
        return "cookbooks/view";

    }
    @PostMapping("/{publicId}/update")
    public String updateCookbook(@PathVariable UUID publicId,
                                 @RequestParam String title,
                                 @RequestParam(required = false) String description,
                                 @RequestParam(required = false) Integer visibilityId,
                                 @AuthenticationPrincipal RecipeUserDetails currentUser,
                                 RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        User user = currentUser.getUserProfile();
        Cookbook cookbook = cookbookService.getByPublicId(publicId);

        if (!cookbook.getUser().getUserId().equals(user.getUserId())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Only the owner can edit cookbook settings.");
            return "redirect:/cookbooks/" + publicId;
        }

        if (title == null || title.isBlank()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Cookbook title cannot be empty.");
            return "redirect:/cookbooks/" + publicId;
        }

        cookbookService.updateCookbook(cookbook, title, description, visibilityId);
        redirectAttributes.addFlashAttribute("successMessage", "Cookbook settings updated.");
        return "redirect:/cookbooks/" + publicId;
    }

    @PostMapping("/{publicId}/delete")
    public String deleteCookbook(@PathVariable UUID publicId,
                                 @AuthenticationPrincipal RecipeUserDetails currentUser,
                                 RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        User user = currentUser.getUserProfile();
        Cookbook cookbook = cookbookService.getByPublicId(publicId);

        if (!cookbook.getUser().getUserId().equals(user.getUserId())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Only the owner can delete this cookbook.");
            return "redirect:/cookbooks/" + publicId;
        }

        try {
            String title = cookbook.getTitle();
            cookbookService.deleteCookbook(cookbook);
            redirectAttributes.addFlashAttribute("successMessage", "Deleted cookbook \"" + title + "\".");
            return "redirect:/cookbooks";
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/cookbooks/" + publicId;
        }
    }

    @PostMapping("/{publicId}/recipes/{recipeId}/remove")
    public String removeRecipeFromCookbook(@PathVariable UUID publicId,
                                           @PathVariable Integer recipeId,
                                           @AuthenticationPrincipal RecipeUserDetails currentUser,
                                           RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        User user = currentUser.getUserProfile();
        Cookbook cookbook = cookbookService.getByPublicId(publicId);

        if (!cookbookService.canUserEdit(cookbook, user)) {
            redirectAttributes.addFlashAttribute("errorMessage", "You have view-only access to this cookbook.");
            return "redirect:/cookbooks/" + publicId;
        }

        cookbookService.removeRecipeFromCookbook(cookbook, recipeId);
        redirectAttributes.addFlashAttribute("successMessage", "Recipe removed from cookbook.");
        return "redirect:/cookbooks/" + publicId;
    }

    @PostMapping("/{publicId}/share")
    public String shareCookbook(@PathVariable UUID publicId,
                                @RequestParam Integer targetUserId,
                                @RequestParam Integer accessLevelId,
                                @AuthenticationPrincipal RecipeUserDetails currentUser,
                                RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        User owner = currentUser.getUserProfile();
        Cookbook cookbook = cookbookService.getByPublicId(publicId);

        if (!cookbook.getUser().getUserId().equals(owner.getUserId())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Only the owner can share this cookbook.");
            return "redirect:/cookbooks/" + publicId;
        }

        if (targetUserId.equals(owner.getUserId())) {
            redirectAttributes.addFlashAttribute("errorMessage", "You already own this cookbook.");
            return "redirect:/cookbooks/" + publicId;
        }

        userRepository.findById(targetUserId).ifPresentOrElse(targetUser -> {
            AccessLevel level = accessLevelRepository.findById(accessLevelId).orElseThrow();
            cookbookService.shareWithUser(cookbook, targetUser, level);
            redirectAttributes.addFlashAttribute("successMessage", "Shared cookbook with " + targetUser.getDisplayName() + ".");
        }, () -> redirectAttributes.addFlashAttribute("errorMessage", "Selected user not found."));

        return "redirect:/cookbooks/" + publicId;
    }

    @PostMapping("/{publicId}/shares/{shareId}/remove")
    public String removeShare(@PathVariable UUID publicId,
                              @PathVariable Integer shareId,
                              @AuthenticationPrincipal RecipeUserDetails currentUser,
                              RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        User domainUser = currentUser.getUserProfile();
        Cookbook cookbook = cookbookService.getByPublicId(publicId);

        boolean isOwner = cookbook.getUser().getUserId().equals(domainUser.getUserId());
        boolean isSelfRemoval = cookbook.getShares().stream()
                .anyMatch(s -> s.getCookbookShareId().equals(shareId)
                        && s.getSharedUser() != null
                        && s.getSharedUser().getUserId().equals(domainUser.getUserId()));

        if (!isOwner && !isSelfRemoval) {
            redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to remove this share.");
            return "redirect:/cookbooks/" + publicId;
        }

        cookbookService.removeShare(cookbook, shareId);

        if (isSelfRemoval && !isOwner) {
            redirectAttributes.addFlashAttribute("successMessage", "You have left \"" + cookbook.getTitle() + "\".");
            return "redirect:/cookbooks";
        }

        redirectAttributes.addFlashAttribute("successMessage", "Collaborator removed.");
        return "redirect:/cookbooks/" + publicId;
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public String handleNotFound(RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("errorMessage", "That cookbook could not be found.");
        return "redirect:/cookbooks";
    }
}
