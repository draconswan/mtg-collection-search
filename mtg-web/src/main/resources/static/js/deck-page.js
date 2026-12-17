function sortRows(sortType) {
    document.querySelectorAll('.card-group').forEach(group => {

        const rows = [...group.querySelectorAll('.card-row')];

        rows.sort((a, b) => {

            switch (sortType) {

                case 'cmc':
                    const cmcA = Number(a.dataset.cmc || 0);
                    const cmcB = Number(b.dataset.cmc || 0);

                    if (cmcA !== cmcB) {
                        return cmcA - cmcB;
                    }

                    return a.dataset.cardName.localeCompare(
                        b.dataset.cardName,
                        undefined,
                        { sensitivity: 'base' }
                    );

                case 'name':
                default:
                    return a.dataset.cardName.localeCompare(
                        b.dataset.cardName,
                        undefined,
                        {sensitivity: 'base'}
                    );
            }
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