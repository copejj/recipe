package com.braindribbler.recipe.controller.mealplan;

import com.braindribbler.recipe.domain.auth.User;
import com.braindribbler.recipe.domain.mealplan.UserStore;
import com.braindribbler.recipe.domain.recipe.AccessLevel;
import com.braindribbler.recipe.repository.auth.UserRepository;
import com.braindribbler.recipe.repository.recipe.AccessLevelRepository;
import com.braindribbler.recipe.security.RecipeUserDetails;
import com.braindribbler.recipe.service.mealplan.StoreLayoutService;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/stores")
public class StoreLayoutController {

    private final StoreLayoutService storeLayoutService;
    private final UserRepository userRepository;
    private final AccessLevelRepository accessLevelRepository;

    public StoreLayoutController(StoreLayoutService storeLayoutService,
                                 UserRepository userRepository,
                                 AccessLevelRepository accessLevelRepository) {
        this.storeLayoutService = storeLayoutService;
        this.userRepository = userRepository;
        this.accessLevelRepository = accessLevelRepository;
    }

    @GetMapping
    public String listStores(Model model, @AuthenticationPrincipal RecipeUserDetails currentUser) {
        if (currentUser == null) return "redirect:/login";
        User user = currentUser.getUserProfile();

        model.addAttribute("stores", storeLayoutService.getUserStores(user.getUserId()));
        model.addAttribute("sharedStores", storeLayoutService.getSharedWithMeStores(user.getUserId()));
        model.addAttribute("userCategories", storeLayoutService.getUserCategories(user.getUserId()));
        model.addAttribute("currentUser", user);
        return "stores/index";
    }

    @PostMapping("/create")
    public String createStore(@RequestParam String storeName,
                              @RequestParam(defaultValue = "false") boolean isDefault,
                              @AuthenticationPrincipal RecipeUserDetails currentUser,
                              RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        if (storeName == null || storeName.isBlank()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Please enter a store name.");
            return "redirect:/stores";
        }

        UserStore created = storeLayoutService.createStore(currentUser.getUserProfile(), storeName, isDefault);
        redirectAttributes.addFlashAttribute("successMessage", "Created store layout \"" + created.getStoreName() + "\".");
        return "redirect:/stores/" + created.getPublicId();
    }

    @PostMapping("/categories/create")
    public String createUserCategory(@RequestParam String categoryName,
                                     @RequestParam(required = false) Integer displayOrder,
                                     @RequestParam(required = false) UUID returnStoreId,
                                     @AuthenticationPrincipal RecipeUserDetails currentUser,
                                     RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        if (categoryName == null || categoryName.isBlank()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Please enter a category name.");
            return (returnStoreId != null) ? "redirect:/stores/" + returnStoreId : "redirect:/stores";
        }

        try {
            storeLayoutService.createUserCategory(currentUser.getUserProfile(), categoryName, displayOrder);
            redirectAttributes.addFlashAttribute("successMessage", "Added custom aisle \"" + categoryName.trim() + "\".");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }

        return (returnStoreId != null) ? "redirect:/stores/" + returnStoreId : "redirect:/stores";
    }

    @PostMapping("/categories/{categoryId}/delete")
    public String deleteUserCategory(@PathVariable Integer categoryId,
                                     @RequestParam(required = false) UUID returnStoreId,
                                     @AuthenticationPrincipal RecipeUserDetails currentUser,
                                     RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        storeLayoutService.deleteUserCategory(currentUser.getUserProfile(), categoryId);
        redirectAttributes.addFlashAttribute("successMessage", "Custom aisle deleted.");
        return (returnStoreId != null) ? "redirect:/stores/" + returnStoreId : "redirect:/stores";
    }

    @GetMapping("/{publicId}")
    public String viewStore(@PathVariable UUID publicId,
                            Model model,
                            @AuthenticationPrincipal RecipeUserDetails currentUser,
                            RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        User user = currentUser.getUserProfile();
        UserStore store = storeLayoutService.getStoreByPublicId(publicId);

        if (!storeLayoutService.canUserView(store, user)) {
            redirectAttributes.addFlashAttribute("errorMessage", "You do not have access to that store layout.");
            return "redirect:/stores";
        }

        boolean isOwner = store.getUser().getUserId().equals(user.getUserId());
        boolean canEdit = storeLayoutService.canUserEdit(store, user);

        if (isOwner) {
            storeLayoutService.syncMissingCategoriesForStore(store);
            store = storeLayoutService.getStoreByPublicId(publicId);

            Set<Integer> alreadySharedIds = store.getShares().stream()
                    .filter(s -> s.getSharedUser() != null)
                    .map(s -> s.getSharedUser().getUserId())
                    .collect(Collectors.toSet());

            List<User> shareableUsers = userRepository.findShareableUsers(user.getUserId()).stream()
                    .filter(u -> !alreadySharedIds.contains(u.getUserId()))
                    .toList();

            model.addAttribute("shareableUsers", shareableUsers);
            model.addAttribute("accessLevels", accessLevelRepository.findAll());
        }

        model.addAttribute("store", store);
        model.addAttribute("isOwner", isOwner);
        model.addAttribute("canEdit", canEdit);
        model.addAttribute("userCategories", storeLayoutService.getUserCategories(user.getUserId()));
        model.addAttribute("currentUser", user);
        return "stores/view";
    }
    @PostMapping("/{publicId}/settings")
    public String updateStoreSettings(@PathVariable UUID publicId,
                                      @RequestParam String storeName,
                                      @RequestParam(defaultValue = "false") boolean isDefault,
                                      @AuthenticationPrincipal RecipeUserDetails currentUser,
                                      RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        User user = currentUser.getUserProfile();
        UserStore store = storeLayoutService.getStoreByPublicId(publicId);

        if (!store.getUser().getUserId().equals(user.getUserId())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Only the owner can edit store settings.");
            return "redirect:/stores/" + publicId;
        }

        if (storeName == null || storeName.isBlank()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Store name cannot be empty.");
            return "redirect:/stores/" + publicId;
        }

        storeLayoutService.updateStoreSettings(store, storeName, isDefault);
        redirectAttributes.addFlashAttribute("successMessage", "Store settings updated.");
        return "redirect:/stores/" + publicId;
    }

    @PostMapping("/{publicId}/layout")
    public String saveStoreLayout(@PathVariable UUID publicId,
                                  @RequestParam("layoutIds") List<Integer> layoutIds,
                                  @RequestParam(value = "customNames", required = false) List<String> customNames,
                                  @RequestParam(value = "displayOrders", required = false) List<Integer> displayOrders,
                                  @AuthenticationPrincipal RecipeUserDetails currentUser,
                                  RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        User user = currentUser.getUserProfile();
        UserStore store = storeLayoutService.getStoreByPublicId(publicId);

        if (!storeLayoutService.canUserEdit(store, user)) {
            redirectAttributes.addFlashAttribute("errorMessage", "You have view-only access to this store layout.");
            return "redirect:/stores/" + publicId;
        }

        storeLayoutService.saveStoreLayoutRows(store, layoutIds, customNames, displayOrders);
        redirectAttributes.addFlashAttribute("successMessage", "Aisle order and custom labels saved!");
        return "redirect:/stores/" + publicId;
    }

    @PostMapping("/{publicId}/delete")
    public String deleteStore(@PathVariable UUID publicId,
                              @AuthenticationPrincipal RecipeUserDetails currentUser,
                              RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        User user = currentUser.getUserProfile();
        UserStore store = storeLayoutService.getStoreByPublicId(publicId);

        if (!store.getUser().getUserId().equals(user.getUserId())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Only the owner can delete this store layout.");
            return "redirect:/stores/" + publicId;
        }

        String name = store.getStoreName();
        storeLayoutService.deleteStore(store);
        redirectAttributes.addFlashAttribute("successMessage", "Deleted store layout \"" + name + "\".");
        return "redirect:/stores";
    }

    @PostMapping("/{publicId}/share")
    public String shareStore(@PathVariable UUID publicId,
                             @RequestParam Integer targetUserId,
                             @RequestParam Integer accessLevelId,
                             @AuthenticationPrincipal RecipeUserDetails currentUser,
                             RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        User owner = currentUser.getUserProfile();
        UserStore store = storeLayoutService.getStoreByPublicId(publicId);

        if (!store.getUser().getUserId().equals(owner.getUserId())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Only the owner can share this store layout.");
            return "redirect:/stores/" + publicId;
        }

        if (targetUserId.equals(owner.getUserId())) {
            redirectAttributes.addFlashAttribute("errorMessage", "You already own this store layout.");
            return "redirect:/stores/" + publicId;
        }

        userRepository.findById(targetUserId).ifPresentOrElse(targetUser -> {
            AccessLevel level = accessLevelRepository.findById(accessLevelId).orElseThrow();
            storeLayoutService.shareWithUser(store, targetUser, level);
            redirectAttributes.addFlashAttribute("successMessage", "Shared store layout with " + targetUser.getDisplayName() + ".");
        }, () -> redirectAttributes.addFlashAttribute("errorMessage", "Selected user not found."));

        return "redirect:/stores/" + publicId;
    }

    @PostMapping("/{publicId}/shares/{shareId}/remove")
    public String removeShare(@PathVariable UUID publicId,
                              @PathVariable Integer shareId,
                              @AuthenticationPrincipal RecipeUserDetails currentUser,
                              RedirectAttributes redirectAttributes) {
        if (currentUser == null) return "redirect:/login";
        User domainUser = currentUser.getUserProfile();
        UserStore store = storeLayoutService.getStoreByPublicId(publicId);

        boolean isOwner = store.getUser().getUserId().equals(domainUser.getUserId());
        boolean isSelfRemoval = store.getShares().stream()
                .anyMatch(s -> s.getStoreShareId().equals(shareId)
                        && s.getSharedUser() != null
                        && s.getSharedUser().getUserId().equals(domainUser.getUserId()));

        if (!isOwner && !isSelfRemoval) {
            redirectAttributes.addFlashAttribute("errorMessage", "You are not authorized to remove this share.");
            return "redirect:/stores/" + publicId;
        }

        storeLayoutService.removeShare(store, shareId);

        if (isSelfRemoval && !isOwner) {
            redirectAttributes.addFlashAttribute("successMessage", "You have left \"" + store.getStoreName() + "\".");
            return "redirect:/stores";
        }

        redirectAttributes.addFlashAttribute("successMessage", "Collaborator removed.");
        return "redirect:/stores/" + publicId;
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public String handleNotFound(RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("errorMessage", "That store layout could not be found.");
        return "redirect:/stores";
    }
}
