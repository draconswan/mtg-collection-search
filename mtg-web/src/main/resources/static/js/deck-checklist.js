const DeckChecklist = (() => {

    function getQuantity(row) {
        return parseInt(
            row.dataset.quantity || "0",
            10
        );
    }

    function updateTotals() {
        let total = 0;
        let proxyCount = 0;
        const typeTotals = {};
        document.querySelectorAll(".card-row")
            .forEach(row => {
                const qty = parseInt(row.dataset.quantity, 10) || 0;
                const type = row.dataset.type;
                total += qty;
                typeTotals[type] = (typeTotals[type] || 0) + qty;
                const cb = row.querySelector(".tri-check");
                if (cb && cb.dataset.proxy === "true") {
                    proxyCount += qty;
                }
            });
        Object.entries(typeTotals)
            .forEach(([type, qty]) => {
                const totalEl = document.getElementById(`typeTotal_${type}`);
                if (totalEl) {
                    totalEl.textContent = qty;
                }
            });
        document.getElementById("totalQuantity")
            ?.replaceChildren(document.createTextNode(`Total Cards: ${total}`));

        const proxyEl = document.getElementById("proxyCount");

        if (proxyEl) {
            proxyEl.textContent = proxyCount > 0 ? `(${proxyCount} proxied)` : "";
        }
    }

    function sendUncheckedCards() {
        const unchecked = Array.from(
            document.querySelectorAll('#saveDeckForm .tri-check')
        )
            .filter(cb => cb.dataset.checked !== "true")
            .map(cb => {
                const row = cb.closest('.card-row');
                const qty = parseInt(row.dataset.quantity, 10) || 0;
                const checkedQty = parseInt(row.dataset.checkedQuantity || "0", 10) || 0;
                const remaining = Math.max(0, qty - checkedQty);
                if (remaining <= 0) {
                    return null;
                }
                const name = row.querySelector('.card-link').textContent;
                return `${remaining} ${name}`;
            })
            .filter(Boolean);

        if (unchecked.length === 0) {
            alert("There are no unchecked cards to send.");
            return;
        }

        document.getElementById('cardNames').value = unchecked.join("\n");
        document.getElementById('sendForm').submit();
    }

    function copyUncheckedCards() {
        const unchecked = Array.from(
            document.querySelectorAll('#saveDeckForm .tri-check')
        )
            .filter(cb => cb.dataset.checked !== "true")
            .map(cb => {
                const label = document.querySelector(`label[for="${cb.id}"]`);
                return `${label.dataset.quantity} ${label.dataset.name}`;
            });

        if (unchecked.length === 0) {
            ToastManager.error("No unchecked cards to copy.");
            return;
        }

        navigator.clipboard.writeText(unchecked.join("\n"))
            .then(() => ToastManager.success("Unchecked cards copied to clipboard."))
            .catch(() => ToastManager.error("Could not copy to clipboard."));
    }

    function init() {
        updateTotals();
        document.addEventListener(
            "card-row-changed",
            updateTotals
        );
        document.getElementById("sendUncheckedBtn")
            ?.addEventListener("click", sendUncheckedCards);

        document.getElementById("copyUncheckedBtn")
            ?.addEventListener("click", copyUncheckedCards);
    }

    return {
        init,
        updateTotals,
        sendUncheckedCards
    };
})();