package com.braindribbler.recipe.service.recipe;

import com.braindribbler.recipe.domain.auth.User;
import com.braindribbler.recipe.domain.recipe.*;
import com.braindribbler.recipe.repository.recipe.*;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.*;

@Service
public class CookbookService {

    private final CookbookRepository cookbookRepository;
    private final CookbookShareRepository cookbookShareRepository;
    private final CookbookRecipeRepository cookbookRecipeRepository;
    private final RecipeRepository recipeRepository;
    private final RecipeVisibilityRepository visibilityRepository;

    public CookbookService(CookbookRepository cookbookRepository,
                           CookbookShareRepository cookbookShareRepository,
                           CookbookRecipeRepository cookbookRecipeRepository,
                           RecipeRepository recipeRepository,
                           RecipeVisibilityRepository visibilityRepository) {
        this.cookbookRepository = cookbookRepository;
        this.cookbookShareRepository = cookbookShareRepository;
        this.cookbookRecipeRepository = cookbookRecipeRepository;
        this.recipeRepository = recipeRepository;
        this.visibilityRepository = visibilityRepository;
    }

    @Transactional(readOnly = true)
    public Cookbook getByPublicId(UUID publicId) {
        return cookbookRepository.findByPublicId(publicId)
                .orElseThrow(() -> new EntityNotFoundException("Cookbook not found."));
    }

    @Transactional
    public Cookbook getOrCreateDefaultCookbook(User user) {
        return cookbookRepository.findByUser_UserIdAndIsDefaultTrue(user.getUserId())
                .orElseGet(() -> {
                    RecipeVisibility privateVisibility = visibilityRepository.findByVisibilityName("private")
                            .orElseThrow(() -> new IllegalStateException("Visibility 'private' missing."));
                    Cookbook defaultCookbook = new Cookbook();
                    defaultCookbook.setUser(user);
                    defaultCookbook.setTitle("My Saved Recipes");
                    defaultCookbook.setDescription("Default personal cookbook");
                    defaultCookbook.setRecipeVisibility(privateVisibility);
                    defaultCookbook.setDefault(true);
                    return cookbookRepository.save(defaultCookbook);
                });
    }

    @Transactional
    public List<Cookbook> getOwnedCookbooks(User user) {
        getOrCreateDefaultCookbook(user);
        return cookbookRepository.findByUser_UserIdOrderByIsDefaultDescTitleAsc(user.getUserId());
    }

    @Transactional(readOnly = true)
    public List<Cookbook> getSharedWithMeCookbooks(Integer userId) {
        return cookbookRepository.findAccessibleCookbooks(userId).stream()
                .filter(c -> !c.getUser().getUserId().equals(userId))
                .toList();
    }

    @Transactional
    public List<Cookbook> getAccessibleCookbooks(User user) {
        getOrCreateDefaultCookbook(user);
        return cookbookRepository.findAccessibleCookbooks(user.getUserId());
    }

    @Transactional(readOnly = true)
    public List<Cookbook> getPublicCookbooks() {
        return cookbookRepository.findAllPublicCookbooks();
    }

    @Transactional
    public Cookbook createCookbook(User owner, String title, String description, Integer visibilityId) {
        RecipeVisibility visibility = (visibilityId != null)
                ? visibilityRepository.findById(visibilityId)
                    .orElseThrow(() -> new EntityNotFoundException("Visibility not found."))
                : visibilityRepository.findByVisibilityName("private")
                    .orElseThrow(() -> new IllegalStateException("Visibility 'private' missing."));

        Cookbook cookbook = new Cookbook();
        cookbook.setUser(owner);
        cookbook.setTitle(title.trim());
        cookbook.setDescription(description != null && !description.isBlank() ? description.trim() : null);
        cookbook.setRecipeVisibility(visibility);
        cookbook.setDefault(false);
        return cookbookRepository.save(cookbook);
    }

    @Transactional
    public Cookbook updateCookbook(Cookbook cookbook, String title, String description, Integer visibilityId) {
        cookbook.setTitle(title.trim());
        cookbook.setDescription(description != null && !description.isBlank() ? description.trim() : null);

        if (visibilityId != null) {
            RecipeVisibility visibility = visibilityRepository.findById(visibilityId)
                    .orElseThrow(() -> new EntityNotFoundException("Visibility not found."));
            cookbook.setRecipeVisibility(visibility);
        }

        cookbook.setUpdatedAt(OffsetDateTime.now());
        return cookbookRepository.save(cookbook);
    }

    @Transactional
    public void deleteCookbook(Cookbook cookbook) {
        if (cookbook.isDefault()) {
            throw new IllegalArgumentException("Your default cookbook cannot be deleted.");
        }
        cookbookRepository.delete(cookbook);
    }
    @Transactional(readOnly = true)
    public List<Recipe> getVisibleRecipesInCookbook(Cookbook cookbook, User viewer) {
        Integer viewerId = (viewer != null) ? viewer.getUserId() : null;
        boolean isCookbookEditor = (viewer != null) && canUserEdit(cookbook, viewer);

        return cookbookRecipeRepository.findByCookbook_CookbookIdOrderBySavedAtDesc(cookbook.getCookbookId())
                .stream()
                .map(cr -> cr.getRecipe())
                .filter(recipe -> {
                    int visId = recipe.getRecipeVisibility().getRecipeVisibilityId();
                    if (visId == 1) return true;
                    if (viewerId != null && recipe.getUser().getUserId().equals(viewerId)) return true;
                    return visId == 3 && isCookbookEditor;
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Cookbook> getVisibleCookbooksForRecipe(Recipe recipe, User viewer) {
        if (recipe == null || recipe.getCookbookEntries() == null) {
            return Collections.emptyList();
        }
        return recipe.getCookbookEntries().stream()
                .map(cr -> cr.getCookbook())
                .filter(cb -> canUserView(cb, viewer))
                .distinct()
                .sorted(Comparator.comparing(cb -> cb.getTitle(), String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Transactional(readOnly = true)
    public Set<Integer> getSavedCookbookIdsForRecipe(Integer recipeId, Integer userId) {
        if (recipeId == null || userId == null) {
            return Collections.emptySet();
        }
        return new HashSet<>(cookbookRecipeRepository.findSavedCookbookIdsForUserAndRecipe(recipeId, userId));
    }

    @Transactional
    public void shareWithUser(Cookbook cookbook, User targetUser, AccessLevel accessLevel) {
        CookbookShare share = cookbookShareRepository
                .findByCookbook_CookbookIdAndSharedUser_UserId(cookbook.getCookbookId(), targetUser.getUserId())
                .orElseGet(CookbookShare::new);

        share.setCookbook(cookbook);
        share.setSharedUser(targetUser);
        share.setAccessLevel(accessLevel);
        cookbookShareRepository.save(share);
    }

    @Transactional
    public void removeShare(Cookbook cookbook, Integer shareId) {
        cookbook.getShares().removeIf(s -> s.getCookbookShareId().equals(shareId));
        cookbookRepository.save(cookbook);
    }

    public boolean canUserView(Cookbook cookbook, User user) {
        if (cookbook == null) return false;
        if (cookbook.getRecipeVisibility() != null
                && "public".equalsIgnoreCase(cookbook.getRecipeVisibility().getVisibilityName())) {
            return true;
        }
        if (user == null) return false;
        if (cookbook.getUser().getUserId().equals(user.getUserId())) return true;
        return cookbook.getShares().stream()
                .anyMatch(s -> s.getSharedUser() != null && s.getSharedUser().getUserId().equals(user.getUserId()));
    }

    public boolean canUserEdit(Cookbook cookbook, User user) {
        if (cookbook == null || user == null) return false;
        if (cookbook.getUser().getUserId().equals(user.getUserId())) return true;
        return cookbook.getShares().stream()
                .filter(s -> s.getSharedUser() != null && s.getSharedUser().getUserId().equals(user.getUserId()))
                .anyMatch(s -> {
                    String level = s.getAccessLevel() != null ? s.getAccessLevel().getAccessName() : "";
                    return "EDIT".equalsIgnoreCase(level) || "EDITOR".equalsIgnoreCase(level);
                });
    }

    @Transactional
    public List<Cookbook> getEditableCookbooks(User user) {
        getOrCreateDefaultCookbook(user);
        return cookbookRepository.findAccessibleCookbooks(user.getUserId()).stream()
                .filter(c -> canUserEdit(c, user))
                .toList();
    }

    @Transactional
    public void ensureAuthorRecipeInDefaultCookbook(Recipe recipe, User user) {
        if (recipe == null || user == null || recipe.getUser() == null) {
            return;
        }
        if (!recipe.getUser().getUserId().equals(user.getUserId())) {
            return;
        }
        Cookbook defaultCookbook = getOrCreateDefaultCookbook(user);
        boolean exists = cookbookRecipeRepository
                .existsByCookbook_CookbookIdAndRecipe_RecipeId(defaultCookbook.getCookbookId(), recipe.getRecipeId());
        if (!exists) {
            recipeRepository.nativeSaveRecipeToCookbook(
                    defaultCookbook.getCookbookId(), recipe.getRecipeId(), user.getUserId());
        }
    }

    @Transactional
    public List<String> setRecipeCookbooks(Integer recipeId, List<Integer> selectedCookbookIds, User actor) {
        Recipe recipe = recipeRepository.findById(recipeId)
                .orElseThrow(() -> new EntityNotFoundException("Recipe not found."));

        boolean isRecipeAuthor = recipe.getUser().getUserId().equals(actor.getUserId());
        int recipeVisId = recipe.getRecipeVisibility().getRecipeVisibilityId();
        if (recipeVisId != 1 && !isRecipeAuthor) {
            throw new IllegalArgumentException("Cannot save a private or restricted recipe belonging to another user.");
        }

        Set<Integer> targetIds = (selectedCookbookIds != null)
                ? new HashSet<>(selectedCookbookIds)
                : new HashSet<>();

        List<String> publicMismatchWarnings = new ArrayList<>();
        List<Cookbook> editableCookbooks = getEditableCookbooks(actor);

        for (Cookbook cb : editableCookbooks) {
            boolean isLockedDefaultForAuthor = isRecipeAuthor && cb.isDefault();
            boolean currentlySaved = cookbookRecipeRepository
                    .existsByCookbook_CookbookIdAndRecipe_RecipeId(cb.getCookbookId(), recipeId);
            boolean shouldBeSaved = isLockedDefaultForAuthor || targetIds.contains(cb.getCookbookId());

            if (shouldBeSaved && !currentlySaved) {
                recipeRepository.nativeSaveRecipeToCookbook(cb.getCookbookId(), recipeId, actor.getUserId());
            } else if (!shouldBeSaved && currentlySaved) {
                recipeRepository.nativeUnsaveRecipeFromCookbook(cb.getCookbookId(), recipeId);
            }

            if (shouldBeSaved && recipeVisId != 1 && cb.getRecipeVisibility().getRecipeVisibilityId() == 1) {
                publicMismatchWarnings.add(cb.getTitle());
            }
        }

        return publicMismatchWarnings;
    }

    @Transactional
    public void removeRecipeFromCookbook(Cookbook cookbook, Integer recipeId) {
        if (cookbook.isDefault()) {
            Recipe recipe = recipeRepository.findById(recipeId).orElse(null);
            if (recipe != null && recipe.getUser().getUserId().equals(cookbook.getUser().getUserId())) {
                throw new IllegalArgumentException("Recipes you created cannot be removed from your default cookbook.");
            }
        }
        recipeRepository.nativeUnsaveRecipeFromCookbook(cookbook.getCookbookId(), recipeId);
    }
}
