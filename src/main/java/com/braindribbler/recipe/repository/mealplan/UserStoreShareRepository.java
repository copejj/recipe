package com.braindribbler.recipe.repository.mealplan;

import com.braindribbler.recipe.domain.mealplan.UserStoreShare;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserStoreShareRepository extends JpaRepository<UserStoreShare, Integer> {
    Optional<UserStoreShare> findByStore_StoreIdAndSharedUser_UserId(Integer storeId, Integer sharedUserId);
}
