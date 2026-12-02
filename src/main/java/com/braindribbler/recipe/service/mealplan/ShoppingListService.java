package com.braindribbler.recipe.service.mealplan;

import com.braindribbler.recipe.domain.auth.User;
import com.braindribbler.recipe.domain.mealplan.*;
import com.braindribbler.recipe.domain.recipe.*;
import com.braindribbler.recipe.repository.mealplan.ShoppingListItemRepository;
import com.braindribbler.recipe.repository.mealplan.ShoppingListRepository;
import com.braindribbler.recipe.repository.mealplan.ShoppingListShareRepository;
import com.braindribbler.recipe.repository.mealplan.StoreCategoryLayoutRepository;
import com.braindribbler.recipe.repository.mealplan.UserCategoryRepository;
import com.braindribbler.recipe.repository.mealplan.UserStoreRepository;
import com.braindribbler.recipe.service.recipe.IngredientService;
import com.braindribbler.recipe.service.recipe.MetadataLookupService;
import com.braindribbler.recipe.util.RecipeUtility;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ShoppingListService {
    private final ShoppingListRepository shoppingListRepository;
    private final ShoppingListItemRepository shoppingListItemRepository;
    private final ShoppingListShareRepository shoppingListShareRepository;
    private final ShoppingListSseService shoppingListSseService;
    private final MetadataLookupService metadataLookupService;
    private final IngredientService ingredientService;
    private final MealPlanRecipeScaler recipeScaler;
    private final UserStoreRepository userStoreRepository;
    private final StoreCategoryLayoutRepository storeCategoryLayoutRepository;
    private final UserCategoryRepository userCategoryRepository;
    private final MealPlanService mealPlanService;

    public ShoppingListService(ShoppingListRepository shoppingListRepository,
                               ShoppingListItemRepository shoppingListItemRepository,
                               ShoppingListShareRepository shoppingListShareRepository,
                               ShoppingListSseService shoppingListSseService,
                               MetadataLookupService metadataLookupService,
                               IngredientService ingredientService,
                               MealPlanRecipeScaler recipeScaler,
                               UserStoreRepository userStoreRepository,
                               StoreCategoryLayoutRepository storeCategoryLayoutRepository,
                               UserCategoryRepository userCategoryRepository,
                               MealPlanService mealPlanService) {
        this.shoppingListRepository = shoppingListRepository;
        this.shoppingListItemRepository = shoppingListItemRepository;
        this.shoppingListShareRepository = shoppingListShareRepository;
        this.shoppingListSseService = shoppingListSseService;
        this.metadataLookupService = metadataLookupService;
        this.ingredientService = ingredientService;
        this.recipeScaler = recipeScaler;
        this.userStoreRepository = userStoreRepository;
        this.storeCategoryLayoutRepository = storeCategoryLayoutRepository;
        this.userCategoryRepository = userCategoryRepository;
        this.mealPlanService = mealPlanService;
    }

    public ShoppingList getByPublicId(UUID publicId) {
        return shoppingListRepository.findByPublicId(publicId)
                .orElseThrow(() -> new EntityNotFoundException("Shopping list not found"));
    }

    @Transactional
    public ShoppingList generateOrSyncFromMealPlan(MealPlan plan, List<MealPlanRecipe> selectedEntries, User triggeredBy) {
        ShoppingList list = findOrCreateForMealPlan(plan);

        Set<Integer> checkedIngredientIds = list.getItems().stream()
                .filter(i -> Boolean.TRUE.equals(i.getIsChecked()) && i.getIngredient() != null)
                .map(i -> i.getIngredient().getIngredientId())
                .collect(Collectors.toSet());

        Set<Integer> hiddenIngredientIds = list.getItems().stream()
                .filter(i -> Boolean.TRUE.equals(i.getIsHidden()) && i.getIngredient() != null)
                .map(i -> i.getIngredient().getIngredientId())
                .collect(Collectors.toSet());

        // Keep manual store additions; replace recipe-aggregated rows
        list.getItems().removeIf(item -> !Boolean.TRUE.equals(item.getIsManualAddition()));

        List<Recipe> recipes = recipeScaler.prepareRecipesForAggregation(selectedEntries);
        Map<String, List<RecipeStepIngredient>> aggregated =
                RecipeUtility.aggregateAndPromoteShoppingList(recipes, metadataLookupService.getAllMeasurements());

        int order = 1;
        for (List<RecipeStepIngredient> aisleItems : aggregated.values()) {
            for (RecipeStepIngredient agg : aisleItems) {
                list.getItems().add(toPersistentItem(list, agg, triggeredBy, checkedIngredientIds, hiddenIngredientIds, order++));
            }
        }
        return shoppingListRepository.save(list);
    }

    @Transactional
    public ShoppingListItem addExtraItem(ShoppingList list, Ingredient ingredient, String customName,
                                         GroceryCategory category, BigDecimal amount, Measurement unit,
                                         String note, User addedBy) {
        ShoppingListItem item = new ShoppingListItem();
        item.setShoppingList(list);
        item.setIngredient(ingredient);
        item.setCustomItemName(ingredient == null ? customName.trim() : null);
        item.setGroceryCategory(resolveCategory(ingredient, category));
        item.setAmount(amount);
        item.setMeasurement(unit);
        item.setNote(note != null && !note.isBlank() ? note.trim() : null);
        item.setIsManualAddition(true);
        item.setAddedBy(addedBy);
        item.setSortOrder(list.getItems().size() + 1);

        list.getItems().add(item);
        return shoppingListItemRepository.save(item);
    }

    @Transactional
    public ShoppingListItem toggleItemChecked(Integer itemId) {
        ShoppingListItem item = shoppingListItemRepository.findById(itemId)
                .orElseThrow(() -> new EntityNotFoundException("Shopping list item not found"));
        boolean nextChecked = !Boolean.TRUE.equals(item.getIsChecked());
        item.setIsChecked(nextChecked);
        if (nextChecked) {
            item.setIsQuestioned(false);
        }
        return shoppingListItemRepository.save(item);
    }

    @Transactional
    public boolean toggleItemQuestioned(Integer itemId) {
        ShoppingListItem item = shoppingListItemRepository.findById(itemId)
                .orElseThrow(() -> new EntityNotFoundException("Shopping list item not found"));
        item.setIsQuestioned(!Boolean.TRUE.equals(item.getIsQuestioned()));
        shoppingListItemRepository.save(item);
        return item.getIsQuestioned();
    }

    @Transactional
    public boolean toggleItemHidden(Integer itemId) {
        ShoppingListItem item = shoppingListItemRepository.findById(itemId)
                .orElseThrow(() -> new EntityNotFoundException("Shopping list item not found"));
        boolean nextHidden = !Boolean.TRUE.equals(item.getIsHidden());
        item.setIsHidden(nextHidden);
        if (nextHidden) {
            item.setIsQuestioned(false);
        }
        shoppingListItemRepository.save(item);
        return nextHidden;
    }

    @Transactional
    public void deleteItem(Integer itemId) {
        shoppingListItemRepository.deleteById(itemId);
    }

    public Map<String, List<ShoppingListItem>> groupItemsByAisle(ShoppingList list) {
        Map<Integer, StoreCategoryLayout> globalLayouts = new HashMap<>();
        Map<Integer, StoreCategoryLayout> userCatLayouts = new HashMap<>();

        if (list.getStore() != null) {
            for (StoreCategoryLayout row : storeCategoryLayoutRepository
                    .findByStore_StoreIdOrderByDisplayOrderAsc(list.getStore().getStoreId())) {
                if (row.getGroceryCategory() != null) {
                    globalLayouts.put(row.getGroceryCategory().getGroceryCategoryId(), row);
                } else if (row.getUserCategory() != null) {
                    userCatLayouts.put(row.getUserCategory().getUserCategoryId(), row);
                }
            }
        }

        record AisleBucket(String label, int order) {}

        return list.getItems().stream()
                .collect(Collectors.groupingBy(item -> {
                    if (item.getUserCategory() != null) {
                        StoreCategoryLayout custom = userCatLayouts.get(item.getUserCategory().getUserCategoryId());
                        if (custom != null) {
                            return new AisleBucket(custom.getEffectiveName(), custom.getDisplayOrder());
                        }
                        return new AisleBucket(item.getUserCategory().getCategoryName(), item.getUserCategory().getDisplayOrder());
                    }
                    GroceryCategory gc = item.getGroceryCategory();
                    StoreCategoryLayout custom = globalLayouts.get(gc.getGroceryCategoryId());
                    if (custom != null) {
                        return new AisleBucket(custom.getEffectiveName(), custom.getDisplayOrder());
                    }
                    return new AisleBucket(gc.getCategoryName(), gc.getDisplayOrder());
                }))
                .entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<AisleBucket, List<ShoppingListItem>> e) -> e.getKey().order())
                        .thenComparing(e -> e.getKey().label(), String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toMap(
                        e -> e.getKey().label(),
                        e -> e.getValue().stream()
                                .sorted(Comparator.comparing(i -> i.getDisplayName().toLowerCase()))
                                .toList(),
                        (a, b) -> a,
                        LinkedHashMap::new
                ));
    }

    @Transactional
    public void setShoppingListStore(ShoppingList list, UUID storePublicId, User actor) {
        if (storePublicId == null) {
            list.setStore(null);
        } else {
            UserStore store = userStoreRepository.findByPublicId(storePublicId)
                    .orElseThrow(() -> new EntityNotFoundException("Store not found."));
            boolean isOwner = store.getUser().getUserId().equals(actor.getUserId());
            boolean isShared = store.getShares().stream()
                    .anyMatch(s -> s.getSharedUser() != null && s.getSharedUser().getUserId().equals(actor.getUserId()));
            if (!isOwner && !isShared) {
                throw new SecurityException("You do not have access to that store layout.");
            }
            list.setStore(store);
        }
        shoppingListRepository.save(list);
    }

    @Transactional
    public void moveItemCategory(Integer itemId, Integer groceryCategoryId, Integer userCategoryId) {
        ShoppingListItem item = shoppingListItemRepository.findById(itemId)
                .orElseThrow(() -> new EntityNotFoundException("Shopping list item not found."));

        if (userCategoryId != null) {
            UserCategory uc = userCategoryRepository.findById(userCategoryId)
                    .orElseThrow(() -> new EntityNotFoundException("Custom category not found."));
            item.setUserCategory(uc);
            if (item.getGroceryCategory() == null) {
                item.setGroceryCategory(resolveCategory(item.getIngredient(), null));
            }
        } else if (groceryCategoryId != null) {
            GroceryCategory gc = ingredientService.getAllGroceryCategoriesSortedByOrder().stream()
                    .filter(c -> c.getGroceryCategoryId().equals(groceryCategoryId))
                    .findFirst()
                    .orElseThrow(() -> new EntityNotFoundException("Grocery category not found."));
            item.setUserCategory(null);
            item.setGroceryCategory(gc);
        }
        shoppingListItemRepository.save(item);
    }

    private ShoppingListItem toPersistentItem(ShoppingList list, RecipeStepIngredient agg,
                                              User user, Set<Integer> checkedIds,
                                              Set<Integer> hiddenIds, int sortOrder) {
        ShoppingListItem item = new ShoppingListItem();
        item.setShoppingList(list);
        item.setIngredient(agg.getIngredient());
        item.setGroceryCategory(agg.getIngredient().getGroceryCategory());
        item.setAmount(agg.getAmount());
        item.setMeasurement(agg.getMeasurement());
        item.setNote(agg.getIngredientNote());
        item.setIsManualAddition(false);
        item.setAddedBy(user);
        item.setSortOrder(sortOrder);
        if (agg.getIngredient() != null) {
            Integer ingId = agg.getIngredient().getIngredientId();
            if (checkedIds.contains(ingId)) {
                item.setIsChecked(true);
            }
            if (hiddenIds.contains(ingId)) {
                item.setIsHidden(true);
            }
        }
        return item;
    }

    private GroceryCategory resolveCategory(Ingredient ingredient, GroceryCategory override) {
        if (override != null) return override;
        if (ingredient != null) return ingredient.getGroceryCategory();
        List<GroceryCategory> all = ingredientService.getAllGroceryCategoriesSortedByOrder();
        return all.stream()
                .filter(c -> c.getCategoryName().toLowerCase().contains("other"))
                .findFirst()
                .orElse(all.get(all.size() - 1));
    }

    @Transactional
    public void resetFromMealPlan(ShoppingList list, User triggeredBy) {
        if (list.getMealPlan() == null) {
            // Standalone list: keep all items, just reset checkmarks, skipped flags, and questions
            list.getItems().forEach(item -> {
                item.setIsChecked(false);
                item.setIsHidden(false);
                item.setIsQuestioned(false);
            });
            shoppingListRepository.save(list);
            return;
        }

        // Meal-plan-linked list: wipe items and reload fresh from the meal plan
        list.getItems().clear();
        shoppingListRepository.saveAndFlush(list);

        List<MealPlanRecipe> scheduledEntries = mealPlanService.buildProjectedOccurrences(list.getMealPlan(), 14).stream()
                .filter(occ -> !occ.past())
                .map(occ -> occ.entry())
                .toList();

        List<Recipe> recipes = recipeScaler.prepareRecipesForAggregation(scheduledEntries);
        Map<String, List<RecipeStepIngredient>> aggregated =
                RecipeUtility.aggregateAndPromoteShoppingList(recipes, metadataLookupService.getAllMeasurements());

        int order = 1;
        for (List<RecipeStepIngredient> aisleItems : aggregated.values()) {
            for (RecipeStepIngredient agg : aisleItems) {
                list.getItems().add(toPersistentItem(list, agg, triggeredBy, Collections.emptySet(), Collections.emptySet(), order++));
            }
        }
        shoppingListRepository.save(list);
    }

    @Transactional
    public void syncIfExistsForMealPlan(MealPlan plan, User triggeredBy) {
        shoppingListRepository.findFirstByMealPlan_MealPlanIdOrderByCreatedAtDesc(plan.getMealPlanId())
                .ifPresent(existingList -> {
                    List<MealPlanRecipe> scheduledEntries = mealPlanService.buildProjectedOccurrences(plan, 14).stream()
                            .filter(occ -> !occ.past())
                            .map(occ -> occ.entry())
                            .toList();

                    generateOrSyncFromMealPlan(plan, scheduledEntries, triggeredBy);
                });
    }

    public List<ShoppingList> getAccessibleShoppingLists(Integer userId) {
        return shoppingListRepository.findAllAccessibleByUserId(userId);
    }

    @Transactional
    public ShoppingList createStandaloneList(User owner, String listName) {
        ShoppingList list = new ShoppingList();
        list.setOwner(owner);
        list.setMealPlan(null);
        list.setListName(listName.trim());
        list.setStore(userStoreRepository.findByUser_UserIdAndIsDefaultTrue(owner.getUserId()).orElse(null));
        return shoppingListRepository.save(list);
    }

    private ShoppingList findOrCreateForMealPlan(MealPlan plan) {
        return shoppingListRepository.findFirstByMealPlan_MealPlanIdOrderByCreatedAtDesc(plan.getMealPlanId())
                .orElseGet(() -> {
                    ShoppingList created = new ShoppingList();
                    created.setMealPlan(plan);
                    created.setOwner(plan.getUser());
                    created.setListName(plan.getPlanName() + " Shopping List");
                    created.setStore(userStoreRepository.findByUser_UserIdAndIsDefaultTrue(plan.getUser().getUserId()).orElse(null));
                    return shoppingListRepository.save(created);
                });
    }

    @Transactional
    public void deleteShoppingList(ShoppingList list) {
        shoppingListSseService.broadcastListDeleted(list.getPublicId(), list.getListName());
        shoppingListRepository.delete(list);
    }

    @Transactional
    public void deleteIfExistsForMealPlan(MealPlan plan) {
        shoppingListRepository.findFirstByMealPlan_MealPlanIdOrderByCreatedAtDesc(plan.getMealPlanId())
                .ifPresent(this::deleteShoppingList);
    }

    @Transactional
    public ShoppingListItem addExtraItem(ShoppingList list, Integer ingredientId, String customName,
                                         String categorySelection, Integer groceryCategoryId,
                                         BigDecimal amount, Integer measurementId,
                                         String note, User addedBy) {
        GroceryCategory category = null;
        UserCategory userCategory = null;

        if (categorySelection != null && categorySelection.startsWith("u:")) {
            Integer uId = Integer.parseInt(categorySelection.substring(2));
            userCategory = userCategoryRepository.findById(uId).orElse(null);
        } else if (categorySelection != null && categorySelection.startsWith("g:")) {
            Integer gId = Integer.parseInt(categorySelection.substring(2));
            category = ingredientService.getGroceryCategoryById(gId);
        } else if (groceryCategoryId != null) {
            category = ingredientService.getGroceryCategoryById(groceryCategoryId);
        }

        Measurement unit = (measurementId != null)
                ? metadataLookupService.getAllMeasurements().stream()
                    .filter(m -> m.getMeasurementId().equals(measurementId))
                    .findFirst()
                    .orElse(null)
                : null;

        return addExtraItem(list, ingredientId, customName, category, userCategory, amount, unit, note, addedBy);
    }

    @Transactional
    public ShoppingListItem addExtraItem(ShoppingList list, Integer ingredientId, String customName,
                                         GroceryCategory category, UserCategory userCategory,
                                         BigDecimal amount, Measurement unit,
                                         String note, User addedBy) {
        Ingredient ingredient = (ingredientId != null)
                ? ingredientService.getIngredientById(ingredientId)
                : null;

        ShoppingListItem item = new ShoppingListItem();
        item.setShoppingList(list);
        item.setIngredient(ingredient);
        item.setCustomItemName(ingredient == null ? customName.trim() : null);
        item.setGroceryCategory(resolveCategory(ingredient, category));
        item.setUserCategory(userCategory);
        item.setAmount(amount);
        item.setMeasurement(unit);
        item.setNote(note != null && !note.isBlank() ? note.trim() : null);
        item.setIsManualAddition(true);
        item.setAddedBy(addedBy);
        item.setSortOrder(list.getItems().size() + 1);

        list.getItems().add(item);
        return shoppingListItemRepository.save(item);
    }

    @Transactional
    public void shareWithUser(ShoppingList list, User targetUser, AccessLevel accessLevel) {
        ShoppingListShare share = shoppingListShareRepository
                .findByShoppingList_ShoppingListIdAndSharedUser_UserId(list.getShoppingListId(), targetUser.getUserId())
                .orElseGet(ShoppingListShare::new);

        share.setShoppingList(list);
        share.setSharedUser(targetUser);
        share.setAccessLevel(accessLevel);
        shoppingListShareRepository.save(share);
    }

    @Transactional
    public void removeShare(ShoppingList list, Integer shareId) {
        list.getShares().removeIf(s -> s.getShoppingListShareId().equals(shareId));
        shoppingListRepository.save(list);
    }
}
