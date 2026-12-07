const ToastManager = (() => {

    function show(message, type = "success") {
        const toastEl = document.getElementById("copyToast");
        toastEl.querySelector(".toast-body").textContent = message;
        toastEl.className = `toast text-bg-${type} border-0`;
        bootstrap.Toast.getOrCreateInstance(
            toastEl,
            {
                delay: 3000,
                autohide: true
            }
        ).show();
    }

    function success(message) {
        show(message, "success");
    }

    function error(message) {
        show(message, "danger");
    }

    function info(message) {
        show(message, "info");
    }

    return {
        show,
        success,
        error,
        info
    };
})();