package com.braindribbler.recipe.repository.recipe;

import com.braindribbler.recipe.domain.recipe.CookbookRecipe;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CookbookRecipeRepository extends JpaRepository<CookbookRecipe, Integer> {

    Optional<CookbookRecipe> findByCookbook_CookbookIdAndRecipe_RecipeId(Integer cookbookId, Integer recipeId);

    @EntityGraph(attributePaths = {"recipe", "recipe.user", "recipe.recipeCategory", "recipe.recipeVisibility"})
    List<CookbookRecipe> findByCookbook_CookbookIdOrderBySavedAtDesc(Integer cookbookId);

    boolean existsByCookbook_CookbookIdAndRecipe_RecipeId(Integer cookbookId, Integer recipeId);

    @Query("""
            SELECT COUNT(cr) > 0 FROM CookbookRecipe cr
            JOIN cr.cookbook c
            LEFT JOIN c.shares s
            WHERE cr.recipe.recipeId = :recipeId
              AND (c.user.userId = :userId OR s.sharedUser.userId = :userId)
            """)
    boolean isRecipeSavedInAnyAccessibleCookbook(@Param("recipeId") Integer recipeId, @Param("userId") Integer userId);

    @Query("""
            SELECT DISTINCT c.cookbookId FROM CookbookRecipe cr
            JOIN cr.cookbook c
            LEFT JOIN c.shares s
            LEFT JOIN s.accessLevel al
            WHERE cr.recipe.recipeId = :recipeId
              AND (
                  c.user.userId = :userId
                  OR (s.sharedUser.userId = :userId AND UPPER(al.accessName) IN ('EDIT', 'EDITOR'))
              )
            """)
    List<Integer> findSavedCookbookIdsForUserAndRecipe(@Param("recipeId") Integer recipeId, @Param("userId") Integer userId);
}
