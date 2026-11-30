package com.braindribbler.recipe.domain.recipe;

import com.braindribbler.recipe.domain.auth.User;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "cookbook_shares")
public class CookbookShare {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "cookbook_share_id")
    private Integer cookbookShareId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cookbook_id", nullable = false)
    private Cookbook cookbook;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shared_user_id")
    private User sharedUser;

    @Column(name = "shared_token_id", unique = true)
    private UUID sharedTokenId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "access_level_id", nullable = false)
    private AccessLevel accessLevel;

    @Column(name = "shared_at", nullable = false, updatable = false)
    private OffsetDateTime sharedAt = OffsetDateTime.now();

    public CookbookShare() {}

    public Integer getCookbookShareId() { return cookbookShareId; }
    public void setCookbookShareId(Integer cookbookShareId) { this.cookbookShareId = cookbookShareId; }

    public Cookbook getCookbook() { return cookbook; }
    public void setCookbook(Cookbook cookbook) { this.cookbook = cookbook; }

    public User getSharedUser() { return sharedUser; }
    public void setSharedUser(User sharedUser) { this.sharedUser = sharedUser; }

    public UUID getSharedTokenId() { return sharedTokenId; }
    public void setSharedTokenId(UUID sharedTokenId) { this.sharedTokenId = sharedTokenId; }

    public AccessLevel getAccessLevel() { return accessLevel; }
    public void setAccessLevel(AccessLevel accessLevel) { this.accessLevel = accessLevel; }

    public OffsetDateTime getSharedAt() { return sharedAt; }
    public void setSharedAt(OffsetDateTime sharedAt) { this.sharedAt = sharedAt; }
}
