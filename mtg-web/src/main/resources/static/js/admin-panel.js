import {runDatabaseRefresh} from "/js/refreshWebsocket.js";

const btn = document.getElementById("refreshBtn");
const container = document.getElementById("updateContainer");
const log = document.getElementById("refreshLog");
const bar = document.getElementById("updateProgressBar");

const modalEl = document.getElementById("refreshOptionsModal");
const modal = new bootstrap.Modal(modalEl);

const forceCheckbox = document.getElementById("forceCheckbox");
const updateSetsCheckbox = document.getElementById("updateSetsCheckbox");
const confirmRefreshBtn = document.getElementById("confirmRefreshBtn");

btn.addEventListener("click", () => {
    modal.show();
});

confirmRefreshBtn.addEventListener("click", () => {
    modal.hide();

    modalEl.addEventListener("hidden.bs.modal", () => {
        startRefresh();
    }, {once: true});
});

function startRefresh() {
    container.style.display = "block";
    log.innerHTML = "";
    bar.classList.remove("bg-success");
    bar.classList.add("bg-primary", "progress-bar-striped", "progress-bar-animated");
    bar.style.width = "100%";
    bar.textContent = "0 cards processed";

    runDatabaseRefresh({
        force: forceCheckbox.checked,
        updateSets: updateSetsCheckbox.checked,

        onStatus: msg => {
            const line = document.createElement("div");
            line.textContent = msg;
            log.replaceChildren(line);
        },
        onCount: count => {
            bar.style.width = "100%";
            if (count > 0) {
                bar.textContent = `${count} cards processed`;
            }
        },
        onComplete: () => {
            const line = document.createElement("div");
            line.textContent = "Completed";
            log.replaceChildren(line);
            bar.classList.remove("progress-bar-striped", "progress-bar-animated");
            bar.classList.add("bg-success");
        }
    });
}
