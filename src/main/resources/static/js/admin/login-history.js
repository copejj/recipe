/**
 * Telemetry Monitor Core Orchestrator
 * Integrates precise RegEx boundaries column cross-filtering and window query param interceptors.
 */
document.addEventListener('DOMContentLoaded', function () {
    var $ = jQuery;
    var tableId = '#auditTable';

    if (!$(tableId).length) {
        return;
    }

    var table = $.fn.DataTable.isDataTable(tableId)
        ? $(tableId).DataTable()
        : $(tableId).DataTable({
            order: [[1, 'desc']],
            pageLength: 25
        });

    var activeUserId = null;
    var activeAccount = null;
    var activeIpAddress = null;

    function escapeRegex(value) {
        return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    }

    // ==========================================================================
    // CORE FILTER APPLICATION WORKER
    // Columns: 0=Actions, 1=Timestamp, 2=User ID, 3=Account, 4=Network IP
    // ==========================================================================
    function applyCustomAuditFilters() {
        var $userBadge = $('#userIdFilterBadge');
        var $accountBadge = $('#accountFilterBadge');
        var $ipBadge = $('#ipFilterBadge');

        if (activeUserId) {
            table.column(2).search('^' + escapeRegex(activeUserId) + '$', true, false);
            $('#userIdBadgeText').text(activeUserId);
            $userBadge.removeClass('is-hidden');
        } else {
            table.column(2).search('');
            $userBadge.addClass('is-hidden');
        }

        if (activeAccount) {
            table.column(3).search('^' + escapeRegex(activeAccount) + '$', true, false);
            $('#accountBadgeText').text(activeAccount);
            $accountBadge.removeClass('is-hidden');
        } else {
            table.column(3).search('');
            $accountBadge.addClass('is-hidden');
        }

        if (activeIpAddress) {
            table.column(4).search('^' + escapeRegex(activeIpAddress) + '$', true, false);
            $('#ipBadgeText').text(activeIpAddress);
            $ipBadge.removeClass('is-hidden');
        } else {
            table.column(4).search('');
            $ipBadge.addClass('is-hidden');
        }

        table.draw();
    }

    // ==========================================================================
    // URL QUERY PARAMETER INTERCEPTOR
    // ==========================================================================
    function checkUrlParametersOnLoad() {
        var urlParams = new URLSearchParams(window.location.search);
        var paramUserId = urlParams.get('userId');
        var paramAccount = urlParams.get('account');
        var paramIpAddress = urlParams.get('ip');

        if (paramUserId && paramUserId.trim()) {
            activeUserId = paramUserId.trim();
        }
        if (paramAccount && paramAccount.trim()) {
            activeAccount = paramAccount.trim();
        }
        if (paramIpAddress && paramIpAddress.trim()) {
            activeIpAddress = paramIpAddress.trim();
        }

        if (activeUserId || activeAccount || activeIpAddress) {
            applyCustomAuditFilters();
        }
    }

    // --- DELEGATED CLICK HANDLERS: TOGGLE FILTERS ---
    $(document).on('click', '.user-filter-trigger', function () {
        var clickedUser = $(this).data('user-id').toString();
        activeUserId = (activeUserId === clickedUser) ? null : clickedUser;
        applyCustomAuditFilters();
    });

    $(document).on('click', '.account-filter-trigger', function () {
        var clickedAccount = $(this).data('account').toString();
        activeAccount = (activeAccount === clickedAccount) ? null : clickedAccount;
        applyCustomAuditFilters();
    });

    $(document).on('click', '.ip-filter-trigger', function () {
        var clickedIp = $(this).data('ip-address').toString();
        activeIpAddress = (activeIpAddress === clickedIp) ? null : clickedIp;
        applyCustomAuditFilters();
    });

    // --- CONTROL DECK BADGE DISMISS ACTIONS ---
    $(document).on('click', '#userIdFilterBadge', function () {
        activeUserId = null;
        applyCustomAuditFilters();
    });

    $(document).on('click', '#accountFilterBadge', function () {
        activeAccount = null;
        applyCustomAuditFilters();
    });

    $(document).on('click', '#ipFilterBadge', function () {
        activeIpAddress = null;
        applyCustomAuditFilters();
    });

    checkUrlParametersOnLoad();
});
