package com.braindribbler.recipe.controller.mealplan;

import com.braindribbler.recipe.domain.auth.User;
import com.braindribbler.recipe.domain.mealplan.UserStore;
import com.braindribbler.recipe.security.RecipeUserDetails;
import com.braindribbler.recipe.service.mealplan.StoreLayoutService;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.UUID;

@Controller
@RequestMapping("/stores")
public class StoreLayoutController {

    private final StoreLayoutService storeLayoutService;

    public StoreLayoutController(StoreLayoutService storeLayoutService) {
        this.storeLayoutService = storeLayoutService;
    }

    @GetMapping
    public String listStores(Model model, @AuthenticationPrincipal RecipeUserDetails currentUser) {
        if (currentUser == null) return "redirect:/login";
        User user = currentUser.getUserProfile();

        model.addAttribute("stores", storeLayoutService.getUserStores(user.getUserId()));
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

        if (!store.getUser().getUserId().equals(user.getUserId())) {
            redirectAttributes.addFlashAttribute("errorMessage", "You do not have access to that store layout.");
            return "redirect:/stores";
        }

        storeLayoutService.syncMissingCategoriesForStore(store);
        UserStore refreshed = storeLayoutService.getStoreByPublicId(publicId);

        model.addAttribute("store", refreshed);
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
            redirectAttributes.addFlashAttribute("errorMessage", "Unauthorized.");
            return "redirect:/stores";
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

        if (!store.getUser().getUserId().equals(user.getUserId())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Unauthorized.");
            return "redirect:/stores";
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
            redirectAttributes.addFlashAttribute("errorMessage", "Unauthorized.");
            return "redirect:/stores";
        }

        String name = store.getStoreName();
        storeLayoutService.deleteStore(store);
        redirectAttributes.addFlashAttribute("successMessage", "Deleted store layout \"" + name + "\".");
        return "redirect:/stores";
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public String handleNotFound(RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("errorMessage", "That store layout could not be found.");
        return "redirect:/stores";
    }
}
