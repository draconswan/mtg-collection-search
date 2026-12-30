document.addEventListener("DOMContentLoaded", () => {
    document.querySelectorAll(".add-card-btn").forEach(btn => {
        btn.addEventListener("click", async () => {
            const deckId = btn.dataset.deckId;
            const cardId = btn.dataset.cardId;
            const zone = btn.dataset.zone;
            const query = new URLSearchParams({
                cardId: cardId,
                zone: zone,
                quantity: 1
            });
            try {
                await fetch(`/api/v1/decks/${encodeURIComponent(deckId)}/update-checked-existing?` + query.toString(), {
                    method: "POST",
                    headers: MtgUtils.getCsrfHeaders("application/json")
                });
                const params = new URLSearchParams(window.location.search);
                window.location.href = `/user/decks/all-missing?${params.toString()}`;
            } catch (err) {
                console.error("Update failed", err);
            }
        });
    });
});
