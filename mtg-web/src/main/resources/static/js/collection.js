document.addEventListener("DOMContentLoaded", () => {
    const tableBody = document.getElementById("collectionTableBody");
    const paginationContainers = document.querySelectorAll(".collection-pagination");
    const pageInfo = document.getElementById("collectionPageInfo");
    const pageSize = document.getElementById("collectionPageSize");
    const errorElement = document.getElementById("collectionError");

    const userId = document.getElementById("collection-details").dataset.userId;

    let currentPage = 0;
    let currentSize = Number(pageSize.value);
    let activeController = null;

    async function loadPage(page) {
        if (activeController) {
            activeController.abort();
        }
        const controller = new AbortController();
        activeController = controller;
        const params = new URLSearchParams({
            userId: userId,
            page: page,
            size: currentSize
        });
        errorElement.hidden = true;
        try {
            const response = await fetch(
                `/api/v1/collection/details?${params}`,
                {signal: controller.signal}
            );
            if (!response.ok) {
                throw new Error(`HTTP ${response.status}`);
            }
            const data = await response.json();
            if (activeController !== controller) {
                return;
            }
            currentPage = data.number;
            renderTable(data.content);
            renderPagination(data);
            renderPageInfo(data);
        } catch (error) {
            if (error.name !== "AbortError") {
                console.error("Failed to load collection:", error);
                errorElement.textContent = "Unable to load collection details.";
                errorElement.hidden = false;
            }
        } finally {
            if (activeController === controller) {
                activeController = null;
            }
        }
    }

    function renderTable(cards) {
        tableBody.replaceChildren();
        if (cards.length === 0) {
            const row = document.createElement("tr");
            const cell = document.createElement("td");
            cell.colSpan = 6;
            cell.className = "text-center text-muted py-4";
            cell.textContent = "No cards found.";
            row.appendChild(cell);
            tableBody.appendChild(row);
            return;
        }
        const fragment = document.createDocumentFragment();
        const currencyFormatter = new Intl.NumberFormat("en-US", {
            style: "currency",
            currency: "USD"
        });
        cards.forEach(card => {
            const row = document.createElement("tr");
            addCell(row, card.ownedQuantity, true);
            addCell(row, card.assignedQuantity, true);
            addLinkedCell(row, card.cardName, card.scryfallURI);
            addCell(row, card.setName + " (" + card.collectorNumber + ")");
            addCell(row, card.unitPrice == null ? "—" : currencyFormatter.format(card.unitPrice), true);
            addCell(row, card.totalValue == null ? "—" : currencyFormatter.format(card.totalValue), true);
            fragment.appendChild(row);
        });
        tableBody.appendChild(fragment);
    }

    function addCell(row, value, alignRight = false) {
        const cell = document.createElement("td");
        cell.textContent = value ?? "—";
        if (alignRight) {
            cell.className = "text-end";
        }
        row.appendChild(cell);
    }

    function addLinkedCell(row, text, url, alignRight = false) {
        const cell = document.createElement("td");
        if (alignRight) {
            cell.className = "text-end";
        }
        if (url) {
            const link = document.createElement("a");
            link.href = url;
            link.textContent = text ?? "";
            link.target = "_blank";
            link.rel = "noopener noreferrer";
            link.className = "collection-card-link";
            cell.appendChild(link);
        } else {
            cell.textContent = text ?? "—";
        }
        row.appendChild(cell);
    }

    function renderPagination(data) {
        paginationContainers.forEach(pagination => {
            pagination.replaceChildren();
            if (data.totalPages <= 1) {
                return;
            }
            const totalPages = data.totalPages;
            const lastPage = totalPages - 1;
            // Previous button
            addPageButton(pagination, "Previous", currentPage - 1, data.first);
            // Always show first page
            addPageButton(pagination, 1, 0, false, currentPage === 0);
            // Calculate sliding window
            const start = Math.max(1, currentPage - 2);
            const end = Math.min(lastPage - 1, currentPage + 2);
            // Ellipsis or adjacent page
            if (start > 1) {
                if (start === 2) {
                    addPageButton(pagination, 2, 1);
                } else {
                    addEllipsis(pagination);
                }
            }
            // Sliding page numbers
            for (let page = start; page <= end; page++) {
                addPageButton(pagination, page + 1, page, false, page === currentPage);
            }
            // Ellipsis or adjacent page
            if (end < lastPage - 1) {
                if (end === lastPage - 2) {
                    addPageButton(pagination, lastPage, lastPage - 1);
                } else {
                    addEllipsis(pagination);
                }
            }
            // Always show last page
            addPageButton(pagination, totalPages, lastPage, false, currentPage === lastPage
            );
            // Next button
            addPageButton(pagination, "Next", currentPage + 1, data.last);
        });
    }

    function addPageButton(pagination, label, page, disabled = false, active = false) {
        const item = document.createElement("li");
        item.className = "page-item";
        if (disabled) {
            item.classList.add("disabled");
        }
        if (active) {
            item.classList.add("active");
        }
        const button = document.createElement("button");
        button.type = "button";
        button.className = "page-link";
        button.textContent = label;
        button.disabled = disabled;
        if (active) {
            button.setAttribute("aria-current", "page");
        }
        button.addEventListener("click", () => loadPage(page));
        item.appendChild(button);
        pagination.appendChild(item);
    }

    function addEllipsis(pagination) {
        const item = document.createElement("li");
        item.className = "page-item disabled";

        const span = document.createElement("span");
        span.className = "page-link";
        span.textContent = "…";
        span.setAttribute("aria-hidden", "true");

        item.appendChild(span);
        pagination.appendChild(item);
    }

    function renderPageInfo(data) {
        if (data.totalElements === 0) {
            pageInfo.textContent = "Showing 0 of 0";
            return;
        }
        const start = data.number * data.size + 1;
        const end = start + data.numberOfElements - 1;
        pageInfo.textContent = `Showing ${start}–${end} of ${data.totalElements}`;
    }

    pageSize.addEventListener("change", () => {
        currentSize = Number(pageSize.value);
        loadPage(0);
    });
    // Initial load
    loadPage(0);
});