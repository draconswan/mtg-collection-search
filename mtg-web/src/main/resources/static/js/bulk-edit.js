document.addEventListener("DOMContentLoaded", () => {
    const textarea = document.getElementById("rawDecklist");
    const original = document.getElementById("originalDecklistData");
    const countBadge = document.getElementById("parsedCardCount");
    const copyBtn = document.getElementById("copyDecklistBtn");
    const resetBtn = document.getElementById("resetDecklistBtn");

    const zoneHeaderRegex = /^(mainboard|mb|sideboard|sb|commander|commander zone|cmd|companion|maybeboard|maybe):?$/i;

    function updateCardCount() {
        if (!textarea || !countBadge) {
            return;
        }
        let total = 0;
        for (const rawLine of textarea.value.split("\n")) {
            const line = rawLine.trim();
            if (!line || line.startsWith("//") || line.startsWith("#") || zoneHeaderRegex.test(line)) {
                continue;
            }
            const withoutPrefix = line.replace(/^(mb|sb|cmd|comp|maybe):\s*/i, "");
            const match = withoutPrefix.match(/^(\d+)[xX]?\s+/);
            total += match ? parseInt(match[1], 10) : 1;
        }
        countBadge.textContent = `${total} card${total === 1 ? "" : "s"}`;
    }

    copyBtn?.addEventListener("click", () => {
        MtgUtils.copyToClipboard(textarea.value, "Decklist copied to clipboard.");
    });

    resetBtn?.addEventListener("click", () => {
        if (original) {
            textarea.value = original.value;
            updateCardCount();
            ToastManager.info("Restored current saved decklist.");
        }
    });

    textarea?.addEventListener("input", updateCardCount);
    updateCardCount();
});
