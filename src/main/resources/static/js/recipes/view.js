/**
 * Recipe Profile Viewer View Mode Orchestrator
 * Manages tab toggling, metric conversion triggers, and delegates unit math to RecipeScalingEngine.
 */
$(document).ready(function () {
    const metaEl = document.getElementById("recipe-page-meta");
    const RECIPE_ID = metaEl ? Number(metaEl.dataset.recipeId) : 0;
    const RECIPE_IS_OWNER = metaEl ? metaEl.dataset.isOwner === "true" : false;
    const RECIPE_VISIBILITY_ID = metaEl ? Number(metaEl.dataset.visibilityId) : 1;
    const MEASUREMENT_MATRIX = window.RecipeScalingEngine
        ? window.RecipeScalingEngine.getMeasurementMatrix()
        : [];

    var storageKey = RECIPE_ID ? ("recipe_view_state_" + RECIPE_ID) : null;
    var currentActiveSystem = "original";
    var PREP_LAYOUT_KEY = "recipe_prep_layout_mode";

    function setPrepLayout(mode) {
        var targetMode = (mode === "tabular") ? "tabular" : "cards";
        var isTabular = (targetMode === "tabular");
        document.querySelectorAll(".js-prep-layout-btn").forEach(function (btn) {
            var isActive = (btn.dataset.prepLayout === targetMode);
            btn.classList.toggle("active", isActive);
            btn.setAttribute("aria-pressed", String(isActive));
        });
        $("#prepCardsView").toggleClass("hide-cell", isTabular);
        $("#prepTabularView").toggleClass("hide-cell", !isTabular);
    }

    var initialPrepLayout = "cards";
    try {
        var savedPrepLayout = localStorage.getItem(PREP_LAYOUT_KEY);
        if (savedPrepLayout === "tabular" || savedPrepLayout === "cards") {
            initialPrepLayout = savedPrepLayout;
        }
    } catch (e) { /* Ignore storage errors */ }
    setPrepLayout(initialPrepLayout);

    $(document).on("click", ".js-prep-layout-btn", function () {
        var mode = $(this).data("prep-layout");
        setPrepLayout(mode);
        try {
            localStorage.setItem(PREP_LAYOUT_KEY, mode);
        } catch (e) { /* Ignore storage errors */ }
        runLiveScalingEngine();
    });

    function setActiveTab(targetPanelId) {
        $(".tab-btn")
            .removeClass("active")
            .attr("aria-selected", "false");

        $('.tab-btn[data-target="' + targetPanelId + '"]')
            .addClass("active")
            .attr("aria-selected", "true");

        $(".tab-panel").addClass("hide-cell");
        $("#" + targetPanelId).removeClass("hide-cell");
    }

    function setActiveSystem(systemName) {
        currentActiveSystem = systemName;
        $(".system-toggle-btn")
            .removeClass("active")
            .attr("aria-pressed", "false");

        $('.system-toggle-btn[data-system="' + systemName + '"]')
            .addClass("active")
            .attr("aria-pressed", "true");
    }

    function saveViewState() {
        var checkedKeys = [];
        $(".shopping-item-checkbox").each(function () {
            if ($(this).is(":checked")) {
                checkedKeys.push(String($(this).data("item-key")));
            }
        });

        var state = {
            activeTab: $(".tab-btn.active").data("target") || "overview-panel",
            system: currentActiveSystem,
            servings: $("#servings-scaler").val(),
            checkedItems: checkedKeys
        };

        try {
            localStorage.setItem(storageKey, JSON.stringify(state));
        } catch (e) {
            // Ignore storage quota or private browsing errors
        }
        updateResetButtonVisibility();
    }

    function applyCheckboxVisuals($checkbox) {
        var itemRow = $checkbox.closest(".recipe-ingredient-row");
        var textWrapper = itemRow.find(".shopping-item-text");
        var noteInput = itemRow.find(".shopping-note-input");
        var isChecked = $checkbox.is(":checked");

        textWrapper.toggleClass("crossed-out-text", isChecked);
        itemRow.toggleClass("pantry-owned-item", isChecked);
        if (noteInput.length) {
            noteInput.prop("disabled", isChecked);
        }
    }

    function updateResetButtonVisibility() {
        var $servingsInput = $("#servings-scaler");
        var currentServings = parseFloat($servingsInput.val());
        var originalServings = parseFloat($servingsInput.data("original-servings"));
        var activeTab = $(".tab-btn.active").data("target") || "overview-panel";
        var hasCheckedItems = $(".shopping-item-checkbox:checked").length > 0;

        var isModified = (currentServings !== originalServings) ||
                         (currentActiveSystem !== "original") ||
                         (activeTab !== "overview-panel") ||
                         hasCheckedItems;

        var $resetPanel = $("#reset-widget-panel");
        $resetPanel.toggleClass("hide-cell", !isModified);

        if (!isModified && storageKey) {
            localStorage.removeItem(storageKey);
        }
    }
    function restoreViewState() {
        var rawState = localStorage.getItem(storageKey);
        if (!rawState) return;

        try {
            var state = JSON.parse(rawState);

            if (state.system === "original" || state.system === "imperial" || state.system === "metric") {
                setActiveSystem(state.system);
            }

            if (state.servings && parseFloat(state.servings) > 0) {
                $("#servings-scaler").val(state.servings);
            }

            if (Array.isArray(state.checkedItems)) {
                $(".shopping-item-checkbox").each(function () {
                    var $cb = $(this);
                    var key = String($cb.data("item-key"));
                    var shouldBeChecked = state.checkedItems.indexOf(key) !== -1;
                    $cb.prop("checked", shouldBeChecked);
                    applyCheckboxVisuals($cb);
                });
            }

            if (state.activeTab && $("#" + state.activeTab).length) {
                setActiveTab(state.activeTab);
            }
        } catch (e) {
            localStorage.removeItem(storageKey);
        }
        updateResetButtonVisibility();
    }

    $(".tab-btn").on("click", function () {
        var targetPanelId = $(this).data("target");
        setActiveTab(targetPanelId);
        saveViewState();
        runLiveScalingEngine();
    });

    $(".system-toggle-btn").on("click", function (e) {
        e.preventDefault();
        var selectedSystem = $(this).data("system");
        if (selectedSystem === currentActiveSystem) return;

        setActiveSystem(selectedSystem);
        runLiveScalingEngine();
        saveViewState();
    });

    function runLiveScalingEngine() {
        var inputField = $("#servings-scaler");
        var customServings = parseFloat(inputField.val());
        var originalServings = parseFloat(inputField.data("original-servings"));

        if (isNaN(customServings) || customServings <= 0 || isNaN(originalServings) || originalServings <= 0) return;

        if (window.RecipeScalingEngine) {
            window.RecipeScalingEngine.updateAll({
                scalingFactor: customServings / originalServings,
                system: currentActiveSystem,
                matrix: MEASUREMENT_MATRIX
            });
        }
    }

    $("#servings-scaler").on("input change", function () {
        runLiveScalingEngine();
        saveViewState();
    });

    $(document).on("change", ".shopping-item-checkbox", function () {
        applyCheckboxVisuals($(this));
        saveViewState();
    });

    if (!RECIPE_IS_OWNER && RECIPE_VISIBILITY_ID !== 2) {
        if (!window.location.pathname.endsWith("/share")) {
            window.history.replaceState(null, "", window.location.pathname + "/share");
        }
    }

    $("#shareRecipeBtn").on("click", async function () {
        var $shareBtn = $(this);
        var shareUrl = $shareBtn.data("share-url");
        var recipeTitle = $shareBtn.data("recipe-title") || "Check out this recipe";

        if (!RECIPE_IS_OWNER) {
            fetch(shareUrl, {
                method: "POST",
                headers: window.getCsrfHeaders(),
                credentials: "same-origin"
            }).catch(function () {});
        }

        if (navigator.share && /Mobi|Android|iPhone|iPad/i.test(navigator.userAgent)) {
            try {
                await navigator.share({ title: recipeTitle, url: shareUrl });
                return;
            } catch (err) {
                // Fall back to clipboard copy
            }
        }

        try {
            await navigator.clipboard.writeText(shareUrl);
            var originalText = $shareBtn.text();
            $shareBtn.text("Link Copied!").addClass("is-copied");

            setTimeout(function () {
                $shareBtn.text(originalText).removeClass("is-copied");
            }, 2000);
        } catch (err) {
            window.prompt("Copy this recipe link:", shareUrl);
        }
    });

    $("#reset-view-btn").on("click", function (e) {
        e.preventDefault();

        var $servingsInput = $("#servings-scaler");
        $servingsInput.val($servingsInput.data("original-servings"));

        setActiveSystem("original");

        $(".shopping-item-checkbox").each(function () {
            var $cb = $(this);
            $cb.prop("checked", false);
            applyCheckboxVisuals($cb);
        });

                $(".js-trn-step-row.is-step-done").removeClass("is-step-done");

        setActiveTab("overview-panel");
        runLiveScalingEngine();
        updateResetButtonVisibility();
    });

    $(document).on("click", ".js-trn-step-row", function (event) {
        if ($(event.target).closest("a, button, input").length) return;
        var $rows = $("#prepTabularView .js-trn-step-row");
        var clickedIndex = $rows.index(this);
        var wasDone = $(this).hasClass("is-step-done");

        $rows.each(function (idx) {
            if (!wasDone) {
                if (idx <= clickedIndex) {
                    $(this).addClass("is-step-done");
                }
            } else if (idx >= clickedIndex) {
                $(this).removeClass("is-step-done");
            }
        });
    });

    restoreViewState();

    const urlParams = new URLSearchParams(window.location.search);
    const queryServings = parseFloat(urlParams.get("servings"));
    if (!isNaN(queryServings) && queryServings > 0) {
        $("#servings-scaler").val(queryServings);
        saveViewState();
        updateResetButtonVisibility();
    }

    runLiveScalingEngine();

    // =========================================================================
    // PRIVATE USER VERDICT TOGGLE & AUTO-SAVING NOTE (AUTHENTICATED USERS ONLY)
    // =========================================================================
    var personalBox = document.getElementById("userPersonalRecipeBox");
    if (personalBox) {
        var saveUrl = personalBox.dataset.saveUrl;
        var noteTextarea = document.getElementById("userPrivateRecipeNote");
        var statusEl = document.getElementById("personalNoteSaveStatus");
        var statusClearTimer = null;

        function getSelectedTryStatus() {
            var activeBtn = personalBox.querySelector(".js-try-status-btn.active");
            return activeBtn ? activeBtn.dataset.tryStatus : "HAVENT_TRIED";
        }

        function setTryStatusUI(statusValue) {
            var classMap = {
                TRY_AGAIN: "is-try-again",
                HAVENT_TRIED: "is-havent-tried",
                NOT_AGAIN: "is-not-again"
            };
            personalBox.querySelectorAll(".js-try-status-btn").forEach(function (btn) {
                var isMatch = (btn.dataset.tryStatus === statusValue);
                btn.classList.toggle("active", isMatch);
                btn.classList.remove("is-try-again", "is-havent-tried", "is-not-again");
                if (isMatch && classMap[statusValue]) {
                    btn.classList.add(classMap[statusValue]);
                }
                btn.setAttribute("aria-pressed", String(isMatch));
            });
        }

        function showPersonalSaveStatus(text, stateClass) {
            if (!statusEl) return;
            if (statusClearTimer) clearTimeout(statusClearTimer);
            statusEl.textContent = text;
            statusEl.classList.remove("is-saved", "is-error");
            if (stateClass) statusEl.classList.add(stateClass);
            if (stateClass === "is-saved") {
                statusClearTimer = setTimeout(function () {
                    statusEl.textContent = "";
                    statusEl.classList.remove("is-saved");
                }, 2200);
            }
        }

        var lastSavedStatus = getSelectedTryStatus();
        var lastSavedNote = noteTextarea ? noteTextarea.value.trim() : "";

        async function persistPersonalRecipeState() {
            var currentStatus = getSelectedTryStatus();
            var currentNote = noteTextarea ? noteTextarea.value.trim() : "";

            if (currentStatus === lastSavedStatus && currentNote === lastSavedNote) {
                return;
            }

            showPersonalSaveStatus("Saving...", null);

            try {
                var response = await fetch(saveUrl, {
                    method: "POST",
                    headers: window.getCsrfHeaders({ "Content-Type": "application/json" }),
                    credentials: "same-origin",
                    body: JSON.stringify({
                        tryStatus: currentStatus,
                        privateNote: currentNote
                    })
                });

                if (!response.ok) {
                    throw new Error("Save failed (" + response.status + ")");
                }

                var data = await response.json();
                lastSavedStatus = data.tryStatus || currentStatus;
                lastSavedNote = (typeof data.privateNote === "string") ? data.privateNote : currentNote;
                if (noteTextarea) {
                    noteTextarea.value = lastSavedNote;
                }
                showPersonalSaveStatus("Saved", "is-saved");
            } catch (err) {
                showPersonalSaveStatus("Could not save", "is-error");
            }
        }

        personalBox.querySelectorAll(".js-try-status-btn").forEach(function (btn) {
            btn.addEventListener("click", function () {
                var nextStatus = btn.dataset.tryStatus;
                if (nextStatus === getSelectedTryStatus()) return;
                setTryStatusUI(nextStatus);
                persistPersonalRecipeState();
            });
        });

        if (noteTextarea) {
            noteTextarea.addEventListener("blur", function () {
                persistPersonalRecipeState();
            });
        }
    }
});
