package com.braindribbler.recipe.repository.recipe;

import com.braindribbler.recipe.domain.recipe.Recipe;
import com.braindribbler.recipe.dto.recipe.RecipeSaveBreakdown;
import com.braindribbler.recipe.dto.recipe.RecipeStats;
import com.braindribbler.recipe.dto.recipe.SavedRecipeSummary;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecipeRepository extends JpaRepository<Recipe, Integer> {
    Optional<Recipe> findByPublicId(UUID publicId);

    List<Recipe> findByUserUserId(Long userId);

    List<Recipe> findByRecipeVisibilityVisibilityName(String visibilityName);

    List<Recipe> findByRecipeCategory_RecipeCategoryId(Integer recipeCategoryId);

    // 1. Fetches all comprehensive public/owned recipes for the main feed
    @Query(value = """
            SELECT r.* FROM recipes r
            JOIN recipe_visibility rv ON r.recipe_visibility_id = rv.recipe_visibility_id
            WHERE (
                rv.visibility_name = 'public'
                OR (:isLoggedIn = true AND rv.visibility_name = 'private' AND r.user_id = :currentUserId)
            )
            """, nativeQuery = true)
    List<Recipe> findAllPublicOrOwned(
            @Param("isLoggedIn") boolean isLoggedIn,
            @Param("currentUserId") Integer currentUserId);

    // 2. Ingredient correlation matching ("What's in my fridge?") ranked by max matching density
    @Query(value = """
            SELECT r.* FROM recipes r
            JOIN recipe_visibility rv ON r.recipe_visibility_id = rv.recipe_visibility_id
            JOIN recipe_step rs ON r.recipe_id = rs.recipe_id
            JOIN recipe_step_ingredient rsi ON rs.recipe_step_id = rsi.recipe_step_id
            WHERE rsi.ingredient_id IN (:ingredientIds) AND (
                rv.visibility_name = 'public'
                OR (:isLoggedIn = true AND rv.visibility_name = 'private' AND r.user_id = :currentUserId)
            )
            GROUP BY r.recipe_id
            ORDER BY COUNT(DISTINCT rsi.ingredient_id) DESC
            """, nativeQuery = true)
    List<Recipe> searchRecipesByIngredientsList(
            @Param("ingredientIds") List<Integer> ingredientIds,
            @Param("isLoggedIn") boolean isLoggedIn,
            @Param("currentUserId") Integer currentUserId);

    // 3. Clean JPQL Aggregate Constructor query with "Saved Me" and "I Saved" counts via Cookbooks
    @Query("""
            SELECT new com.braindribbler.recipe.dto.recipe.RecipeStats(
                CAST(COUNT(r) AS integer),
                CAST(COALESCE(SUM(CASE WHEN r.recipeVisibility.visibilityName = 'public' THEN 1 ELSE 0 END), 0) AS integer),
                CAST(COALESCE(SUM(CASE WHEN r.recipeVisibility.visibilityName = 'shared' THEN 1 ELSE 0 END), 0) AS integer),
                CAST(COALESCE(SUM(CASE WHEN r.recipeVisibility.visibilityName = 'private' THEN 1 ELSE 0 END), 0) AS integer),
                CAST(COALESCE((SELECT COUNT(DISTINCT cr2.cookbook.user.userId) FROM CookbookRecipe cr2 WHERE cr2.recipe.user.userId = :userId AND cr2.cookbook.user.userId <> :userId), 0) AS integer),
                CAST(COALESCE((SELECT COUNT(DISTINCT cr3.recipe.recipeId) FROM CookbookRecipe cr3 JOIN cr3.cookbook c3 LEFT JOIN c3.shares s3 WHERE (c3.user.userId = :userId OR s3.sharedUser.userId = :userId) AND cr3.recipe.user.userId <> :userId AND cr3.recipe.recipeVisibility.visibilityName IN ('public', 'shared')), 0) AS integer)
            )
            FROM Recipe r WHERE r.user.userId = :userId
            """)
    RecipeStats getRecipeStatsByUserId(@Param("userId") Integer userId);

    // 4. Per-recipe save count breakdown + user's own/shared cookbooks containing the recipe
    @Query("""
            SELECT new com.braindribbler.recipe.dto.recipe.RecipeSaveBreakdown(
                r.recipeId,
                r.publicId,
                r.title,
                v.visibilityName,
                (
                    SELECT LISTAGG(DISTINCT CONCAT(CAST(c2.publicId AS string), '::', c2.title), '||')
                        WITHIN GROUP (ORDER BY CONCAT(CAST(c2.publicId AS string), '::', c2.title))
                    FROM CookbookRecipe cr2
                    JOIN cr2.cookbook c2
                    LEFT JOIN c2.shares s2
                    WHERE cr2.recipe.recipeId = r.recipeId
                      AND (c2.user.userId = :userId OR s2.sharedUser.userId = :userId)
                ),
                r.createdAt,
                r.viewCount,
                r.sharedViewCount,
                r.shareCount,
                COUNT(DISTINCT c.user.userId)
            )
            FROM Recipe r
            JOIN r.recipeVisibility v
            LEFT JOIN r.cookbookEntries ce
            LEFT JOIN ce.cookbook c
            WHERE r.user.userId = :userId
            GROUP BY r.recipeId, r.publicId, r.title, v.visibilityName, r.createdAt, r.viewCount, r.sharedViewCount, r.shareCount
            ORDER BY COUNT(DISTINCT c.user.userId) DESC, r.viewCount DESC
            """)
    List<RecipeSaveBreakdown> getRecipeSaveBreakdownByUserId(@Param("userId") Integer userId);

    // 5. Distinct recipes created by OTHERS and saved in any cookbook owned by or shared with the user
    @Query("""
            SELECT new com.braindribbler.recipe.dto.recipe.SavedRecipeSummary(
                r.recipeId,
                r.title,
                author.displayName,
                LISTAGG(DISTINCT CONCAT(CAST(c.publicId AS string), '::', c.title), '||')
                    WITHIN GROUP (ORDER BY CONCAT(CAST(c.publicId AS string), '::', c.title)),
                r.createdAt
            )
            FROM CookbookRecipe cr
            JOIN cr.recipe r
            JOIN r.user author
            JOIN cr.cookbook c
            LEFT JOIN c.shares s
            WHERE (c.user.userId = :userId OR s.sharedUser.userId = :userId)
              AND author.userId <> :userId
              AND r.recipeVisibility.visibilityName IN ('public', 'shared')
            GROUP BY r.recipeId, r.title, author.displayName, r.createdAt
            ORDER BY r.title ASC
            """)
    List<SavedRecipeSummary> findSavedRecipesByUserId(@Param("userId") Integer userId);

    // 6. Fetches recipes owned by the user or saved in any cookbook owned by / shared with the user
    @Query("""
            SELECT DISTINCT r FROM Recipe r
            LEFT JOIN r.user u
            WHERE u.userId = :userId
               OR (r.recipeVisibility.visibilityName IN ('public', 'shared')
                   AND r.recipeId IN (
                       SELECT cr.recipe.recipeId FROM CookbookRecipe cr
                       JOIN cr.cookbook c
                       LEFT JOIN c.shares s
                       WHERE c.user.userId = :userId OR s.sharedUser.userId = :userId
                   ))
            """)
    List<Recipe> findCookbookRecipes(@Param("userId") Integer userId);

    @Query("""
            SELECT COUNT(DISTINCT r.recipeId)
            FROM Recipe r
            WHERE r.user.userId = :userId
               OR (r.recipeVisibility.visibilityName IN ('public', 'shared')
                   AND r.recipeId IN (
                       SELECT cr.recipe.recipeId FROM CookbookRecipe cr
                       JOIN cr.cookbook c
                       LEFT JOIN c.shares s
                       WHERE c.user.userId = :userId OR s.sharedUser.userId = :userId
                   ))
            """)
    long countCookbookRecipes(@Param("userId") Integer userId);

    @Modifying
    @Transactional
    @Query(value = """
            INSERT INTO recipe_saves (cookbook_id, recipe_id, added_by_user_id)
            VALUES (:cookbookId, :recipeId, :addedByUserId)
            ON CONFLICT (cookbook_id, recipe_id) DO NOTHING
            """, nativeQuery = true)
    void nativeSaveRecipeToCookbook(
            @Param("cookbookId") Integer cookbookId,
            @Param("recipeId") Integer recipeId,
            @Param("addedByUserId") Integer addedByUserId);

    @Modifying
    @Transactional
    @Query(value = """
            DELETE FROM recipe_saves
            WHERE cookbook_id = :cookbookId AND recipe_id = :recipeId
            """, nativeQuery = true)
    void nativeUnsaveRecipeFromCookbook(
            @Param("cookbookId") Integer cookbookId,
            @Param("recipeId") Integer recipeId);

    @Modifying
    @Transactional
    @Query("UPDATE Recipe r SET r.viewCount = r.viewCount + 1 WHERE r.recipeId = :recipeId")
    void incrementViewCount(@Param("recipeId") Integer recipeId);

    @Modifying
    @Transactional
    @Query("UPDATE Recipe r SET r.sharedViewCount = r.sharedViewCount + 1 WHERE r.recipeId = :recipeId")
    void incrementSharedViewCount(@Param("recipeId") Integer recipeId);

    @Modifying
    @Transactional
    @Query("UPDATE Recipe r SET r.shareCount = r.shareCount + 1 WHERE r.recipeId = :recipeId")
    void incrementShareCount(@Param("recipeId") Integer recipeId);

}
