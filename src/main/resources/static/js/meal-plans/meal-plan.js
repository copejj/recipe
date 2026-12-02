document.addEventListener("DOMContentLoaded", () => {
    const planApp = document.getElementById("mealPlanApp");
    const planId = planApp ? planApp.dataset.planPublicId : "default";
    const cookbooksBaseUrl = planApp?.dataset.cookbooksUrl || "/meal-plans/cookbooks";

    // 1. Initialize Select2 for Cookbook Filter & Recipe Selector
    const cookbookSelect = document.getElementById("cookbookFilter");
    const recipeSelect = document.getElementById("recipeId");

    if (window.jQuery && $.fn.select2) {
        $(".select2-enable").select2({ width: "100%" });
    }

    const cookbookCache = new Map();
    if (recipeSelect) {
        const initialOptions = Array.from(recipeSelect.querySelectorAll("option"))
            .filter((opt) => opt.value !== "")
            .map((opt) => ({ recipeId: opt.value, title: opt.textContent.trim() }));
        cookbookCache.set("", initialOptions);
    }

    function renderRecipeOptions(recipes) {
        if (!recipeSelect) return;
        const sorted = [...recipes].sort((a, b) =>
            a.title.localeCompare(b.title, undefined, { sensitivity: "base" })
        );

        recipeSelect.innerHTML = "";
        const placeholder = document.createElement("option");
        placeholder.value = "";
        placeholder.textContent = sorted.length ? "-- Choose a Recipe --" : "-- No Recipes in Cookbook --";
        recipeSelect.appendChild(placeholder);

        sorted.forEach((r) => {
            const opt = document.createElement("option");
            opt.value = String(r.recipeId);
            opt.textContent = r.title;
            recipeSelect.appendChild(opt);
        });

        if (window.jQuery && $.fn.select2) {
            $(recipeSelect).trigger("change.select2");
        }
    }

    if (cookbookSelect && recipeSelect) {
        $(cookbookSelect).on("change", async function () {
            const cbId = this.value || "";
            if (cookbookCache.has(cbId)) {
                renderRecipeOptions(cookbookCache.get(cbId));
                return;
            }
            try {
                const resp = await fetch(`${cookbooksBaseUrl}/${encodeURIComponent(cbId)}/recipes`, {
                    headers: { "Accept": "application/json" }
                });
                if (!resp.ok) throw new Error("Failed to load cookbook recipes");
                const data = await resp.json();
                cookbookCache.set(cbId, data);
                renderRecipeOptions(data);
            } catch (e) {
                renderRecipeOptions([]);
            }
        });
    }

    // 2. Toggle optional "Until" date when recurrence != NONE
    const recurrenceSelect = document.getElementById("recurrenceType");
    const recurrenceEndGroup = document.getElementById("recurrenceEndDateGroup");
    function syncRecurrenceEndVisibility() {
        if (!recurrenceSelect || !recurrenceEndGroup) return;
        recurrenceEndGroup.classList.toggle("hide-cell", recurrenceSelect.value === "NONE");
    }
    if (recurrenceSelect) {
        recurrenceSelect.addEventListener("change", syncRecurrenceEndVisibility);
        syncRecurrenceEndVisibility();
    }

    // 3. Persist last-used Date, Meal, Repeat & Servings in sessionStorage
    const addPrefsKey = `meal_plan_add_prefs_${planId}`;
    const dateInput = document.getElementById("scheduledDate");
    const mealSelect = document.getElementById("mealType");
    const servingsInput = document.getElementById("servingsOverride");
    const addRecipeForm = recipeSelect ? recipeSelect.closest("form") : null;

    try {
        const raw = sessionStorage.getItem(addPrefsKey);
        if (raw) {
            const prefs = JSON.parse(raw);
            if (cookbookSelect && prefs.cookbookId) {
                cookbookSelect.value = prefs.cookbookId;
                if (window.jQuery && $.fn.select2) {
                    $(cookbookSelect).trigger("change");
                }
            }
            if (dateInput && prefs.scheduledDate) dateInput.value = prefs.scheduledDate;
            if (mealSelect && prefs.mealType) mealSelect.value = prefs.mealType;
            if (recurrenceSelect && prefs.recurrenceType) {
                recurrenceSelect.value = prefs.recurrenceType;
                syncRecurrenceEndVisibility();
            }
            if (servingsInput && prefs.servingsOverride) servingsInput.value = prefs.servingsOverride;
        }
    } catch (e) { /* Ignore storage errors */ }

    if (addRecipeForm) {
        addRecipeForm.addEventListener("submit", () => {
            try {
                sessionStorage.setItem(addPrefsKey, JSON.stringify({
                    cookbookId: cookbookSelect ? cookbookSelect.value : "",
                    scheduledDate: dateInput ? dateInput.value : null,
                    mealType: mealSelect ? mealSelect.value : null,
                    recurrenceType: recurrenceSelect ? recurrenceSelect.value : "NONE",
                    servingsOverride: servingsInput ? servingsInput.value : null
                }));
            } catch (e) { /* Ignore storage errors */ }
        });
    }

    // 4. Show/Hide Past Dates Checkbox & Projection Window Selector
    const pastToggle = document.getElementById("togglePastDates");
    if (pastToggle) {
        pastToggle.addEventListener("change", () => {
            const showPast = pastToggle.checked;
            document.querySelectorAll("#scheduledMealsTable tr.is-past-meal").forEach((row) => {
                row.classList.toggle("hide-cell", !showPast);
            });
        });
    }

    const horizonSelect = document.getElementById("horizonDaysSelect");
    const horizonStorageKey = `meal_plan_horizon_${planId}`;
    if (horizonSelect) {
        const urlParams = new URLSearchParams(window.location.search);
        if (!urlParams.has("horizonDays")) {
            const savedHorizon = localStorage.getItem(horizonStorageKey);
            if (savedHorizon && savedHorizon !== horizonSelect.value) {
                urlParams.set("horizonDays", savedHorizon);
                window.location.replace(`${window.location.pathname}?${urlParams.toString()}`);
                return;
            }
        }
        horizonSelect.addEventListener("change", () => {
            localStorage.setItem(horizonStorageKey, horizonSelect.value);
            const nextParams = new URLSearchParams(window.location.search);
            nextParams.set("horizonDays", horizonSelect.value);
            window.location.href = `${window.location.pathname}?${nextParams.toString()}`;
        });
    }

    // 5. Perspective Tab Switching & Inline Row Edit/Cancel
    const tabButtons = document.querySelectorAll(".tab-btn");
    const tabPanels = document.querySelectorAll(".tab-panel");
    tabButtons.forEach((btn) => {
        btn.addEventListener("click", () => {
            tabButtons.forEach((b) => {
                b.classList.remove("active");
                b.setAttribute("aria-selected", "false");
            });
            tabPanels.forEach((panel) => panel.classList.add("hide-cell"));

            btn.classList.add("active");
            btn.setAttribute("aria-selected", "true");
            const target = document.getElementById(btn.dataset.target);
            if (target) {
                target.classList.remove("hide-cell");
                if (window.jQuery && $.fn.select2) {
                    $(target).find(".select2-enable").select2({ width: "100%" });
                }
            }
        });
    });

    function exitRowEditMode(row) {
        if (!row) return;
        row.classList.remove("is-editing-row");
        row.querySelectorAll(".meal-view-val").forEach((el) => el.classList.remove("hide-cell"));
        row.querySelectorAll(".meal-edit-val").forEach((el) => {
            el.classList.add("hide-cell");
            if ("disabled" in el) el.disabled = true;
        });
    }

    function enterRowEditMode(row) {
        if (!row) return;
        document.querySelectorAll("#scheduledMealsTable tr.is-editing-row").forEach((otherRow) => {
            if (otherRow !== row) exitRowEditMode(otherRow);
        });
        row.classList.add("is-editing-row");
        row.querySelectorAll(".meal-view-val").forEach((el) => el.classList.add("hide-cell"));
        row.querySelectorAll(".meal-edit-val").forEach((el) => {
            el.classList.remove("hide-cell");
            if ("disabled" in el) el.disabled = false;
        });
        const firstInput = row.querySelector("select.meal-edit-val, input.meal-edit-val");
        if (firstInput) firstInput.focus();
    }

    document.addEventListener("click", (event) => {
        const editBtn = event.target.closest(".js-edit-meal-btn");
        if (editBtn) {
            event.preventDefault();
            enterRowEditMode(editBtn.closest("tr"));
            return;
        }
        const cancelBtn = event.target.closest(".js-cancel-meal-btn");
        if (cancelBtn) {
            event.preventDefault();
            exitRowEditMode(cancelBtn.closest("tr"));
        }
    });
});
