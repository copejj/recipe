package com.braindribbler.recipe.domain.recipe;

import com.braindribbler.recipe.domain.auth.User;
import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "recipe_saves")
public class CookbookRecipe {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "recipe_save_id")
    private Integer recipeSaveId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cookbook_id", nullable = false)
    private Cookbook cookbook;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipe_id", nullable = false)
    private Recipe recipe;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "added_by_user_id")
    private User addedByUser;

    @Column(name = "saved_at", nullable = false, updatable = false)
    private OffsetDateTime savedAt = OffsetDateTime.now();

    public CookbookRecipe() {}

    public CookbookRecipe(Cookbook cookbook, Recipe recipe, User addedByUser) {
        this.cookbook = cookbook;
        this.recipe = recipe;
        this.addedByUser = addedByUser;
    }

    public Integer getRecipeSaveId() { return recipeSaveId; }
    public void setRecipeSaveId(Integer recipeSaveId) { this.recipeSaveId = recipeSaveId; }

    public Cookbook getCookbook() { return cookbook; }
    public void setCookbook(Cookbook cookbook) { this.cookbook = cookbook; }

    public Recipe getRecipe() { return recipe; }
    public void setRecipe(Recipe recipe) { this.recipe = recipe; }

    public User getAddedByUser() { return addedByUser; }
    public void setAddedByUser(User addedByUser) { this.addedByUser = addedByUser; }

    public OffsetDateTime getSavedAt() { return savedAt; }
    public void setSavedAt(OffsetDateTime savedAt) { this.savedAt = savedAt; }
}
