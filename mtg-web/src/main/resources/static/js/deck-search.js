const DeckSearch = (() => {
    let searchTimeout = null;
    let selectedCardId = null;

    async function searchCards(query) {
        const results = document.getElementById("cardSearchResults");

        const response = await fetch(`/api/v1/cards/search?cardName=${encodeURIComponent(query)}`);
        if (!response.ok) {
            return;
        }

        const cards = await response.json();
        results.innerHTML = "";

        if (cards.length === 0) {
            results.style.display = "none";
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

        results.style.display = cards.length ? "block" : "none";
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

        const response = await fetch(`/api/v1/decks/${deckId}/add-card`, {
                method: "POST",
                headers: {"Content-Type": "application/x-www-form-urlencoded"},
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

        document.getElementById("addSelectedCardBtn")
            ?.addEventListener("click", addCard);
    }

    return {init};

})();