package com.braindribbler.recipe.domain.recipe;

import java.time.OffsetDateTime;

import com.braindribbler.recipe.domain.auth.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "user_recipe_notes",
    uniqueConstraints = @UniqueConstraint(name = "uq_user_recipe_notes_user_recipe", columnNames = { "user_id", "recipe_id" })
)
public class UserRecipeNote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_recipe_note_id")
    private Integer userRecipeNoteId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipe_id", nullable = false)
    private Recipe recipe;

    @Enumerated(EnumType.STRING)
    @Column(name = "try_status", nullable = false, length = 20)
    private RecipeTryStatus tryStatus = RecipeTryStatus.HAVENT_TRIED;

    @Column(name = "private_note", columnDefinition = "text")
    private String privateNote;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    public UserRecipeNote() {
    }

    public Integer getUserRecipeNoteId() {
        return userRecipeNoteId;
    }

    public void setUserRecipeNoteId(Integer userRecipeNoteId) {
        this.userRecipeNoteId = userRecipeNoteId;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public Recipe getRecipe() {
        return recipe;
    }

    public void setRecipe(Recipe recipe) {
        this.recipe = recipe;
    }

    public RecipeTryStatus getTryStatus() {
        return tryStatus;
    }

    public void setTryStatus(RecipeTryStatus tryStatus) {
        this.tryStatus = (tryStatus != null) ? tryStatus : RecipeTryStatus.HAVENT_TRIED;
    }

    public String getPrivateNote() {
        return privateNote;
    }

    public void setPrivateNote(String privateNote) {
        this.privateNote = privateNote;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(OffsetDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
