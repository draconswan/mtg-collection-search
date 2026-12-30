function sortRows(sortType) {
    document.querySelectorAll('.card-group').forEach(group => {

        const rows = [...group.querySelectorAll('.card-row')];

        const byName = (a, b) => a.dataset.cardName.localeCompare(
            b.dataset.cardName,
            undefined,
            {sensitivity: 'base'}
        );

        rows.sort((a, b) => {
            if (sortType === 'cmc') {
                const cmcDiff = Number(a.dataset.cmc || 0) - Number(b.dataset.cmc || 0);
                if (cmcDiff !== 0) {
                    return cmcDiff;
                }
            } else if (sortType === 'price-asc') {
                const priceA = CardRowActions.resolveEffectivePrice(a);
                const priceB = CardRowActions.resolveEffectivePrice(b);
                if (priceA === null && priceB !== null) {
                    return 1;
                }
                if (priceA !== null && priceB === null) {
                    return -1;
                }
                if (priceA !== null && priceB !== null && priceA !== priceB) {
                    return priceA - priceB;
                }
            }
            return byName(a, b);
        });

        rows.forEach(row => group.appendChild(row));
    });
}

document.addEventListener(
    "DOMContentLoaded",
    () => {
        CardRowActions.init();
        DeckSearch.init();
        DeckChecklist.init();
        TriStateCheckbox.init();

        const sortSelect = document.getElementById('card-sort-order');
        if (!sortSelect) {
            return;
        }
        sortSelect.addEventListener('change', () => {
            sortRows(sortSelect.value);
        });
    }
);