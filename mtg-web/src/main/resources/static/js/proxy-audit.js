document.addEventListener("DOMContentLoaded", () => {
    const copyBtn = document.getElementById("copyToClipboardBtn");
    if (!copyBtn) {
        return;
    }
    copyBtn.addEventListener("click", () => {
        const rows = document.querySelectorAll("tbody tr");
        let output = "";

        rows.forEach(row => {
            const name = row.children[0].innerText.trim();
            const count = row.children[1].innerText.trim();
            output += `${count} ${name}\n`;
        });

        MtgUtils.copyToClipboard(output, "Moxfield list copied to clipboard.", "Failed to copy proxy list.");
    });
});
