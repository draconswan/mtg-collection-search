document.addEventListener("DOMContentLoaded", () => {
    const modalEl = document.getElementById("exportDeckModal");
    const openBtn = document.getElementById("openExportDeckBtn");
    if (!modalEl || !openBtn) {
        return;
    }

    const formatSelect = document.getElementById("exportFormatSelect");
    const outputArea = document.getElementById("exportDeckOutput");
    const copyBtn = document.getElementById("copyExportBtn");
    const downloadBtn = document.getElementById("downloadExportBtn");
    const errorEl = document.getElementById("exportDeckError");
    const deckId = openBtn.dataset.deckId;
    const deckName = openBtn.dataset.deckName || "decklist";
    const cache = new Map();

    function showError(msg) {
        if (!errorEl) return;
        if (msg) {
            errorEl.textContent = msg;
            errorEl.classList.remove("d-none");
        } else {
            errorEl.textContent = "";
            errorEl.classList.add("d-none");
        }
    }

    async function loadExport(format) {
        showError("");
        if (cache.has(format)) {
            outputArea.value = cache.get(format);
            return;
        }
        outputArea.value = "Loading…";
        copyBtn.disabled = true;
        downloadBtn.disabled = true;
        try {
            const response = await fetch(
                `/user/deck/${encodeURIComponent(deckId)}/export?format=${encodeURIComponent(format)}`
            );
            if (!response.ok) {
                throw new Error(`HTTP ${response.status}`);
            }
            const text = await response.text();
            cache.set(format, text);
            outputArea.value = text;
        } catch (err) {
            console.error("Failed to export deck", err);
            outputArea.value = "";
            showError("Failed to generate deck export.");
        } finally {
            copyBtn.disabled = false;
            downloadBtn.disabled = false;
        }
    }

    openBtn.addEventListener("click", () => {
        cache.clear();
        loadExport(formatSelect.value);
        bootstrap.Modal.getOrCreateInstance(modalEl).show();
    });

    formatSelect?.addEventListener("change", () => {
        loadExport(formatSelect.value);
    });

    copyBtn?.addEventListener("click", () => {
        const text = outputArea.value;
        if (!text) {
            ToastManager.error("Nothing to copy.");
            return;
        }
        navigator.clipboard.writeText(text)
            .then(() => ToastManager.success("Decklist copied to clipboard."))
            .catch(() => ToastManager.error("Could not copy to clipboard."));
    });

    downloadBtn?.addEventListener("click", () => {
        const text = outputArea.value;
        if (!text) {
            ToastManager.error("Nothing to download.");
            return;
        }
        const safeName = deckName.toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "") || "decklist";
        const format = formatSelect.value || "bulk";
        const blob = new Blob([text], {type: "text/plain;charset=utf-8"});
        const url = URL.createObjectURL(blob);
        const link = document.createElement("a");
        link.href = url;
        link.download = `${safeName}-${format}.txt`;
        document.body.appendChild(link);
        link.click();
        link.remove();
        URL.revokeObjectURL(url);
    });
});
