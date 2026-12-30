document.addEventListener("DOMContentLoaded", () => {
    const runAuditBtn = document.getElementById("runAuditBtn");
    if (runAuditBtn) {
        runAuditBtn.addEventListener("click", () => {
            const selected = Array.from(document.querySelectorAll("#deckTypeForm input:checked"))
                .map(cb => cb.value);

            const params = new URLSearchParams();
            selected.forEach(type => params.append("type", type));

            window.location.href = "/user/decks/all-missing?" + params.toString();
        });
    }

    const checkboxes = document.querySelectorAll(".deck-select-checkbox");
    const auditBtn = document.getElementById("runSelectedAuditBtn");
    if (auditBtn) {
        auditBtn.addEventListener("click", () => {
            const selected = Array.from(checkboxes)
                .filter(cb => cb.checked)
                .map(cb => cb.value);

            const params = new URLSearchParams();
            selected.forEach(deckId => params.append("deckIds", deckId));

            window.location.href = "/user/decks/all-missing?" + params.toString();
        });
    }

    function updateButtonState() {
        if (!auditBtn) {
            return;
        }
        const anyChecked = Array.from(checkboxes).some(cb => cb.checked);
        auditBtn.disabled = !anyChecked;
    }

    checkboxes.forEach(cb => {
        cb.addEventListener("change", updateButtonState);
    });
    updateButtonState();

    const modalEl = document.getElementById("deleteDeckModal");
    if (!modalEl) {
        return;
    }
    const modal = new bootstrap.Modal(modalEl);
    const message = document.getElementById("deleteDeckMessage");
    const confirmForm = document.getElementById("confirmDeleteDeckForm");
    document.querySelectorAll(".delete-deck-btn").forEach(btn => {
        btn.addEventListener("click", () => {
            const deckId = btn.dataset.deckId;
            const deckName = btn.dataset.deckName;
            message.textContent =
                `Are you absolutely sure you want to delete the deck "${deckName}"? This action cannot be undone.`;
            confirmForm.action = `/user/deck/${encodeURIComponent(deckId)}/delete`;
            modal.show();
        });
    });
});
