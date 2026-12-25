const DeckSearch = (() => {
    let searchTimeout = null;
    let selectedCardId = null;

    function normalizeFormat(raw) {
        return (raw || "").toLowerCase().replace(/[\s_-]+/g, "");
    }

    function formatEnforcesColorIdentity(rawFormat) {
        const addCardSection = document.getElementById("addCardSection");
        const list = addCardSection?.dataset.colorRestrictedFormats || "";
        if (!list) {
            return false;
        }
        const allowed = list.split(",").filter(Boolean);
        return allowed.includes(normalizeFormat(rawFormat));
    }

    function updateColorFilterVisibility() {
        const wrapper = document.getElementById("colorFilterWrapper");
        const formatSelect = document.getElementById("deckFormat");
        if (!wrapper || !formatSelect) {
            return;
        }
        const show = formatEnforcesColorIdentity(formatSelect.value);
        wrapper.classList.toggle("d-none", !show);
    }

    function buildSearchParams(query) {
        const params = new URLSearchParams({cardName: query});
        const formatCheckbox = document.getElementById("filterByFormat");
        const formatSelect = document.getElementById("deckFormat");
        if (formatCheckbox?.checked && formatSelect?.value) {
            params.set("format", formatSelect.value);
        }

        const colorCheckbox = document.getElementById("filterByColor");
        const addCardSection = document.getElementById("addCardSection");
        const deckColors = addCardSection?.dataset.deckColors || "";
        if (colorCheckbox?.checked && deckColors.length > 0 && formatEnforcesColorIdentity(formatSelect?.value)) {
            params.set("colors", deckColors);
        }

        return params;
    }

    function updateFormatLabel() {
        const label = document.getElementById("activeFormatLabel");
        const formatSelect = document.getElementById("deckFormat");
        if (!label || !formatSelect) {
            return;
        }
        label.textContent = formatSelect.value ? `(${formatSelect.value})` : "";
    }

    async function searchCards(query) {
        const results = document.getElementById("cardSearchResults");
        const params = buildSearchParams(query);

        const response = await fetch(`/api/v1/cards/search?${params.toString()}`);
        if (!response.ok) {
            return;
        }

        const cards = await response.json();
        results.innerHTML = "";

        if (cards.length === 0) {
            const emptyItem = document.createElement("div");
            emptyItem.className = "list-group-item text-muted small";
            emptyItem.textContent = "No matching cards found.";
            results.append(emptyItem);
            results.style.display = "block";
            return;
        }

        cards.forEach(card => {
            const button = document.createElement("button");
            button.type = "button";
            button.className = "list-group-item list-group-item-action";
            button.textContent = card.displayName;

            button.addEventListener("click", () => {
                document.getElementById("cardSearch").value = card.displayName;
                selectedCardId = card.id;
                results.style.display = "none";
            });

            results.append(button);
        });

        results.style.display = "block";
    }

    function rerunSearchIfActive() {
        const searchInput = document.getElementById("cardSearch");
        if (!searchInput) {
            return;
        }
        const query = searchInput.value.trim();
        if (query.length >= 2) {
            selectedCardId = null;
            searchCards(query);
        }
    }

    async function addCard() {
        const deckId = document.querySelector("input[name='deckId']").value;
        const msg = document.getElementById("addCardMessage");

        if (!selectedCardId) {
            if (msg) {
                msg.textContent = "Select a card from the list.";
            }
            return;
        }

        const headers = {"Content-Type": "application/x-www-form-urlencoded"};
        const csrfToken = document.querySelector("meta[name='_csrf']")?.content;
        const csrfHeader = document.querySelector("meta[name='_csrf_header']")?.content || "X-CSRF-TOKEN";
        if (csrfToken) {
            headers[csrfHeader] = csrfToken;
        }

        const response = await fetch(`/api/v1/decks/${encodeURIComponent(deckId)}/add-card`, {
                method: "POST",
                headers,
                body: `cardId=${encodeURIComponent(selectedCardId)}&zone=mainboard`
            }
        );

        if (response.ok) {
            if (msg) {
                msg.textContent = "Card added! Reloading…";
            }
            setTimeout(() => location.reload(), 600);
        } else {
            if (msg) {
                msg.textContent = "Failed to add card.";
            }
        }
    }

    function init() {
        const searchInput = document.getElementById("cardSearch");
        const resultsBox = document.getElementById("cardSearchResults");
        const formatCheckbox = document.getElementById("filterByFormat");
        const colorCheckbox = document.getElementById("filterByColor");
        const formatSelect = document.getElementById("deckFormat");

        updateFormatLabel();
        updateColorFilterVisibility();

        searchInput?.addEventListener("input", () => {
            const query = searchInput.value.trim();
            selectedCardId = null;
            clearTimeout(searchTimeout);
            if (query.length < 2) {
                resultsBox.style.display = "none";
                return;
            }
            searchTimeout = setTimeout(() => searchCards(query), 250);
        });

        formatCheckbox?.addEventListener("change", rerunSearchIfActive);
        colorCheckbox?.addEventListener("change", rerunSearchIfActive);
        formatSelect?.addEventListener("change", () => {
            updateFormatLabel();
            updateColorFilterVisibility();
            rerunSearchIfActive();
        });

        document.addEventListener("click", (event) => {
            if (!resultsBox || !searchInput) {
                return;
            }
            if (!resultsBox.contains(event.target) && event.target !== searchInput) {
                resultsBox.style.display = "none";
            }
        });

        document.getElementById("addSelectedCardBtn")
            ?.addEventListener("click", addCard);
    }

    return {init};

})();
