package com.braindribbler.recipe.repository.mealplan;

import com.braindribbler.recipe.domain.mealplan.StoreCategoryLayout;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StoreCategoryLayoutRepository extends JpaRepository<StoreCategoryLayout, Integer> {
    @EntityGraph(attributePaths = {"groceryCategory", "userCategory"})
    List<StoreCategoryLayout> findByStore_StoreIdOrderByDisplayOrderAsc(Integer storeId);
}
