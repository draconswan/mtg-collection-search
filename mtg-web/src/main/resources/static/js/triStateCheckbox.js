const TriStateCheckbox = (() => {

    function updateVisual(cb, visual) {
        const checked = cb.dataset.checked === "true";
        const proxy = cb.dataset.proxy === "true";

        visual.classList.remove(
            "tri-check-none",
            "tri-check-owned",
            "tri-check-proxy"
        );
        if (proxy) {
            visual.classList.add("tri-check-proxy");
        } else if (checked) {
            visual.classList.add("tri-check-owned");
        } else {
            visual.classList.add("tri-check-none");
        }
    }

    function setState(cb, checked, proxy) {
        const row = cb.closest(".card-row");
        const proxyInput = row?.querySelector(".proxy-hidden");
        const checkedQtyInput = row?.querySelector(".checked-qty-hidden");
        const visual = cb.nextElementSibling;

        cb.dataset.checked = checked;
        cb.dataset.proxy = proxy;
        cb.checked = checked === "true";

        if (proxyInput) {
            proxyInput.value = proxy;
        }
        if (row && checkedQtyInput) {
            const totalQty = parseInt(row.dataset.quantity || "0", 10) || 0;
            const newCheckedQty = checked === "true" ? totalQty : 0;
            checkedQtyInput.value = newCheckedQty;
            row.dataset.checkedQuantity = newCheckedQty;
            row.querySelector(".partial-checked-badge")?.remove();
        }

        updateVisual(cb, visual);
    }

    function applyTriState(checkedValue, proxyValue) {
        document.querySelectorAll(".tri-check")
            .forEach(cb => setState(cb, checkedValue, proxyValue));
    }

    function checkAll() {
        applyTriState("true", "false");
    }

    function uncheckAll() {
        applyTriState("false", "false");
    }

    function proxyAll() {
        applyTriState("false", "true");
    }

    function init() {
        document.querySelectorAll(".tri-check")
            .forEach(cb => {
                const row = cb.closest(".card-row");
                const proxyInput = row?.querySelector(".proxy-hidden");
                if (!proxyInput) {
                    return;
                }
                cb.style.display = "none";
                const visual = document.createElement("span");
                visual.className = "tri-check-visual";
                cb.insertAdjacentElement("afterend", visual);
                updateVisual(cb, visual);
                visual.addEventListener(
                    "click",
                    () => {
                        let checked = cb.dataset.checked === "true";
                        let proxy = cb.dataset.proxy === "true";
                        if (!checked && !proxy) {
                            checked = true;
                            proxy = false;
                        } else if (checked && !proxy) {
                            checked = true;
                            proxy = true;
                        } else {
                            checked = false;
                            proxy = false;
                        }
                        setState(cb, String(checked), String(proxy));
                    }
                );
            });
        document.getElementById("checkAllBtn")
            ?.addEventListener("click", checkAll);

        document.getElementById("uncheckAllBtn")
            ?.addEventListener("click", uncheckAll);
    }

    return {
        init,
        updateVisual,
        checkAll,
        uncheckAll,
        proxyAll
    };

})();