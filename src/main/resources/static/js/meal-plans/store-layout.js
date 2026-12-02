document.addEventListener("DOMContentLoaded", () => {
    const shareUserSelect = document.getElementById("storeShareUserId");
    if (shareUserSelect && window.jQuery && jQuery.fn.select2) {
        const shareModal = document.getElementById("shareStoreModal");
        jQuery(shareUserSelect).select2({
            placeholder: "-- Search by Display Name --",
            allowClear: true,
            width: "100%",
            dropdownParent: shareModal ? jQuery(shareModal) : jQuery(document.body)
        });
    }

    document.querySelectorAll(".js-draggable-aisle-list").forEach((list) => {

        let draggedRow = null;

        function renumberAisleRows() {
            const rows = list.querySelectorAll(".store-aisle-row");
            rows.forEach((row, index) => {
                const stepLabel = row.querySelector(".js-aisle-step-num");
                const orderInput = row.querySelector(".js-aisle-order-input");
                if (stepLabel) stepLabel.textContent = `#${index + 1}`;
                if (orderInput) orderInput.value = String((index + 1) * 10);
            });
        }

        // Prevent text inputs or buttons inside a row from starting an accidental drag
        list.addEventListener("mousedown", (event) => {
            const row = event.target.closest(".store-aisle-row");
            if (!row) return;
            const isInteractive = Boolean(event.target.closest("input, button, a, select, textarea"));
            row.setAttribute("draggable", isInteractive ? "false" : "true");
        });

        list.addEventListener("mouseup", () => {
            list.querySelectorAll(".store-aisle-row").forEach((r) => r.setAttribute("draggable", "true"));
        });

        list.addEventListener("dragstart", (event) => {
            const row = event.target.closest(".store-aisle-row");
            if (!row) return;
            draggedRow = row;
            row.classList.add("is-dragging");
            if (event.dataTransfer) {
                event.dataTransfer.effectAllowed = "move";
                event.dataTransfer.setData("text/plain", "");
            }
        });

        list.addEventListener("dragover", (event) => {
            event.preventDefault();
            if (!draggedRow) return;
            const targetRow = event.target.closest(".store-aisle-row");
            if (!targetRow || targetRow === draggedRow) return;

            const rect = targetRow.getBoundingClientRect();
            const insertAfter = (event.clientY - rect.top) > (rect.height / 2);
            list.insertBefore(draggedRow, insertAfter ? targetRow.nextElementSibling : targetRow);
        });

        list.addEventListener("dragend", () => {
            if (draggedRow) {
                draggedRow.classList.remove("is-dragging");
                draggedRow.setAttribute("draggable", "true");
                draggedRow = null;
                renumberAisleRows();
            }
        });

        // ▲ / ▼ button fallback for mobile & keyboard
        list.addEventListener("click", (event) => {
            const upBtn = event.target.closest(".js-move-aisle-up");
            if (upBtn) {
                const row = upBtn.closest(".store-aisle-row");
                if (row && row.previousElementSibling) {
                    list.insertBefore(row, row.previousElementSibling);
                    renumberAisleRows();
                }
                return;
            }

            const downBtn = event.target.closest(".js-move-aisle-down");
            if (downBtn) {
                const row = downBtn.closest(".store-aisle-row");
                if (row && row.nextElementSibling) {
                    list.insertBefore(row.nextElementSibling, row);
                    renumberAisleRows();
                }
            }
        });
    });
});
