package com.braindribbler.recipe.controller.admin;

import com.braindribbler.recipe.domain.recipe.GroceryCategory;
import com.braindribbler.recipe.service.recipe.GroceryCategoryService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/admin/metadata/grocery/categories") 
@PreAuthorize("hasAuthority('can_moderate_recipe_metadata')")
public class GroceryCategoryController {

    private final GroceryCategoryService groceryCategoryService;

    public GroceryCategoryController(GroceryCategoryService groceryCategoryService) {
        this.groceryCategoryService = groceryCategoryService;
    }

    @GetMapping
    public String showCategoriesIndex(Model model) {
        model.addAttribute("categories", groceryCategoryService.getAllCategoriesSorted());
        return "admin/metadata/grocery-categories/list";
    }

    @PostMapping("/reorder")
    public String saveCategoryOrder(@RequestParam("categoryIds") List<Integer> categoryIds,
                                    @RequestParam(value = "displayOrders", required = false) List<Integer> displayOrders) {
        groceryCategoryService.reorderCategories(categoryIds, displayOrders);
        return "redirect:/admin/metadata/grocery/categories?reordered=true";
    }

    @GetMapping({"/edit", "/edit/{id}"})
    public String showEditForm(@PathVariable(value = "id", required = false) Integer id, Model model) {
        List<GroceryCategory> all = groceryCategoryService.getAllCategoriesSorted();
        GroceryCategory category;
        if (id != null) {
            category = all.stream()
                    .filter(c -> c.getGroceryCategoryId().equals(id))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Invalid Grocery Category Id: " + id));
        } else {
            category = new GroceryCategory();
            int nextOrder = all.stream().mapToInt(GroceryCategory::getDisplayOrder).max().orElse(0) + 10;
            category.setDisplayOrder(nextOrder);
        }

        model.addAttribute("category", category);
        return "admin/metadata/grocery-categories/edit";
    }

    @PostMapping({"/edit", "/edit/{id}"})
    public String saveOrUpdateCategory(@PathVariable(value = "id", required = false) Integer id,
                                       @RequestParam("categoryName") String name,
                                       @RequestParam(value = "displayOrder", required = false) Integer displayOrder,
                                       @RequestParam(value = "isIngredientCategory", defaultValue = "false") Boolean isIngredientCategory) {
        if (id != null) {
            groceryCategoryService.updateCategory(id, name, displayOrder, isIngredientCategory);
            return "redirect:/admin/metadata/grocery/categories?updated=true";
        } else {
            groceryCategoryService.createNewCategory(name, displayOrder, isIngredientCategory);
            return "redirect:/admin/metadata/grocery/categories?created=true";
        }
    }

    @PostMapping("/delete/{id}")
    public String removeCategory(@PathVariable("id") Integer id) {
        try {
            groceryCategoryService.deleteCategory(id);
            return "redirect:/admin/metadata/grocery/categories?deleted=true";
        } catch (Exception e) {
            return "redirect:/admin/metadata/grocery/categories?error=inUse";
        }
    }
}
