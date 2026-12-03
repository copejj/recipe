package com.braindribbler.recipe.service.recipe;

import com.braindribbler.recipe.domain.auth.User;
import com.braindribbler.recipe.domain.recipe.*;
import com.braindribbler.recipe.dto.recipe.*;
import com.braindribbler.recipe.repository.recipe.*;

import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpSession;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;


@Service
public class RecipeService {
    private final RecipeRepository recipeRepository;
    private final IngredientRepository ingredientRepository;
    private final MeasurementRepository measurementRepository;
    private final RecipeVisibilityRepository visibilityRepository;
    private final RecipeCategoryRepository recipeCategoryRepository;
    private final CookbookRepository cookbookRepository;
    private final CookbookRecipeRepository cookbookRecipeRepository;
    private final UserRecipeNoteRepository userRecipeNoteRepository;

    public RecipeService(RecipeRepository recipeRepository,
            IngredientRepository ingredientRepository,
            MeasurementRepository measurementRepository,
            RecipeVisibilityRepository visibilityRepository,
            RecipeCategoryRepository recipeCategoryRepository,
            CookbookRepository cookbookRepository,
            CookbookRecipeRepository cookbookRecipeRepository,
            UserRecipeNoteRepository userRecipeNoteRepository) {
        this.recipeRepository = recipeRepository;
        this.ingredientRepository = ingredientRepository;
        this.measurementRepository = measurementRepository;
        this.visibilityRepository = visibilityRepository;
        this.recipeCategoryRepository = recipeCategoryRepository;
        this.cookbookRepository = cookbookRepository;
        this.cookbookRecipeRepository = cookbookRecipeRepository;
        this.userRecipeNoteRepository = userRecipeNoteRepository;
    }

    @Transactional(readOnly = true)
    public long getRecipeCountByUserId(Integer userId) {
        return recipeRepository.countCookbookRecipes(userId);
    }

    @Transactional(readOnly = true)
    public long getTotalRecipesCount() {
        return recipeRepository.count();
    }

    @Transactional(readOnly = true)
    public List<Measurement> getAllMeasurements() {
        return measurementRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<RecipeVisibility> getAllVisibilities() {
        return visibilityRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Recipe> getRecipesByCategoryId(Integer recipeCategoryId) {
        return recipeRepository.findByRecipeCategory_RecipeCategoryId(recipeCategoryId);
    }

    @Transactional
    public Recipe saveRecipeFromForm(RecipeForm form, User currentUser) {
        Recipe recipe = new Recipe();
        recipe.setTitle(form.getTitle());
        recipe.setSourceUrl(form.getSourceUrl());
        recipe.setDescription(form.getDescription());
        recipe.setServings(form.getServings());
        recipe.setRecipeNote(form.getRecipeNote());
        recipe.setUser(currentUser);

        RecipeVisibility visibility = visibilityRepository.findById(form.getRecipeVisibilityId())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Recipe visibility mapping not found for ID: " + form.getRecipeVisibilityId()));
        recipe.setRecipeVisibility(visibility);

        List<RecipeStep> targetSteps = new ArrayList<>();
        for (int i = 0; i < form.getSteps().size(); i++) {
            StepForm stepForm = form.getSteps().get(i);

            RecipeStep step = new RecipeStep();
            step.setRecipe(recipe);
            step.setStepNumber(i + 1);
            step.setInstructionText(stepForm.getInstructionText());

            List<RecipeStepIngredient> stepIngredients = new ArrayList<>();
            for (IngredientForm ingForm : stepForm.getIngredients()) {
                if (ingForm.getIngredientId() == null || ingForm.getMeasurementId() == null) {
                    continue;
                }

                RecipeStepIngredient link = new RecipeStepIngredient();
                link.setRecipe(recipe);
                link.setRecipeStep(step);
                link.setAmount(ingForm.getAmount());
                link.setIngredientNote(ingForm.getIngredientNote());

                Ingredient ingredient = ingredientRepository.findById(ingForm.getIngredientId())
                        .orElseThrow(() -> new EntityNotFoundException(
                                "Master ingredient database entry missing: " + ingForm.getIngredientId()));
                link.setIngredient(ingredient);

                Measurement measurement = measurementRepository.findById(ingForm.getMeasurementId())
                        .orElseThrow(() -> new EntityNotFoundException(
                                "Measurement configuration unit missing: " + ingForm.getMeasurementId()));
                link.setMeasurement(measurement);

                stepIngredients.add(link);
            }
            step.setStepIngredients(stepIngredients);
            targetSteps.add(step);
        }
        recipe.setSteps(targetSteps);

        Recipe savedRecipe = recipeRepository.save(recipe);

        if (currentUser != null) {
            Cookbook defaultCookbook = getOrCreateDefaultCookbook(currentUser);
            recipeRepository.nativeSaveRecipeToCookbook(
                    defaultCookbook.getCookbookId(),
                    savedRecipe.getRecipeId(),
                    currentUser.getUserId());
        }

        return savedRecipe;
    }

    @Transactional(readOnly = true)
    public List<Recipe> getRecipesByUserId(Integer userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        return recipeRepository.findCookbookRecipes(userId);
    }

    @Transactional(readOnly = true)
    public Recipe getRecipeByPublicId(UUID publicId) {
        return recipeRepository.findByPublicId(publicId)
                .orElseThrow(() -> new jakarta.persistence.EntityNotFoundException(
                        "Recipe record not found for public ID: " + publicId));
    }

        @Transactional(readOnly = true)
    public RecipeForm prepareFormFromRecipe(Recipe recipe) {
        RecipeForm form = new RecipeForm();
        form.setTitle(recipe.getTitle());
        form.setSourceUrl(recipe.getSourceUrl());
        form.setDescription(recipe.getDescription());
        form.setServings(recipe.getServings());
        form.setRecipeNote(recipe.getRecipeNote());
        form.setRecipeVisibilityId(
            recipe.getRecipeVisibility() != null ? recipe.getRecipeVisibility().getRecipeVisibilityId() : null);

        form.setRecipeCategoryId(
            recipe.getRecipeCategory() != null ? recipe.getRecipeCategory().getRecipeCategoryId() : null);

        form.getSteps().clear();

        if (recipe.getSteps() != null) {
            for (RecipeStep step : recipe.getSteps()) {
                StepForm sf = new StepForm();
                sf.setInstructionText(step.getInstructionText());

                sf.getIngredients().clear();
                if (step.getStepIngredients() != null) {
                    for (RecipeStepIngredient si : step.getStepIngredients()) {
                        IngredientForm inf = new IngredientForm();
                        inf.setIngredientId(si.getIngredient() != null ? si.getIngredient().getIngredientId() : null);
                        inf.setAmount(si.getAmount());
                        inf.setMeasurementId(
                                si.getMeasurement() != null ? si.getMeasurement().getMeasurementId() : null);
                        inf.setIngredientNote(si.getIngredientNote());

                        if (si.getIngredient() != null) {
                            inf.setVerified(si.getIngredient().getIsVerified());
                            inf.setCreatedByUserId(si.getIngredient().getCreatedByUserId());
                        }

                        sf.getIngredients().add(inf);
                    }
                }
                form.getSteps().add(sf);
            }
        }
        return form;
    }

    @Transactional(readOnly = true)
    public Recipe getRecipeById(Integer recipeId) {
        return recipeRepository.findById(recipeId)
                .orElseThrow(() -> new EntityNotFoundException("Recipe not found with ID: " + recipeId));
    }

    @Transactional
    public Recipe saveOrUpdateRecipe(RecipeForm form, User creator) {
        Recipe recipe;

        boolean isNewRecipe = (form.getRecipeId() == null);
        if (isNewRecipe) {
            recipe = new Recipe();
            recipe.setUser(creator);
        } else {
            recipe = recipeRepository.findById(form.getRecipeId())
                    .orElseThrow(() -> new EntityNotFoundException("Recipe not found with ID: " + form.getRecipeId()));

            recipe.getSteps().clear();
            recipeRepository.saveAndFlush(recipe);
        }

        recipe.setTitle(form.getTitle().trim());
        recipe.setDescription(form.getDescription().trim());
        recipe.setServings(form.getServings());

        if (form.getSourceUrl() != null && !form.getSourceUrl().trim().isEmpty()) {
            recipe.setSourceUrl(form.getSourceUrl().trim());
        } else {
            recipe.setSourceUrl(null);
        }

        if (form.getRecipeNote() != null) {
            recipe.setRecipeNote(form.getRecipeNote().trim());
        } else {
            recipe.setRecipeNote(null);
        }

        if (form.getRecipeVisibilityId() != null) {
            recipe.setRecipeVisibility(visibilityRepository.findById(form.getRecipeVisibilityId())
                    .orElseThrow(() -> new EntityNotFoundException("Visibility profile missing")));
        }

        if (form.getRecipeCategoryId() != null) {
            recipe.setRecipeCategory(recipeCategoryRepository.findById(form.getRecipeCategoryId())
                    .orElseThrow(() -> new EntityNotFoundException("Selected recipe category mapping missing")));
        } else {
            recipe.setRecipeCategory(null);
        }

        if (form.getSteps() != null) {
            for (int i = 0; i < form.getSteps().size(); i++) {
                StepForm sf = form.getSteps().get(i);

                RecipeStep step = new RecipeStep();
                step.setRecipe(recipe);
                step.setStepNumber(i + 1);
                String text = sf.getInstructionText();
                step.setInstructionText(text != null ? text.trim() : "");

                if (sf.getIngredients() != null) {
                    for (IngredientForm inf : sf.getIngredients()) {
                        if (inf == null || inf.getIngredientId() == null || inf.getMeasurementId() == null)
                            continue;

                        RecipeStepIngredient si = new RecipeStepIngredient();
                        si.setRecipeStep(step);
                        si.setRecipe(recipe);
                        si.setAmount(inf.getAmount());
                        si.setIngredientNote(inf.getIngredientNote());

                        si.setIngredient(ingredientRepository.findById(inf.getIngredientId())
                                .orElseThrow(() -> new EntityNotFoundException("Ingredient missing")));
                        si.setMeasurement(measurementRepository.findById(inf.getMeasurementId())
                                .orElseThrow(() -> new EntityNotFoundException("Measurement unit missing")));

                        step.getStepIngredients().add(si);
                    }
                }
                recipe.getSteps().add(step);
            }
        }

        Recipe savedRecipe = recipeRepository.save(recipe);

        if (isNewRecipe && creator != null) {
            Cookbook defaultCookbook = getOrCreateDefaultCookbook(creator);
            recipeRepository.nativeSaveRecipeToCookbook(
                    defaultCookbook.getCookbookId(),
                    savedRecipe.getRecipeId(),
                    creator.getUserId());
        }

        return savedRecipe;
    }

    @Transactional
    public void deleteRecipeById(Integer recipeId) {
        if (!recipeRepository.existsById(recipeId)) {
            throw new EntityNotFoundException("Recipe not found with ID: " + recipeId);
        }
        recipeRepository.deleteById(recipeId);
    }

    public List<Ingredient> getAllIngredientsAlphabetical() {
        return ingredientRepository.findAllByOrderByIngredientNameAsc();
    }

    @Transactional(readOnly = true)
    public List<Recipe> searchByIngredientsOnHand(List<Integer> ingredientIds, User loggedInUser) {
        if (ingredientIds == null || ingredientIds.isEmpty()) {
            return Collections.emptyList();
        }

        boolean isLoggedIn = false;
        Integer currentUserId = null;
        if (loggedInUser != null) {
            isLoggedIn = true;
            currentUserId = loggedInUser.getUserId();
        }

        return recipeRepository.searchRecipesByIngredientsList(ingredientIds, isLoggedIn, currentUserId);
    }

    @Transactional(readOnly = true)
    public List<Recipe> getGeneralBrowsingPool(User loggedInUser) {
        boolean isLoggedIn = false;
        Integer currentUserId = null;
        if (loggedInUser != null) {
            isLoggedIn = true;
            currentUserId = loggedInUser.getUserId();
        }

        return recipeRepository.findAllPublicOrOwned(isLoggedIn, currentUserId);
    }

        @Transactional(readOnly = true)
    public List<RecipeStepIngredient> getAggregatedIngredients(Recipe recipe) {
        if (recipe == null || recipe.getSteps() == null) {
            return java.util.Collections.emptyList();
        }

        java.util.Map<Integer, RecipeStepIngredient> summaryMap = new java.util.LinkedHashMap<>();

        for (RecipeStep step : recipe.getSteps()) {
            if (step.getStepIngredients() != null) {
                for (RecipeStepIngredient si : step.getStepIngredients()) {
                    Integer ingredientId = si.getIngredient().getIngredientId();

                    if (summaryMap.containsKey(ingredientId)) {
                        RecipeStepIngredient existing = summaryMap.get(ingredientId);
                        if (existing.getAmount() != null && si.getAmount() != null) {
                            existing.setAmount(existing.getAmount().add(si.getAmount()));
                        }
                    } else {
                        RecipeStepIngredient detachedItem = new RecipeStepIngredient();
                        detachedItem.setIngredient(si.getIngredient());
                        detachedItem.setMeasurement(si.getMeasurement());
                        detachedItem.setAmount(si.getAmount());
                        detachedItem.setIngredientNote(si.getIngredientNote());
                        summaryMap.put(ingredientId, detachedItem);
                    }
                }
            }
        }

        return new java.util.ArrayList<>(summaryMap.values());
    }

    @Transactional(readOnly = true)
    public java.util.Map<String, List<RecipeStepIngredient>> getShoppingListIngredients(Recipe recipe) {
        if (recipe == null || recipe.getSteps() == null) {
            return java.util.Collections.emptyMap();
        }

        java.util.Map<String, List<RecipeStepIngredient>> categoryMap = new java.util.TreeMap<>();

        for (RecipeStep step : recipe.getSteps()) {
            if (step.getStepIngredients() != null) {
                for (RecipeStepIngredient si : step.getStepIngredients()) {
                    String categoryName = "Uncategorized";
                    if (si.getIngredient() != null && si.getIngredient().getGroceryCategory() != null) {
                        categoryName = si.getIngredient().getGroceryCategory().getCategoryName();
                    }

                    categoryMap.computeIfAbsent(categoryName, k -> new java.util.ArrayList<>());

                    List<RecipeStepIngredient> currentCategoryList = categoryMap.get(categoryName);
                    RecipeStepIngredient existingMatch = null;

                    for (RecipeStepIngredient existing : currentCategoryList) {
                        if (existing.getIngredient().getIngredientId().equals(si.getIngredient().getIngredientId())) {
                            existingMatch = existing;
                            break;
                        }
                    }

                    if (existingMatch != null) {
                        if (existingMatch.getAmount() != null && si.getAmount() != null) {
                            existingMatch.setAmount(existingMatch.getAmount().add(si.getAmount()));
                        }
                    } else {
                        RecipeStepIngredient detachedItem = new RecipeStepIngredient();
                        detachedItem.setIngredient(si.getIngredient());
                        detachedItem.setMeasurement(si.getMeasurement());
                        detachedItem.setAmount(si.getAmount());
                        detachedItem.setIngredientNote(si.getIngredientNote());
                        currentCategoryList.add(detachedItem);
                    }
                }
            }
        }

        return categoryMap;
    }

    @Transactional
    public void forceRecipePrivateByPublicUuid(UUID publicId) {
        Recipe recipe = recipeRepository.findByPublicId(publicId)
                .orElseThrow(() -> new IllegalArgumentException("Recipe not found with public UUID: " + publicId));

        applyPrivateVisibility(recipe);
    }

    @Transactional
    public void forceRecipePrivateBySequenceId(Integer recipeId) {
        Recipe recipe = recipeRepository.findById(recipeId)
                .orElseThrow(() -> new IllegalArgumentException("Recipe not found with ID: " + recipeId));

        applyPrivateVisibility(recipe);
    }

    private void applyPrivateVisibility(Recipe recipe) {
        RecipeVisibility privateVisibility = visibilityRepository.findByVisibilityName("private")
                .orElseThrow(() -> new IllegalStateException(
                        "Required visibility configuration 'private' is missing from lookups."));

        recipe.setRecipeVisibility(privateVisibility);
        recipeRepository.save(recipe);
    }

    @Transactional
    public Cookbook getOrCreateDefaultCookbook(User userEntity) {
        return cookbookRepository.findByUser_UserIdAndIsDefaultTrue(userEntity.getUserId())
                .orElseGet(() -> {
                    RecipeVisibility privateVisibility = visibilityRepository.findByVisibilityName("private")
                            .orElseThrow(() -> new IllegalStateException("Required visibility configuration 'private' not found."));
                    Cookbook defaultCookbook = new Cookbook();
                    defaultCookbook.setUser(userEntity);
                    defaultCookbook.setTitle("My Saved Recipes");
                    defaultCookbook.setDescription("Default personal cookbook");
                    defaultCookbook.setRecipeVisibility(privateVisibility);
                    defaultCookbook.setDefault(true);
                    return cookbookRepository.save(defaultCookbook);
                });
    }

    @Transactional
    public boolean toggleRecipeSaveStatus(Integer recipeId, User userEntity) {
        Recipe recipe = recipeRepository.findById(recipeId)
                .orElseThrow(() -> new jakarta.persistence.EntityNotFoundException("Recipe not found with ID: " + recipeId));

        if (recipe.getRecipeVisibility().getRecipeVisibilityId() != 1
                && !recipe.getUser().getUserId().equals(userEntity.getUserId())) {
            throw new IllegalArgumentException("Cannot save a restricted or private recipe belonging to another user.");
        }

        Cookbook defaultCookbook = getOrCreateDefaultCookbook(userEntity);
        boolean isInDefaultCookbook = cookbookRecipeRepository
                .existsByCookbook_CookbookIdAndRecipe_RecipeId(defaultCookbook.getCookbookId(), recipeId);

        if (isInDefaultCookbook) {
            recipeRepository.nativeUnsaveRecipeFromCookbook(defaultCookbook.getCookbookId(), recipeId);
            return false;
        } else {
            recipeRepository.nativeSaveRecipeToCookbook(defaultCookbook.getCookbookId(), recipeId, userEntity.getUserId());
            return true;
        }
    }

    @Transactional(readOnly = true)
    public boolean isRecipeSavedByUser(Integer recipeId, Integer userId) {
        if (recipeId == null || userId == null) {
            return false;
        }
        return cookbookRecipeRepository.isRecipeSavedInAnyAccessibleCookbook(recipeId, userId);
    }

    @Transactional
    public void incrementViewCount(Integer recipeId) {
        if (recipeId != null) {
            recipeRepository.incrementViewCount(recipeId);
        }
    }

    @Transactional
    public void incrementShareCount(Integer recipeId) {
        if (recipeId != null) {
            recipeRepository.incrementShareCount(recipeId);
        }
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public void recordRecipeView(Integer recipeId, boolean isSharedLink, String userAgent, HttpSession session) {
        if (recipeId == null || isSocialPreviewBot(userAgent)) {
            return;
        }

        String sessionKey = isSharedLink ? "sharedRecipesViewed" : "organicRecipesViewed";
        Set<Integer> trackedIds = (Set<Integer>) session.getAttribute(sessionKey);

        if (trackedIds == null) {
            trackedIds = new HashSet<>();
            session.setAttribute(sessionKey, trackedIds);
        }

        if (trackedIds.add(recipeId)) {
            if (isSharedLink) {
                recipeRepository.incrementSharedViewCount(recipeId);
            } else {
                recipeRepository.incrementViewCount(recipeId);
            }
        }
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public void recordRecipeShare(Integer recipeId, HttpSession session) {
        if (recipeId == null) {
            return;
        }

        Set<Integer> sharedIds = (Set<Integer>) session.getAttribute("recipesSharedByMe");
        if (sharedIds == null) {
            sharedIds = new HashSet<>();
            session.setAttribute("recipesSharedByMe", sharedIds);
        }

        if (sharedIds.add(recipeId)) {
            recipeRepository.incrementShareCount(recipeId);
        }
    }

    public boolean isSocialPreviewBot(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return false;
        }
        String ua = userAgent.toLowerCase();
        return ua.contains("facebookexternalhit")
            || ua.contains("whatsapp")
            || ua.contains("twitterbot")
            || ua.contains("slackbot")
            || ua.contains("discordbot")
            || ua.contains("linkedinbot")
            || ua.contains("telegrambot")
            || ua.contains("applebot");
    }

    @Transactional(readOnly = true)
    public Optional<UserRecipeNote> getUserRecipeNote(Integer userId, Integer recipeId) {
        if (userId == null || recipeId == null) {
            return Optional.empty();
        }
        return userRecipeNoteRepository.findByUser_UserIdAndRecipe_RecipeId(userId, recipeId);
    }

    @Transactional
    public UserRecipeNote saveUserRecipeNote(User userEntity, Integer recipeId, RecipeTryStatus tryStatus, String rawNote) {
        if (userEntity == null || userEntity.getUserId() == null) {
            throw new IllegalArgumentException("Authenticated user required.");
        }
        Recipe recipe = recipeRepository.findById(recipeId)
                .orElseThrow(() -> new EntityNotFoundException("Recipe not found with ID: " + recipeId));

        if (recipe.getRecipeVisibility().getRecipeVisibilityId() == 2
                && !recipe.getUser().getUserId().equals(userEntity.getUserId())) {
            throw new IllegalArgumentException("Cannot add notes to a private recipe owned by another user.");
        }

        RecipeTryStatus resolvedStatus = (tryStatus != null) ? tryStatus : RecipeTryStatus.HAVENT_TRIED;
        String cleanedNote = (rawNote != null && !rawNote.trim().isEmpty()) ? rawNote.trim() : null;

        Optional<UserRecipeNote> existingOpt = userRecipeNoteRepository
                .findByUser_UserIdAndRecipe_RecipeId(userEntity.getUserId(), recipeId);

        if (resolvedStatus == RecipeTryStatus.HAVENT_TRIED && cleanedNote == null) {
            existingOpt.ifPresent(userRecipeNoteRepository::delete);
            UserRecipeNote emptyDefault = new UserRecipeNote();
            emptyDefault.setTryStatus(RecipeTryStatus.HAVENT_TRIED);
            emptyDefault.setPrivateNote(null);
            return emptyDefault;
        }

        UserRecipeNote note = existingOpt.orElseGet(() -> {
            UserRecipeNote created = new UserRecipeNote();
            created.setUser(userEntity);
            created.setRecipe(recipe);
            return created;
        });

        note.setTryStatus(resolvedStatus);
        note.setPrivateNote(cleanedNote);
        note.setUpdatedAt(OffsetDateTime.now());
        return userRecipeNoteRepository.save(note);
    }

    @Transactional(readOnly = true)
    public Map<Integer, RecipeTryStatus> getUserTryStatusMap(Integer userId, List<Recipe> recipes) {
        if (userId == null || recipes == null || recipes.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Integer> recipeIds = new ArrayList<>(recipes.size());
        for (Recipe r : recipes) {
            if (r != null && r.getRecipeId() != null) {
                recipeIds.add(r.getRecipeId());
            }
        }
        if (recipeIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<UserRecipeNote> notes = userRecipeNoteRepository.findByUser_UserIdAndRecipe_RecipeIdIn(userId, recipeIds);
        Map<Integer, RecipeTryStatus> statusMap = new HashMap<>(notes.size());
        for (UserRecipeNote note : notes) {
            if (note.getRecipe() != null && note.getRecipe().getRecipeId() != null && note.getTryStatus() != null) {
                statusMap.put(note.getRecipe().getRecipeId(), note.getTryStatus());
            }
        }
        return statusMap;
    }
}
