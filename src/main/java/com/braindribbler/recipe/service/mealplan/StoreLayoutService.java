package com.braindribbler.recipe.service.mealplan;

import com.braindribbler.recipe.domain.auth.User;
import com.braindribbler.recipe.domain.mealplan.*;
import com.braindribbler.recipe.domain.recipe.AccessLevel;
import com.braindribbler.recipe.domain.recipe.GroceryCategory;
import com.braindribbler.recipe.repository.mealplan.*;
import com.braindribbler.recipe.service.recipe.GroceryCategoryService;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class StoreLayoutService {

    private final UserStoreRepository userStoreRepository;
    private final UserStoreShareRepository userStoreShareRepository;
    private final UserCategoryRepository userCategoryRepository;
    private final StoreCategoryLayoutRepository layoutRepository;
    private final GroceryCategoryService groceryCategoryService;

    public StoreLayoutService(UserStoreRepository userStoreRepository,
                              UserStoreShareRepository userStoreShareRepository,
                              UserCategoryRepository userCategoryRepository,
                              StoreCategoryLayoutRepository layoutRepository,
                              GroceryCategoryService groceryCategoryService) {
        this.userStoreRepository = userStoreRepository;
        this.userStoreShareRepository = userStoreShareRepository;
        this.userCategoryRepository = userCategoryRepository;
        this.layoutRepository = layoutRepository;
        this.groceryCategoryService = groceryCategoryService;
    }

    @Transactional(readOnly = true)
    public List<UserStore> getUserStores(Integer userId) {
        return userStoreRepository.findByUser_UserIdOrderByIsDefaultDescStoreNameAsc(userId);
    }

    @Transactional(readOnly = true)
    public List<UserStore> getSharedWithMeStores(Integer userId) {
        return userStoreRepository.findAccessibleStores(userId).stream()
                .filter(s -> !s.getUser().getUserId().equals(userId))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UserStore> getAccessibleStores(Integer userId) {
        return userStoreRepository.findAccessibleStores(userId);
    }

    public boolean canUserView(UserStore store, User user) {
        if (store == null || user == null) return false;
        if (store.getUser().getUserId().equals(user.getUserId())) return true;
        return store.getShares().stream()
                .anyMatch(s -> s.getSharedUser() != null && s.getSharedUser().getUserId().equals(user.getUserId()));
    }

    public boolean canUserEdit(UserStore store, User user) {
        if (store == null || user == null) return false;
        if (store.getUser().getUserId().equals(user.getUserId())) return true;
        return store.getShares().stream()
                .filter(s -> s.getSharedUser() != null && s.getSharedUser().getUserId().equals(user.getUserId()))
                .anyMatch(s -> {
                    String level = s.getAccessLevel() != null ? s.getAccessLevel().getAccessName() : "";
                    return "EDIT".equalsIgnoreCase(level) || "EDITOR".equalsIgnoreCase(level);
                });
    }

    @Transactional
    public void shareWithUser(UserStore store, User targetUser, AccessLevel accessLevel) {
        UserStoreShare share = userStoreShareRepository
                .findByStore_StoreIdAndSharedUser_UserId(store.getStoreId(), targetUser.getUserId())
                .orElseGet(UserStoreShare::new);

        share.setStore(store);
        share.setSharedUser(targetUser);
        share.setAccessLevel(accessLevel);
        userStoreShareRepository.save(share);
    }

    @Transactional
    public void removeShare(UserStore store, Integer shareId) {
        store.getShares().removeIf(s -> s.getStoreShareId().equals(shareId));
        userStoreRepository.save(store);
    }
    @Transactional(readOnly = true)
    public List<UserCategory> getUserCategories(Integer userId) {
        return userCategoryRepository.findByUser_UserIdOrderByDisplayOrderAscCategoryNameAsc(userId);
    }

    @Transactional(readOnly = true)
    public UserStore getStoreByPublicId(UUID publicId) {
        return userStoreRepository.findByPublicId(publicId)
                .orElseThrow(() -> new EntityNotFoundException("Store layout not found."));
    }

    @Transactional
    public UserStore createStore(User owner, String storeName, boolean makeDefault) {
        if (makeDefault) {
            userStoreRepository.findByUser_UserIdAndIsDefaultTrue(owner.getUserId())
                    .ifPresent(existing -> {
                        existing.setDefault(false);
                        userStoreRepository.save(existing);
                    });
        }

        UserStore store = new UserStore();
        store.setUser(owner);
        store.setStoreName(storeName.trim());
        store.setDefault(makeDefault);
        UserStore saved = userStoreRepository.save(store);

        syncMissingCategoriesForStore(saved);
        return saved;
    }

    @Transactional
    public void syncMissingCategoriesForStore(UserStore store) {
        List<StoreCategoryLayout> existing = layoutRepository.findByStore_StoreIdOrderByDisplayOrderAsc(store.getStoreId());
        Set<Integer> mappedGlobalIds = existing.stream()
                .filter(l -> l.getGroceryCategory() != null)
                .map(l -> l.getGroceryCategory().getGroceryCategoryId())
                .collect(Collectors.toSet());
        Set<Integer> mappedUserCatIds = existing.stream()
                .filter(l -> l.getUserCategory() != null)
                .map(l -> l.getUserCategory().getUserCategoryId())
                .collect(Collectors.toSet());

        List<StoreCategoryLayout> additions = new ArrayList<>();
        for (GroceryCategory gc : groceryCategoryService.getAllCategoriesSorted()) {
            if (!mappedGlobalIds.contains(gc.getGroceryCategoryId())) {
                StoreCategoryLayout row = new StoreCategoryLayout();
                row.setStore(store);
                row.setGroceryCategory(gc);
                row.setDisplayOrder(gc.getDisplayOrder());
                additions.add(row);
            }
        }
        for (UserCategory uc : getUserCategories(store.getUser().getUserId())) {
            if (!mappedUserCatIds.contains(uc.getUserCategoryId())) {
                StoreCategoryLayout row = new StoreCategoryLayout();
                row.setStore(store);
                row.setUserCategory(uc);
                row.setDisplayOrder(uc.getDisplayOrder());
                additions.add(row);
            }
        }
        if (!additions.isEmpty()) {
            layoutRepository.saveAll(additions);
        }
    }

    @Transactional
    public UserCategory createUserCategory(User owner, String categoryName, Integer displayOrder) {
        String trimmed = categoryName.trim();
        if (userCategoryRepository.existsByUser_UserIdAndCategoryNameIgnoreCase(owner.getUserId(), trimmed)) {
            throw new IllegalArgumentException("You already have a custom category named \"" + trimmed + "\".");
        }
        UserCategory uc = new UserCategory();
        uc.setUser(owner);
        uc.setCategoryName(trimmed);
        uc.setDisplayOrder(displayOrder != null ? displayOrder : 500);
        UserCategory saved = userCategoryRepository.save(uc);

        for (UserStore store : getUserStores(owner.getUserId())) {
            syncMissingCategoriesForStore(store);
        }
        return saved;
    }

    @Transactional
    public void deleteUserCategory(User owner, Integer userCategoryId) {
        UserCategory uc = userCategoryRepository.findById(userCategoryId)
                .orElseThrow(() -> new EntityNotFoundException("Custom category not found."));
        if (!uc.getUser().getUserId().equals(owner.getUserId())) {
            throw new SecurityException("Unauthorized.");
        }
        userCategoryRepository.delete(uc);
    }

    @Transactional
    public void updateStoreSettings(UserStore store, String storeName, boolean makeDefault) {
        store.setStoreName(storeName.trim());
        if (makeDefault && !store.isDefault()) {
            userStoreRepository.findByUser_UserIdAndIsDefaultTrue(store.getUser().getUserId())
                    .ifPresent(existing -> {
                        existing.setDefault(false);
                        userStoreRepository.save(existing);
                    });
        }
        store.setDefault(makeDefault);
        userStoreRepository.save(store);
    }

    @Transactional
    public void saveStoreLayoutRows(UserStore store, List<Integer> layoutIds,
                                    List<String> customNames, List<Integer> orders) {
        Map<Integer, StoreCategoryLayout> byId = layoutRepository
                .findByStore_StoreIdOrderByDisplayOrderAsc(store.getStoreId())
                .stream()
                .collect(Collectors.toMap(l -> l.getLayoutId(), l -> l));


        for (int i = 0; i < layoutIds.size(); i++) {
            StoreCategoryLayout row = byId.get(layoutIds.get(i));
            if (row == null) continue;

            String rawName = (customNames != null && i < customNames.size()) ? customNames.get(i) : null;
            String defaultName = row.getDefaultName();
            if (rawName != null && !rawName.isBlank() && !rawName.trim().equals(defaultName)) {
                row.setCustomCategoryName(rawName.trim());
            } else {
                row.setCustomCategoryName(null);
            }

            int orderVal = (orders != null && i < orders.size() && orders.get(i) != null)
                    ? orders.get(i)
                    : ((i + 1) * 10);
            row.setDisplayOrder(orderVal);
        }
        layoutRepository.saveAll(byId.values());
    }

    @Transactional
    public void deleteStore(UserStore store) {
        userStoreRepository.delete(store);
    }
}
