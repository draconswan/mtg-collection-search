const CardRowActions = (() => {
    let activeRow = null;
    let printingContext = null;
    let availablePrintings = [];
    let selectedPrintingId = null;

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
            ),
            checkedQuantity: parseInt(
                activeRow.dataset.checkedQuantity || "0",
                10
            ),
            foil: activeRow.dataset.foil === "true"
        };
    }

    function parsePrice(raw) {
        if (raw == null || raw === "") {
            return null;
        }
        const value = Number.parseFloat(raw);
        return Number.isFinite(value) ? value : null;
    }

    function resolveEffectivePrice(row) {
        const isFoil = row.dataset.foil === "true";
        const normal = parsePrice(row.dataset.priceUsd);
        const foilPrice = parsePrice(row.dataset.priceFoil);
        const etched = parsePrice(row.dataset.priceEtched);
        const available = [normal, foilPrice, etched].filter(p => p !== null);
        if (available.length === 0) {
            return null;
        }
        if (available.length === 1) {
            return available[0];
        }
        if (isFoil) {
            return foilPrice ?? etched ?? normal;
        }
        return normal ?? foilPrice ?? etched;
    }

    function formatPrice(price) {
        return price === null ? "—" : `$${price.toFixed(2)}`;
    }

    function updateRowFoil(row, foil) {
        const isFoil = Boolean(foil);
        row.dataset.foil = String(isFoil);
        const hiddenFoil = row.querySelector(".foil-hidden");
        if (hiddenFoil) {
            hiddenFoil.value = String(isFoil);
        }
        const badge = row.querySelector(".foil-badge");
        if (badge) {
            badge.classList.toggle("d-none", !isFoil);
        }
        const priceEl = row.querySelector(".card-col-price");
        if (priceEl) {
            priceEl.textContent = formatPrice(resolveEffectivePrice(row));
            priceEl.classList.toggle("is-foil", isFoil);
        }
    }

    async function toggleFoil(targetRow = null) {
        const row = targetRow || activeRow;
        if (!row) {
            return;
        }
        const nextFoil = row.dataset.foil !== "true";
        const deckId = row.dataset.deckId;
        const cardId = row.dataset.cardId;
        const zone = row.dataset.zone;

        updateRowFoil(row, nextFoil);
        notifyCardRowChanged();

        if (!deckId) {
            return;
        }

        try {
            await post(
                `/api/v1/decks/${encodeURIComponent(deckId)}/update-foil`,
                {
                    cardId,
                    zone,
                    foil: nextFoil
                }
            );
            if (typeof ToastManager !== "undefined") {
                ToastManager.success(nextFoil ? "Marked as foil." : "Removed foil.");
            }
        } catch (err) {
            updateRowFoil(row, !nextFoil);
            notifyCardRowChanged();
            if (typeof ToastManager !== "undefined") {
                ToastManager.error(err.message || "Failed to update foil state.");
            }
        }
    }

    // --------------------------
    // Helpers
    // --------------------------

    function notifyCardRowChanged() {
        document.dispatchEvent(new CustomEvent("card-row-changed"));
    }

    function post(url, body) {
        return MtgUtils.postForm(url, body);
    }

    function updateRowQuantity(row, quantity) {
        row.dataset.quantity = quantity;
        const display = row.querySelector(".quantity-value");
        if (display) {
            display.textContent = quantity;
        }
        const hiddenQty = row.querySelector("input[type='hidden'][name$='.quantity']");
        if (hiddenQty) {
            hiddenQty.value = quantity;
        }
        const actionsCol = row.querySelector(".card-col-actions");
        if (actionsCol) {
            actionsCol.dataset.cardQty = quantity;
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
        notifyCardRowChanged();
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
        notifyCardRowChanged();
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

    function showMoveError(message) {
        MtgUtils.setElementError("moveCardError", message);
    }

    function openMoveDialog() {
        const ctx = getContext();
        if (!ctx) {
            return;
        }
        document.getElementById("moveCardId").value = ctx.cardId;
        document.getElementById("moveDeckId").value = ctx.deckId;
        document.getElementById("moveCurrentZone").value = ctx.zone;
        document.getElementById("moveCardName").textContent = ctx.cardName;

        const qtyInput = document.getElementById("moveQtyInput");
        qtyInput.min = "1";
        qtyInput.max = String(ctx.quantity);
        qtyInput.value = String(ctx.quantity);

        const zoneSelect = document.getElementById("moveZoneSelect");
        const currentZoneUpper = (ctx.zone || "").toUpperCase();
        let firstAvailable = null;
        Array.from(zoneSelect.options).forEach(opt => {
            const isCurrent = opt.value.toUpperCase() === currentZoneUpper;
            opt.disabled = isCurrent;
            if (!isCurrent && firstAvailable === null) {
                firstAvailable = opt.value;
            }
        });
        if (firstAvailable !== null) {
            zoneSelect.value = firstAvailable;
        }

        const confirmBtn = document.getElementById("confirmMoveBtn");
        if (confirmBtn) {
            confirmBtn.disabled = firstAvailable === null;
        }
        showMoveError(firstAvailable === null ? "No other zones available for this format." : "");

        const modal = bootstrap.Modal.getOrCreateInstance(
            document.getElementById("moveCardModal")
        );
        modal.show();
    }

    async function confirmMoveCard() {
        const cardId = document.getElementById("moveCardId").value;
        const deckId = document.getElementById("moveDeckId").value;
        const currentZone = document.getElementById("moveCurrentZone").value;
        const targetZone = document.getElementById("moveZoneSelect").value;
        const qtyInput = document.getElementById("moveQtyInput");
        const quantity = parseInt(qtyInput.value, 10);
        const maxQty = parseInt(qtyInput.max || "0", 10);

        if (Number.isNaN(quantity) || quantity < 1 || (maxQty > 0 && quantity > maxQty)) {
            showMoveError(`Enter a quantity between 1 and ${maxQty}.`);
            return;
        }
        if (!targetZone || targetZone.toUpperCase() === (currentZone || "").toUpperCase()) {
            showMoveError("Choose a different zone to move this card to.");
            return;
        }

        const confirmBtn = document.getElementById("confirmMoveBtn");
        if (confirmBtn) {
            confirmBtn.disabled = true;
        }
        showMoveError("");

        try {
            await post(
                `/api/v1/decks/${encodeURIComponent(deckId)}/update-zone`,
                {
                    cardId,
                    quantity,
                    currentZone,
                    targetZone
                }
            );
            bootstrap.Modal.getInstance(document.getElementById("moveCardModal"))?.hide();
            if (typeof ToastManager !== "undefined") {
                ToastManager.success("Card moved. Reloading…");
            }
            setTimeout(() => location.reload(), 400);
        } catch (err) {
            showMoveError(err.message || "Failed to move card.");
            if (confirmBtn) {
                confirmBtn.disabled = false;
            }
        }
    }

    // --------------------------
    // Change Printing
    // --------------------------

    function showPrintingError(message) {
        MtgUtils.setElementError("changePrintingError", message);
    }

    function updatePrintingPreview(printing) {
        const img = document.getElementById("changePrintingPreviewImg");
        const meta = document.getElementById("changePrintingPreviewMeta");
        if (!img || !meta) {
            return;
        }
        const imgUrl = printing?.imageUris?.normal || printing?.imageUris?.small || "";
        if (imgUrl) {
            img.src = imgUrl;
            img.classList.remove("d-none");
        } else {
            img.src = "";
            img.classList.add("d-none");
        }
        if (printing) {
            const setCode = (printing.set || "").toUpperCase();
            const parts = [
                printing.setName ? `${printing.setName} (${setCode})` : setCode,
                printing.collectorNumber ? `#${printing.collectorNumber}` : "",
                printing.releasedAt || ""
            ].filter(Boolean);
            const price = printing.prices?.usd ? `$${printing.prices.usd}` : null;
            meta.textContent = price ? `${parts.join(" · ")} · ${price}` : parts.join(" · ");
        } else {
            meta.textContent = "";
        }
    }

    function updateConfirmPrintingButton() {
        const btn = document.getElementById("confirmChangePrintingBtn");
        if (!btn) {
            return;
        }
        const validSelection = Boolean(
            printingContext
            && selectedPrintingId
            && selectedPrintingId !== printingContext.cardId
        );
        btn.disabled = !validSelection;
    }

    function renderPrintingList() {
        const listEl = document.getElementById("changePrintingList");
        const statusEl = document.getElementById("changePrintingStatus");
        const filterInput = document.getElementById("changePrintingFilter");
        if (!listEl || !printingContext) {
            return;
        }

        const query = (filterInput?.value || "").trim().toLowerCase();
        const filtered = availablePrintings.filter(p => {
            if (!query) {
                return true;
            }
            const setName = (p.setName || "").toLowerCase();
            const setCode = (p.set || "").toLowerCase();
            const collector = (p.collectorNumber || "").toLowerCase();
            return setName.includes(query) || setCode.includes(query) || collector.includes(query);
        });

        listEl.replaceChildren();
        if (filtered.length === 0) {
            if (statusEl) {
                statusEl.textContent = "No matching printings found.";
                statusEl.classList.remove("d-none");
            }
            return;
        }

        if (statusEl) {
            statusEl.classList.add("d-none");
        }

        filtered.forEach(printing => {
            const isCurrent = printing.id === printingContext.cardId;
            const isSelected = printing.id === selectedPrintingId;

            const button = document.createElement("button");
            button.type = "button";
            button.className = "list-group-item list-group-item-action d-flex align-items-center justify-content-between gap-2";
            if (isSelected && !isCurrent) {
                button.classList.add("active");
            }

            const left = document.createElement("div");
            left.className = "d-flex align-items-center gap-2 min-w-0";

            const icon = document.createElement("img");
            const setCode = (printing.set || "").toLowerCase();
            const rarity = (printing.rarity || "common").toLowerCase();
            icon.src = `/set-icon/${encodeURIComponent(setCode)}.svg?rarity=${encodeURIComponent(rarity)}`;
            icon.alt = setCode.toUpperCase();
            icon.className = "printing-item-icon";
            left.appendChild(icon);

            const text = document.createElement("div");
            text.className = "text-start text-truncate";

            const title = document.createElement("div");
            title.className = "fw-semibold text-truncate";
            title.textContent = `${printing.setName || setCode.toUpperCase()} (${setCode.toUpperCase()}) #${printing.collectorNumber || ""}`;

            const subtitle = document.createElement("div");
            subtitle.className = isSelected && !isCurrent ? "small text-white-50" : "small text-muted";
            const subParts = [printing.releasedAt || ""];
            if (printing.rarity) {
                subParts.push(printing.rarity);
            }
            text.appendChild(title);
            subtitle.textContent = subParts.filter(Boolean).join(" · ");
            text.appendChild(subtitle);
            left.appendChild(text);

            const right = document.createElement("div");
            right.className = "d-flex align-items-center gap-2 flex-shrink-0";

            if (printing.prices?.usd) {
                const price = document.createElement("span");
                price.className = isSelected && !isCurrent ? "small text-white" : "small text-muted";
                price.textContent = `$${printing.prices.usd}`;
                right.appendChild(price);
            }

            if (isCurrent) {
                const badge = document.createElement("span");
                badge.className = "badge bg-secondary";
                badge.textContent = "Current";
                right.appendChild(badge);
            }

            button.appendChild(left);
            button.appendChild(right);

            button.addEventListener("click", () => {
                updatePrintingPreview(printing);
                if (isCurrent) {
                    selectedPrintingId = null;
                } else {
                    selectedPrintingId = printing.id;
                }
                updateConfirmPrintingButton();
                renderPrintingList();
            });

            listEl.appendChild(button);
        });
    }

    async function openChangePrintingDialog() {
        const ctx = getContext();
        if (!ctx) {
            return;
        }
        printingContext = ctx;
        availablePrintings = [];
        selectedPrintingId = null;

        document.getElementById("changePrintingCardName").textContent = ctx.cardName;
        const qtyInput = document.getElementById("changePrintingQtyInput");
        qtyInput.min = "1";
        qtyInput.max = String(ctx.quantity);
        qtyInput.value = String(ctx.quantity);
        qtyInput.disabled = ctx.quantity <= 1;

        const splitHelp = document.getElementById("changePrintingSplitHelp");
        if (ctx.quantity > 1) {
            splitHelp.textContent = `Currently ${ctx.quantity} copies in this row. Enter fewer than ${ctx.quantity} to split into a separate row.`;
            splitHelp.classList.remove("d-none");
        } else {
            splitHelp.textContent = "";
            splitHelp.classList.add("d-none");
        }

        document.getElementById("changePrintingFilter").value = "";
        document.getElementById("changePrintingList").replaceChildren();
        const statusEl = document.getElementById("changePrintingStatus");
        statusEl.textContent = "Loading printings…";
        statusEl.classList.remove("d-none");
        showPrintingError("");
        updatePrintingPreview(null);
        updateConfirmPrintingButton();

        const modalEl = document.getElementById("changePrintingModal");
        bootstrap.Modal.getOrCreateInstance(modalEl).show();

        try {
            const response = await fetch(`/api/v1/cards/${encodeURIComponent(ctx.cardId)}/printings`);
            if (!response.ok) {
                throw new Error(`Failed to load printings (${response.status})`);
            }
            availablePrintings = await response.json();
            const currentPrinting = availablePrintings.find(p => p.id === ctx.cardId) || availablePrintings[0];
            updatePrintingPreview(currentPrinting || null);
            renderPrintingList();
        } catch (err) {
            statusEl.classList.add("d-none");
            showPrintingError(err.message || "Unable to load printings.");
        }
    }

    async function confirmChangePrinting() {
        if (!printingContext || !selectedPrintingId) {
            return;
        }
        const qtyInput = document.getElementById("changePrintingQtyInput");
        const quantity = parseInt(qtyInput.value, 10);
        if (Number.isNaN(quantity) || quantity < 1 || quantity > printingContext.quantity) {
            showPrintingError(`Enter a quantity between 1 and ${printingContext.quantity}.`);
            return;
        }

        const btn = document.getElementById("confirmChangePrintingBtn");
        btn.disabled = true;
        showPrintingError("");

        try {
            await post(
                `/api/v1/decks/${encodeURIComponent(printingContext.deckId)}/change-printing`,
                {
                    currentCardId: printingContext.cardId,
                    targetCardId: selectedPrintingId,
                    quantity,
                    zone: printingContext.zone
                }
            );
            const modalEl = document.getElementById("changePrintingModal");
            bootstrap.Modal.getInstance(modalEl)?.hide();
            if (typeof ToastManager !== "undefined") {
                ToastManager.success("Printing updated. Reloading…");
            }
            setTimeout(() => location.reload(), 400);
        } catch (err) {
            showPrintingError(err.message || "Failed to change printing.");
            updateConfirmPrintingButton();
        }
    }

    // --------------------------
    // Split / Set Owned Copies
    // --------------------------

    function showSplitOwnedError(message) {
        MtgUtils.setElementError("splitOwnedError", message);
    }

    function updateSplitOwnedSummary() {
        const summaryEl = document.getElementById("splitOwnedSummary");
        const qtyInput = document.getElementById("splitOwnedQtyInput");
        const totalQty = parseInt(document.getElementById("splitOwnedTotalQty")?.value || "0", 10);
        if (!summaryEl || !qtyInput) {
            return;
        }
        const owned = Math.max(0, Math.min(parseInt(qtyInput.value, 10) || 0, totalQty));
        const needed = Math.max(0, totalQty - owned);
        summaryEl.textContent = `${owned} owned, ${needed} still needed (of ${totalQty} total).`;
    }

    function openSplitOwnedDialog() {
        const ctx = getContext();
        if (!ctx) {
            return;
        }
        document.getElementById("splitOwnedCardId").value = ctx.cardId;
        document.getElementById("splitOwnedDeckId").value = ctx.deckId;
        document.getElementById("splitOwnedZone").value = ctx.zone;
        document.getElementById("splitOwnedTotalQty").value = String(ctx.quantity);
        document.getElementById("splitOwnedCardName").textContent = ctx.cardName;

        const qtyInput = document.getElementById("splitOwnedQtyInput");
        qtyInput.min = "0";
        qtyInput.max = String(ctx.quantity);
        qtyInput.value = String(Math.max(0, Math.min(ctx.checkedQuantity, ctx.quantity)));

        updateSplitOwnedSummary();
        showSplitOwnedError("");

        bootstrap.Modal.getOrCreateInstance(
            document.getElementById("splitOwnedModal")
        ).show();
    }

    function applyRowCheckedQuantity(row, checkedQty, totalQty) {
        row.dataset.checkedQuantity = String(checkedQty);
        const hiddenCheckedQty = row.querySelector(".checked-qty-hidden");
        if (hiddenCheckedQty) {
            hiddenCheckedQty.value = String(checkedQty);
        }

        const cb = row.querySelector(".tri-check");
        if (cb) {
            const isFullyOwned = totalQty > 0 && checkedQty >= totalQty;
            cb.dataset.checked = String(isFullyOwned);
            cb.dataset.proxy = "false";
            cb.checked = isFullyOwned;
            const proxyInput = row.querySelector(".proxy-hidden");
            if (proxyInput) {
                proxyInput.value = "false";
            }
            const visual = cb.nextElementSibling;
            if (visual && typeof TriStateCheckbox !== "undefined") {
                TriStateCheckbox.updateVisual(cb, visual);
            }
        }

        const metaContainer = row.querySelector(".card-meta-line") || row.querySelector(".card-col-name");
        let badge = row.querySelector(".partial-checked-badge");
        if (checkedQty > 0 && checkedQty < totalQty) {
            if (!badge && metaContainer) {
                badge = document.createElement("span");
                badge.className = "badge bg-info-subtle text-dark border partial-checked-badge";
                metaContainer.appendChild(badge);
            }
            if (badge) {
                badge.textContent = `${checkedQty}/${totalQty}`;
            }
        } else if (badge) {
            badge.remove();
        }
    }

    async function confirmSplitOwned() {
        const cardId = document.getElementById("splitOwnedCardId").value;
        const deckId = document.getElementById("splitOwnedDeckId").value;
        const zone = document.getElementById("splitOwnedZone").value;
        const totalQty = parseInt(document.getElementById("splitOwnedTotalQty").value || "0", 10);
        const qtyInput = document.getElementById("splitOwnedQtyInput");
        const checkedQuantity = parseInt(qtyInput.value, 10);

        if (Number.isNaN(checkedQuantity) || checkedQuantity < 0 || checkedQuantity > totalQty) {
            showSplitOwnedError(`Enter a value between 0 and ${totalQty}.`);
            return;
        }

        const btn = document.getElementById("confirmSplitOwnedBtn");
        if (btn) {
            btn.disabled = true;
        }
        showSplitOwnedError("");

        try {
            await post(
                `/api/v1/decks/${encodeURIComponent(deckId)}/update-checked-quantity`,
                {
                    cardId,
                    zone,
                    checkedQuantity
                }
            );
            const row = document.querySelector(
                `.card-row[data-card-id="${CSS.escape(cardId)}"][data-zone="${CSS.escape(zone)}"]`
            );
            if (row) {
                applyRowCheckedQuantity(row, checkedQuantity, totalQty);
            }
            bootstrap.Modal.getInstance(document.getElementById("splitOwnedModal"))?.hide();
            notifyCardRowChanged();
            if (typeof ToastManager !== "undefined") {
                ToastManager.success(`Updated owned copies (${checkedQuantity}/${totalQty}).`);
            }
        } catch (err) {
            showSplitOwnedError(err.message || "Failed to update owned copies.");
        } finally {
            if (btn) {
                btn.disabled = false;
            }
        }
    }

    // --------------------------
    // Event Delegation
    // --------------------------

    function handleClick(event) {
        const deleteBtn = event.target.closest(".delete-card-btn");
        if (deleteBtn) {
            deleteCard();
            return;
        }

        const moveBtn = event.target.closest(".move-card-open-btn");
        if (moveBtn) {
            openMoveDialog();
            return;
        }

        const printingBtn = event.target.closest(".change-printing-open-btn");
        if (printingBtn) {
            openChangePrintingDialog();
            return;
        }

        const splitOwnedBtn = event.target.closest(".split-owned-open-btn");
        if (splitOwnedBtn) {
            openSplitOwnedDialog();
            return;
        }

        const toggleFoilBtn = event.target.closest(".toggle-foil-btn");
        if (toggleFoilBtn) {
            toggleFoil();
            return;
        }

        const foilBadge = event.target.closest(".foil-badge");
        if (foilBadge) {
            toggleFoil(foilBadge.closest(".card-row"));
            return;
        }

        const incQtyBtn = event.target.closest(".quantity-increase-btn");
        if (incQtyBtn) {
            increaseQuantity();
            return;
        }

        const decQtyBtn = event.target.closest(".quantity-decrease-btn");
        if (decQtyBtn) {
            decreaseQuantity();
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
                    const popoverId = button.getAttribute("aria-describedby");
                    const popoverEl = popoverId ? document.getElementById(popoverId) : null;
                    const foilLabel = popoverEl?.querySelector(".toggle-foil-label");
                    if (foilLabel) {
                        foilLabel.textContent = activeRow?.dataset.foil === "true"
                            ? "Remove Foil"
                            : "Mark as Foil";
                    }
                });
                button.addEventListener("hidden.bs.popover", () => {
                    setPopoverInactive(button);
                    activeRow = null;
                });
                const template = document.getElementById("card-action-panel-template");
                new bootstrap.Popover(button, {
                    html: true,
                    placement: "left",
                    trigger: "focus",
                    container: "body",
                    content: () => template.content.firstElementChild.cloneNode(true)
                });
            });
    }

    function initMoveCardModal() {
        document.getElementById("confirmMoveBtn")
            ?.addEventListener("click", confirmMoveCard);
    }

    function initChangePrintingModal() {
        document.getElementById("changePrintingFilter")
            ?.addEventListener("input", renderPrintingList);
        document.getElementById("confirmChangePrintingBtn")
            ?.addEventListener("click", confirmChangePrinting);
    }

    function initSplitOwnedModal() {
        document.getElementById("splitOwnedQtyInput")
            ?.addEventListener("input", updateSplitOwnedSummary);
        document.getElementById("confirmSplitOwnedBtn")
            ?.addEventListener("click", confirmSplitOwned);
    }

    // --------------------------
    // Init
    // --------------------------

    function init() {
        initPopovers();
        initMoveCardModal();
        initChangePrintingModal();
        initSplitOwnedModal();
        document.addEventListener("click", handleClick);
    }

    return {
        init,
        resolveEffectivePrice
    };

})();
