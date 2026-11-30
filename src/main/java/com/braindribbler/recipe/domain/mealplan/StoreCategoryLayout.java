package com.braindribbler.recipe.domain.mealplan;

import com.braindribbler.recipe.domain.recipe.GroceryCategory;
import jakarta.persistence.*;

@Entity
@Table(name = "store_category_layouts")
public class StoreCategoryLayout {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "layout_id")
    private Integer layoutId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_id", nullable = false)
    private UserStore store;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "grocery_category_id")
    private GroceryCategory groceryCategory;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_category_id")
    private UserCategory userCategory;

    @Column(name = "custom_category_name", columnDefinition = "text")
    private String customCategoryName;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder = 0;

    public StoreCategoryLayout() {}

    @Transient
    public String getDefaultName() {
        if (groceryCategory != null) return groceryCategory.getCategoryName();
        if (userCategory != null) return userCategory.getCategoryName();
        return "Other / Miscellaneous";
    }

    @Transient
    public String getEffectiveName() {
        return (customCategoryName != null && !customCategoryName.isBlank())
                ? customCategoryName
                : getDefaultName();
    }

    public Integer getLayoutId() { return layoutId; }
    public void setLayoutId(Integer layoutId) { this.layoutId = layoutId; }

    public UserStore getStore() { return store; }
    public void setStore(UserStore store) { this.store = store; }

    public GroceryCategory getGroceryCategory() { return groceryCategory; }
    public void setGroceryCategory(GroceryCategory groceryCategory) { this.groceryCategory = groceryCategory; }

    public UserCategory getUserCategory() { return userCategory; }
    public void setUserCategory(UserCategory userCategory) { this.userCategory = userCategory; }

    public String getCustomCategoryName() { return customCategoryName; }
    public void setCustomCategoryName(String customCategoryName) { this.customCategoryName = customCategoryName; }

    public Integer getDisplayOrder() { return displayOrder; }
    public void setDisplayOrder(Integer displayOrder) { this.displayOrder = displayOrder; }
}
