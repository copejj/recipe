package com.braindribbler.recipe.repository.recipe;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import com.braindribbler.recipe.domain.recipe.GroceryCategory;

public interface GroceryCategoryRepository extends JpaRepository<GroceryCategory, Integer> {
    List<GroceryCategory> findAllByOrderByDisplayOrderAsc();

    List<GroceryCategory> findAllByOrderByCategoryNameAsc();

    List<GroceryCategory> findByIsIngredientCategoryTrueOrderByDisplayOrderAsc();

    List<GroceryCategory> findByIsIngredientCategoryTrueOrderByCategoryNameAsc();
}
