package com.braindribbler.recipe.repository.mealplan;

import com.braindribbler.recipe.domain.mealplan.UserStore;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserStoreRepository extends JpaRepository<UserStore, Integer> {
    List<UserStore> findByUser_UserIdOrderByIsDefaultDescStoreNameAsc(Integer userId);

    Optional<UserStore> findByUser_UserIdAndIsDefaultTrue(Integer userId);

    @EntityGraph(attributePaths = {"user", "layouts", "layouts.groceryCategory", "layouts.userCategory"})
    Optional<UserStore> findByPublicId(UUID publicId);
}
