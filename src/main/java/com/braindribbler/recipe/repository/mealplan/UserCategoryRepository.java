package com.braindribbler.recipe.repository.mealplan;

import com.braindribbler.recipe.domain.mealplan.UserCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserCategoryRepository extends JpaRepository<UserCategory, Integer> {
    List<UserCategory> findByUser_UserIdOrderByDisplayOrderAscCategoryNameAsc(Integer userId);

    boolean existsByUser_UserIdAndCategoryNameIgnoreCase(Integer userId, String categoryName);
}
