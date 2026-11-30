package com.braindribbler.recipe.repository.recipe;

import com.braindribbler.recipe.domain.recipe.Cookbook;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CookbookRepository extends JpaRepository<Cookbook, Integer> {

    @EntityGraph(attributePaths = {"user", "recipeVisibility", "shares", "shares.sharedUser", "shares.accessLevel"})
    Optional<Cookbook> findByPublicId(UUID publicId);

    Optional<Cookbook> findByUser_UserIdAndIsDefaultTrue(Integer userId);

    @EntityGraph(attributePaths = {"user", "recipeVisibility", "savedRecipes", "savedRecipes.recipe", "savedRecipes.recipe.recipeVisibility", "savedRecipes.recipe.user"})
    List<Cookbook> findByUser_UserIdOrderByIsDefaultDescTitleAsc(Integer userId);

    @EntityGraph(attributePaths = {"user", "recipeVisibility", "savedRecipes", "savedRecipes.recipe", "savedRecipes.recipe.recipeVisibility", "savedRecipes.recipe.user"})
    @Query("""
            SELECT DISTINCT c FROM Cookbook c
            LEFT JOIN c.shares s
            WHERE c.user.userId = :userId
               OR s.sharedUser.userId = :userId
            ORDER BY c.isDefault DESC, c.title ASC
            """)
    List<Cookbook> findAccessibleCookbooks(@Param("userId") Integer userId);

    @EntityGraph(attributePaths = {"user", "recipeVisibility", "savedRecipes", "savedRecipes.recipe", "savedRecipes.recipe.recipeVisibility", "savedRecipes.recipe.user"})
    @Query("""
            SELECT c FROM Cookbook c
            WHERE c.recipeVisibility.visibilityName = 'public'
            ORDER BY c.updatedAt DESC
            """)
    List<Cookbook> findAllPublicCookbooks();
}
