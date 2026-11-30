package com.braindribbler.recipe.domain.recipe;

import com.braindribbler.recipe.domain.auth.User;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "cookbooks")
public class Cookbook {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "cookbook_id")
    private Integer cookbookId;

    @Column(name = "public_id", nullable = false, unique = true, updatable = false)
    private UUID publicId = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "title", nullable = false, columnDefinition = "text")
    private String title;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipe_visibility_id", nullable = false)
    private RecipeVisibility recipeVisibility;

    @Column(name = "is_default", nullable = false)
    private boolean isDefault = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    @OneToMany(mappedBy = "cookbook", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CookbookRecipe> savedRecipes = new ArrayList<>();

    @OneToMany(mappedBy = "cookbook", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CookbookShare> shares = new ArrayList<>();

    public Cookbook() {}

    public Integer getCookbookId() { return cookbookId; }
    public void setCookbookId(Integer cookbookId) { this.cookbookId = cookbookId; }

    public UUID getPublicId() { return publicId; }
    public void setPublicId(UUID publicId) { this.publicId = publicId; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public RecipeVisibility getRecipeVisibility() { return recipeVisibility; }
    public void setRecipeVisibility(RecipeVisibility recipeVisibility) { this.recipeVisibility = recipeVisibility; }

    public boolean isDefault() { return isDefault; }
    public void setDefault(boolean isDefault) { this.isDefault = isDefault; }

    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }

    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }

    public List<CookbookRecipe> getSavedRecipes() { return savedRecipes; }
    public void setSavedRecipes(List<CookbookRecipe> savedRecipes) { this.savedRecipes = savedRecipes; }

    public List<CookbookShare> getShares() { return shares; }
    public void setShares(List<CookbookShare> shares) { this.shares = shares; }

    @Transient
    public int getVisibleRecipeCount(User viewer) {
        if (this.savedRecipes == null || this.savedRecipes.isEmpty()) {
            return 0;
        }
        Integer viewerId = (viewer != null) ? viewer.getUserId() : null;
        boolean isCookbookEditor = false;
        if (viewerId != null) {
            if (this.user != null && this.user.getUserId().equals(viewerId)) {
                isCookbookEditor = true;
            } else if (this.shares != null) {
                isCookbookEditor = this.shares.stream()
                        .filter(s -> s.getSharedUser() != null && s.getSharedUser().getUserId().equals(viewerId))
                        .anyMatch(s -> {
                            String lvl = s.getAccessLevel() != null ? s.getAccessLevel().getAccessName() : "";
                            return "EDIT".equalsIgnoreCase(lvl) || "EDITOR".equalsIgnoreCase(lvl);
                        });
            }
        }

        final boolean editorAccess = isCookbookEditor;
        return (int) this.savedRecipes.stream()
                .map(CookbookRecipe::getRecipe)
                .filter(r -> r != null && r.getRecipeVisibility() != null)
                .filter(r -> {
                    int visId = r.getRecipeVisibility().getRecipeVisibilityId();
                    if (visId == 1) return true; // public
                    if (viewerId != null && r.getUser() != null && r.getUser().getUserId().equals(viewerId)) return true; // recipe author
                    return visId == 3 && editorAccess; // shared recipe for cookbook editors
                })
                .count();
    }
}
