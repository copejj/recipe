package com.braindribbler.recipe.repository.mealplan;

import com.braindribbler.recipe.domain.mealplan.UserStore;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserStoreRepository extends JpaRepository<UserStore, Integer> {
    List<UserStore> findByUser_UserIdOrderByIsDefaultDescStoreNameAsc(Integer userId);

    Optional<UserStore> findByUser_UserIdAndIsDefaultTrue(Integer userId);

    @EntityGraph(attributePaths = {"user", "layouts", "layouts.groceryCategory", "layouts.userCategory"})
    Optional<UserStore> findByPublicId(UUID publicId);

    @Query("""
           SELECT DISTINCT s FROM UserStore s
           LEFT JOIN s.shares sh
           WHERE s.user.userId = :userId OR sh.sharedUser.userId = :userId
           ORDER BY s.isDefault DESC, s.storeName ASC
           """)
    List<UserStore> findAccessibleStores(@Param("userId") Integer userId);
}
