package com.braindribbler.recipe.service.recipe;

import com.braindribbler.recipe.domain.recipe.GroceryCategory;
import com.braindribbler.recipe.repository.recipe.GroceryCategoryRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@Transactional
public class GroceryCategoryService {

    private final GroceryCategoryRepository groceryCategoryRepository;

    public GroceryCategoryService(GroceryCategoryRepository groceryCategoryRepository) {
        this.groceryCategoryRepository = groceryCategoryRepository;
    }

    @Cacheable(value = "groceryCategories", key = "'allByOrder'")
    @Transactional(readOnly = true)
    public List<GroceryCategory> getAllCategoriesSorted() {
        return groceryCategoryRepository.findAllByOrderByDisplayOrderAsc();
    }

    @Cacheable(value = "groceryCategories", key = "'ingredientsAlphabetical'")
    @Transactional(readOnly = true)
    public List<GroceryCategory> getIngredientCategoriesSorted() {
        return groceryCategoryRepository.findByIsIngredientCategoryTrueOrderByCategoryNameAsc();
    }

    @CacheEvict(value = "groceryCategories", allEntries = true)
    public GroceryCategory createNewCategory(String name, Integer displayOrder, Boolean isIngredientCategory) {
        GroceryCategory category = new GroceryCategory();
        category.setCategoryName(name.trim());
        category.setDisplayOrder(displayOrder != null ? displayOrder : 0);
        category.setIsIngredientCategory(isIngredientCategory != null ? isIngredientCategory : true);
        return groceryCategoryRepository.save(category);
    }

    @CacheEvict(value = "groceryCategories", allEntries = true)
    public void updateCategory(Integer id, String name, Integer displayOrder, Boolean isIngredientCategory) {
        GroceryCategory category = groceryCategoryRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Category not found with ID: " + id));

        category.setCategoryName(name.trim());
        if (displayOrder != null) {
            category.setDisplayOrder(displayOrder);
        }
        if (isIngredientCategory != null) {
            category.setIsIngredientCategory(isIngredientCategory);
        }
        groceryCategoryRepository.save(category);
    }

    @CacheEvict(value = "groceryCategories", allEntries = true)
    public void reorderCategories(List<Integer> categoryIds, List<Integer> displayOrders) {
        if (categoryIds == null) return;
        for (int i = 0; i < categoryIds.size(); i++) {
            Integer id = categoryIds.get(i);
            int order = (displayOrders != null && i < displayOrders.size() && displayOrders.get(i) != null)
                    ? displayOrders.get(i)
                    : ((i + 1) * 10);
            groceryCategoryRepository.findById(id).ifPresent(cat -> {
                cat.setDisplayOrder(order);
                groceryCategoryRepository.save(cat);
            });
        }
    }

    @CacheEvict(value = "groceryCategories", allEntries = true)
    public void saveAllCategories(List<GroceryCategory> categories) {
        if (categories != null) {
            for (GroceryCategory cat : categories) {
                this.updateCategory(
                        cat.getGroceryCategoryId(),
                        cat.getCategoryName(),
                        cat.getDisplayOrder(),
                        cat.getIsIngredientCategory());
            }
        }
    }

    @CacheEvict(value = "groceryCategories", allEntries = true)
    public void deleteCategory(Integer id) {
        if (!groceryCategoryRepository.existsById(id)) {
            throw new EntityNotFoundException("Category not found with ID: " + id);
        }
        groceryCategoryRepository.deleteById(id);
    }
}
