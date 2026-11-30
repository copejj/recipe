package com.braindribbler.recipe.repository.recipe;

import com.braindribbler.recipe.domain.recipe.CookbookShare;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CookbookShareRepository extends JpaRepository<CookbookShare, Integer> {

    Optional<CookbookShare> findBySharedTokenId(UUID sharedTokenId);

    Optional<CookbookShare> findByCookbook_CookbookIdAndSharedUser_UserId(Integer cookbookId, Integer sharedUserId);

    List<CookbookShare> findByCookbook_CookbookId(Integer cookbookId);
}
