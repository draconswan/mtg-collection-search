document.addEventListener("DOMContentLoaded", () => {
    const remainingByCard = new Map();
    const buttons = Array.from(document.querySelectorAll(".add-card-btn"));

    buttons.forEach(btn => {
        const cardName = btn.dataset.cardName;
        if (!cardName || remainingByCard.has(cardName)) {
            return;
        }
        const needed = parseInt(btn.dataset.neededQty || "1", 10);
        remainingByCard.set(cardName, Number.isNaN(needed) || needed < 1 ? 1 : needed);
    });

    function updateCardState(cardName, remaining) {
        const escaped = CSS.escape(cardName);
        document.querySelectorAll(`.qty-remaining-badge[data-card-name="${escaped}"]`).forEach(badge => {
            if (remaining > 0) {
                badge.textContent = `x${remaining}`;
                badge.classList.remove("bg-success", "text-white");
                badge.classList.add("bg-secondary-subtle", "text-dark");
            } else {
                badge.textContent = "✓";
                badge.classList.remove("bg-secondary-subtle", "text-dark");
                badge.classList.add("bg-success", "text-white");
            }
        });

        document.querySelectorAll(`.add-card-btn[data-card-name="${escaped}"]`).forEach(b => {
            b.disabled = remaining <= 0;
        });
    }

    function getCsrfHeaders() {
        const csrfToken = document.querySelector("meta[name='_csrf']")?.content
            || document.querySelector("input[name='_csrf']")?.value;
        const csrfHeader = document.querySelector("meta[name='_csrf_header']")?.content || "X-CSRF-TOKEN";
        const headers = {"Content-Type": "application/json"};
        if (csrfToken) {
            headers[csrfHeader] = csrfToken;
        }
        return headers;
    }

    buttons.forEach(btn => {
        btn.addEventListener("click", async () => {
            const deckId = btn.dataset.deckId;
            if (!deckId) {
                return;
            }
            const deckName = btn.dataset.deckName || "deck";
            const cardId = btn.dataset.cardId;
            const cardName = btn.dataset.cardName || "card";
            const headers = getCsrfHeaders();
            const query = new URLSearchParams({
                cardId: cardId,
                quantity: 1
            });

            btn.disabled = true;
            try {
                const response = await fetch(
                    `/api/v1/decks/${encodeURIComponent(deckId)}/update-checked-existing?` + query.toString(),
                    {method: "POST", headers}
                );
                if (!response.ok) {
                    throw new Error(`HTTP ${response.status}`);
                }
                const updated = await response.json();
                if (updated === true) {
                    const currentRemaining = remainingByCard.get(cardName) ?? 1;
                    const nextRemaining = Math.max(0, currentRemaining - 1);
                    remainingByCard.set(cardName, nextRemaining);
                    updateCardState(cardName, nextRemaining);

                    if (nextRemaining > 0) {
                        ToastManager.success(`Saved 1x ${cardName} to ${deckName} (${nextRemaining} left).`);
                    } else {
                        ToastManager.success(`Saved 1x ${cardName} to ${deckName} (all copies found).`);
                        const row = btn.closest("tr");
                        const ownedBox = row?.querySelector("input.owned");
                        if (ownedBox && !ownedBox.checked) {
                            ownedBox.checked = true;
                            ownedBox.dispatchEvent(new Event("change", {bubbles: true}));
                        }
                    }
                } else {
                    btn.disabled = false;
                    ToastManager.info(`${cardName} was not found in ${deckName}.`);
                }
            } catch (err) {
                btn.disabled = false;
                console.error("Failed to save card to deck", err);
                ToastManager.error(`Failed to save ${cardName} to ${deckName}.`);
            }
        });
    });
});
