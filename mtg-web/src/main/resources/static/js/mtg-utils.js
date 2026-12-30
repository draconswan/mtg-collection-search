const MtgUtils = (() => {
    function getCsrfHeaders(contentType = "application/x-www-form-urlencoded") {
        const headers = contentType ? {"Content-Type": contentType} : {};
        const token = document.querySelector("meta[name='_csrf']")?.content
            || document.querySelector("input[name='_csrf']")?.value;
        const headerName = document.querySelector("meta[name='_csrf_header']")?.content || "X-CSRF-TOKEN";
        if (token) {
            headers[headerName] = token;
        }
        return headers;
    }

    async function postForm(url, body) {
        const response = await fetch(url, {
            method: "POST",
            headers: getCsrfHeaders("application/x-www-form-urlencoded"),
            body: new URLSearchParams(body)
        });
        if (!response.ok) {
            const text = await response.text().catch(() => "");
            throw new Error(text || `Request failed: ${response.status}`);
        }
        return response;
    }

    function setElementError(elementId, message) {
        const errorEl = document.getElementById(elementId);
        if (!errorEl) {
            return;
        }
        errorEl.textContent = message || "";
        errorEl.classList.toggle("d-none", !message);
    }

    function copyToClipboard(text, successMessage, errorMessage = "Could not copy to clipboard.") {
        return navigator.clipboard.writeText(text)
            .then(() => {
                if (typeof ToastManager !== "undefined") {
                    ToastManager.success(successMessage);
                }
            })
            .catch(() => {
                if (typeof ToastManager !== "undefined") {
                    ToastManager.error(errorMessage);
                }
            });
    }

    return {
        getCsrfHeaders,
        postForm,
        setElementError,
        copyToClipboard
    };
})();
