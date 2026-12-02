package com.braindribbler.recipe.domain.mealplan;

import com.braindribbler.recipe.domain.auth.User;
import com.braindribbler.recipe.domain.recipe.AccessLevel;
import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "user_store_shares")
public class UserStoreShare {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "store_share_id")
    private Integer storeShareId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_id", nullable = false)
    private UserStore store;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shared_user_id", nullable = false)
    private User sharedUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "access_level_id", nullable = false)
    private AccessLevel accessLevel;

    @Column(name = "shared_at", nullable = false, updatable = false)
    private OffsetDateTime sharedAt = OffsetDateTime.now();

    public UserStoreShare() {}

    public Integer getStoreShareId() { return storeShareId; }
    public void setStoreShareId(Integer storeShareId) { this.storeShareId = storeShareId; }

    public UserStore getStore() { return store; }
    public void setStore(UserStore store) { this.store = store; }

    public User getSharedUser() { return sharedUser; }
    public void setSharedUser(User sharedUser) { this.sharedUser = sharedUser; }

    public AccessLevel getAccessLevel() { return accessLevel; }
    public void setAccessLevel(AccessLevel accessLevel) { this.accessLevel = accessLevel; }

    public OffsetDateTime getSharedAt() { return sharedAt; }
    public void setSharedAt(OffsetDateTime sharedAt) { this.sharedAt = sharedAt; }
}
