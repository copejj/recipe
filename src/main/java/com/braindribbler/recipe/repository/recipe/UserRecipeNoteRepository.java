package com.braindribbler.recipe.repository.recipe;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.braindribbler.recipe.domain.recipe.UserRecipeNote;

import java.util.Collection;
import java.util.List;

public interface UserRecipeNoteRepository extends JpaRepository<UserRecipeNote, Integer> {
    Optional<UserRecipeNote> findByUser_UserIdAndRecipe_RecipeId(Integer userId, Integer recipeId);

    List<UserRecipeNote> findByUser_UserIdAndRecipe_RecipeIdIn(Integer userId, Collection<Integer> recipeIds);
}
