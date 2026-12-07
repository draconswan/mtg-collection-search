const CardRowActions = (() => {
    let activeRow = null;

    // --------------------------
    // Context
    // --------------------------

    function getContext() {
        if (!activeRow) {
            return null;
        }
        return {
            row: activeRow,
            cardId: activeRow.dataset.cardId,
            cardName: activeRow.dataset.cardName,
            deckId: activeRow.dataset.deckId,
            zone: activeRow.dataset.zone,
            quantity: parseInt(
                activeRow.dataset.quantity || "0",
                10
            )
        };
    }

    // --------------------------
    // Helpers
    // --------------------------

    async function post(url, body) {
        const response = await fetch(url, {
            method: "POST",
            headers: {
                "Content-Type": "application/x-www-form-urlencoded"
            },
            body: new URLSearchParams(body)
        });
        if (!response.ok) {
            throw new Error(`Request failed: ${response.status}`);
        }
        return response;
    }

    function updateQuantityDisplay(row, quantity, proxyCount) {
        // row.dataset.quantity = quantity;
        // row.dataset.proxyCount = proxyCount;
        // const quantityEl = row.querySelector(".quantity-value");
        // const proxyEl = row.querySelector(".proxy-count");
        // quantityEl.textContent = quantity;
        // if (proxyCount > 0) {
        //     proxyEl.textContent = ` (${proxyCount}P)`;
        //     proxyEl.style.display = "";
        // } else {
        //     proxyEl.textContent = "";
        //     proxyEl.style.display = "none";
        // }
    }

    function updateRowQuantity(row, quantity) {
        row.dataset.quantity = quantity;
        const display = row.querySelector(".quantity-value");
        if (display) {
            display.textContent = quantity;
        }
    }

    // --------------------------
    // Delete
    // --------------------------

    async function deleteCard() {
        const ctx = getContext();
        await post(
            `/api/v1/decks/${ctx.deckId}/remove-card`,
            {
                cardId: ctx.cardId,
                zone: ctx.zone
            }
        );
        ctx.row.remove();
        document.dispatchEvent(
            new CustomEvent("card-row-changed")
        );
    }

    // --------------------------
    // Quantity
    // --------------------------

    async function setQuantity(quantity) {
        const ctx = getContext();
        await post(
            `/api/v1/decks/${ctx.deckId}/update-quantity`,
            {
                cardId: ctx.cardId,
                quantity,
                zone: ctx.zone
            }
        );
        updateRowQuantity(ctx.row, quantity);
        document.dispatchEvent(
            new CustomEvent("card-row-changed")
        );
    }

    async function increaseQuantity() {
        const ctx = getContext();
        await setQuantity(ctx.quantity + 1);
    }

    async function decreaseQuantity() {
        const ctx = getContext();
        if (ctx.quantity <= 1) {
            return;
        }
        await setQuantity(ctx.quantity - 1);
    }

    // --------------------------
    // Move
    // --------------------------

    function openMoveDialog() {
        const ctx = getContext();
        document.getElementById("moveCardId").value = ctx.cardId;
        document.getElementById("moveDeckId").value = ctx.deckId;
        document.getElementById("moveCurrentZone").value = ctx.zone;
        document.getElementById("moveCardName").textContent = ctx.cardName;
        const modal = bootstrap.Modal.getOrCreateInstance(
            document.getElementById("moveCardModal")
        );
        modal.show();
    }

    // --------------------------
    // Event Delegation
    // --------------------------

    function handleClick(event) {

        const deleteBtn = event.target.closest(".delete-card-btn");

        if (deleteBtn) {
            deleteCard(deleteBtn);
            return;
        }

        const moveBtn = event.target.closest(".move-card-open-btn");

        if (moveBtn) {
            openMoveDialog(moveBtn);
            return;
        }

        const incQtyBtn = event.target.closest(".quantity-increase-btn");

        if (incQtyBtn) {
            increaseQuantity(incQtyBtn);
            return;
        }

        const decQtyBtn = event.target.closest(".quantity-decrease-btn");

        if (decQtyBtn) {
            decreaseQuantity(decQtyBtn);
            return;
        }
    }

    function setPopoverActive(button) {
        button.classList.remove("btn-outline-secondary");
        button.classList.add("btn-primary");
        const icon = button.querySelector("i");
        icon.classList.remove("bi-caret-down-fill");
        icon.classList.add("bi-x-lg");
    }

    function setPopoverInactive(button) {
        button.classList.remove("btn-primary");
        button.classList.add("btn-outline-secondary");
        const icon = button.querySelector("i");
        icon.classList.remove("bi-x-lg");
        icon.classList.add("bi-caret-down-fill");
    }

    function initPopovers() {
        document.querySelectorAll(".card-actions-trigger")
            .forEach(button => {
                button.addEventListener("click", () => {
                    activeRow = button.closest(".card-row");
                });
                button.addEventListener("shown.bs.popover", () => {
                    activeRow = button.closest(".card-row");
                    setPopoverActive(button);
                });
                button.addEventListener("hidden.bs.popover", () => {
                    setPopoverInactive(button);
                    activeRow = null;
                });
                const template = document.getElementById("card-action-panel-template");
                const content = template.innerHTML;
                new bootstrap.Popover(button, {
                    html: true,
                    sanitize: false,
                    placement: "left",
                    trigger: "focus",
                    container: "body",
                    content: content
                });
            });
    }

    // --------------------------
    // Init
    // --------------------------

    function init() {
        initPopovers();
        document.addEventListener("click", handleClick);
    }

    return {
        init
    };

})();