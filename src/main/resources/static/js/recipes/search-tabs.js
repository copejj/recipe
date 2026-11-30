$(document).ready(function () {
    var recipesTableId = '#generalCookbookTable';
    var cookbooksTableId = '#publicCookbooksTable';

    let activeChefFilter = null;
    let activeCategoryFilter = null;
    let activeCookbookChefFilter = null;

    function initRecipesTable() {
        if (!$(recipesTableId).length) return null;
        if ($.fn.DataTable.isDataTable(recipesTableId)) {
            $(recipesTableId).DataTable().destroy();
        }
        var table = $(recipesTableId).DataTable({
            paging: true,
            searching: true,
            order: [[4, 'desc']],
            ordering: true,
            info: true,
            pageLength: -1,
            lengthMenu: [[10, 25, 50, -1], [10, 25, 50, 'All']],
            language: { emptyTable: 'No recipes found.' },
            autoWidth: false
        });
        highlightRecipeBadges(table);
        return table;
    }

    function initCookbooksTable() {
        if (!$(cookbooksTableId).length) return null;
        if ($.fn.DataTable.isDataTable(cookbooksTableId)) {
            $(cookbooksTableId).DataTable().destroy();
        }
        var table = $(cookbooksTableId).DataTable({
            paging: true,
            searching: true,
            order: [[4, 'desc']],
            ordering: true,
            info: true,
            pageLength: -1,
            lengthMenu: [[10, 25, 50, -1], [10, 25, 50, 'All']],
            language: { emptyTable: 'No public cookbooks found.' },
            autoWidth: false
        });
        highlightCookbookBadges(table);
        return table;
    }

    var recipesTable = initRecipesTable();
    var cookbooksTable = initCookbooksTable();

    function escapeRegex(value) {
        return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    }

    function applyRecipeFilters() {
        if (!recipesTable) return;
        recipesTable.column(0).search(
            activeCategoryFilter ? '^' + escapeRegex(activeCategoryFilter) + '$' : '',
            true,
            false
        );
        recipesTable.column(1).search(
            activeChefFilter ? '^' + escapeRegex(activeChefFilter) + '$' : '',
            true,
            false
        );
        highlightRecipeBadges(recipesTable);
        recipesTable.draw();
    }

    function applyCookbookFilters() {
        if (!cookbooksTable) return;
        cookbooksTable.column(1).search(
            activeCookbookChefFilter ? '^' + escapeRegex(activeCookbookChefFilter) + '$' : '',
            true,
            false
        );
        highlightCookbookBadges(cookbooksTable);
        cookbooksTable.draw();
    }

    function highlightRecipeBadges(table) {
        if (!table) return;
        table.rows().nodes().to$().each(function () {
            $(this).find('.clickable-chef-badge').each(function () {
                var name = $(this).text().trim();
                $(this).toggleClass('filter-matching', !!(activeChefFilter && name === activeChefFilter));
            });
            $(this).find('.clickable-category-badge').each(function () {
                var cat = $(this).text().trim();
                $(this).toggleClass('filter-matching', !!(activeCategoryFilter && cat === activeCategoryFilter));
            });
        });
    }

    function highlightCookbookBadges(table) {
        if (!table) return;
        table.rows().nodes().to$().each(function () {
            $(this).find('.clickable-cookbook-chef-badge').each(function () {
                var name = $(this).text().trim();
                $(this).toggleClass('filter-matching', !!(activeCookbookChefFilter && name === activeCookbookChefFilter));
            });
        });
    }
    // Tab switcher
    $(document).on('click', '.search-tab-btn', function () {
        var $btn = $(this);
        var targetId = $btn.data('target');
        var tabName = $btn.data('tab-name');

        $('.search-tab-btn').removeClass('active').attr('aria-selected', 'false');
        $btn.addClass('active').attr('aria-selected', 'true');

        $('.tab-panel').addClass('hide-cell');
        $('#' + targetId).removeClass('hide-cell');

        if (tabName === 'cookbooks' && cookbooksTable) {
            cookbooksTable.columns.adjust().draw();
        } else if (recipesTable) {
            recipesTable.columns.adjust().draw();
        }

        var url = new URL(window.location.href);
        url.searchParams.set('tab', tabName);
        window.history.replaceState(null, '', url.toString());
    });

    // Recipes table row & badge clicks
    $(document).on('click', '#generalCookbookTable tbody tr', function (event) {
        var $target = $(event.target);
        if ($target.closest('a, button').length) return;

        if ($target.hasClass('clickable-chef-badge')) {
            var chef = $target.text().trim();
            activeChefFilter = (activeChefFilter === chef) ? null : chef;
            applyRecipeFilters();
            return;
        }
        if ($target.hasClass('clickable-category-badge')) {
            var cat = $target.text().trim();
            activeCategoryFilter = (activeCategoryFilter === cat) ? null : cat;
            applyRecipeFilters();
            return;
        }
        if (window.getSelection && window.getSelection().toString().length > 0) return;
        var href = $(this).data('href');
        if (href) window.location.href = href;
    });

    // Cookbooks table row & curator badge clicks
    $(document).on('click', '#publicCookbooksTable tbody tr', function (event) {
        var $target = $(event.target);
        if ($target.closest('a, button').length) return;

        if ($target.hasClass('clickable-cookbook-chef-badge')) {
            var curator = $target.text().trim();
            activeCookbookChefFilter = (activeCookbookChefFilter === curator) ? null : curator;
            applyCookbookFilters();
            return;
        }
        if (window.getSelection && window.getSelection().toString().length > 0) return;
        var href = $(this).data('href');
        if (href) window.location.href = href;
    });

    // Fridge ingredient Select2 filter (scoped strictly to #recipes-search-panel)
    var selectedIngredients = {};
    $('#fridgeInventoryList li').each(function () {
        var id = $(this).attr('data-id');
        var name = $(this).find('span').first().text();
        if (id) selectedIngredients[id] = name;
    });

    if ($('.select2-quick-add').length) {
        $('.select2-quick-add').select2({
            placeholder: 'Type ingredients (e.g. Eggs, Basil)...',
            allowClear: true,
            dropdownAutoWidth: true,
            width: '100%'
        });

        $('.select2-quick-add').on('select2:select', function (e) {
            var data = e.params.data;
            if (!data.id || selectedIngredients[data.id]) {
                $('.select2-quick-add').val('').trigger('change');
                return;
            }
            selectedIngredients[data.id] = data.text;
            var $li = $('<li></li>')
                .attr('data-id', data.id)
                .addClass('badge-permission')
                .append($('<span></span>').text(data.text))
                .append($('<span></span>').addClass('remove-fridge-item').text('X'));
            $('#fridgeInventoryList').append($li);
            $('.select2-quick-add').val('').trigger('change');
            syncHiddenFormInputs();
            refreshRecipeCatalog();
        });
    }

    $(document).on('click', '.remove-fridge-item', function () {
        var $listItem = $(this).closest('li');
        delete selectedIngredients[$listItem.attr('data-id')];
        $listItem.remove();
        syncHiddenFormInputs();
        refreshRecipeCatalog();
    });

    function syncHiddenFormInputs() {
        var $container = $('#hiddenInputsContainer').empty();
        Object.keys(selectedIngredients).forEach(function (id) {
            $container.append($('<input type="hidden" name="ingredientIds" />').val(id));
        });
    }

    function refreshRecipeCatalog() {
        var $form = $('#searchForm');
        var targetUrl = $form.attr('action') + '?' + $form.serialize();
        var $wrapper = $('#recipes-search-panel .table-responsive-wrapper');
        $wrapper.addClass('is-loading');

        $.get(targetUrl, function (responseHtml) {
            var $parsed = $('<div></div>').html(responseHtml);
            $wrapper.html($parsed.find('#recipes-search-panel .table-responsive-wrapper').html());
            recipesTable = initRecipesTable();
            applyRecipeFilters();
            $wrapper.removeClass('is-loading');
        }).fail(function () {
            $wrapper.removeClass('is-loading');
        });
    }
});
