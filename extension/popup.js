const viewSetup = document.getElementById("viewSetup");
const viewMain = document.getElementById("viewMain");
const viewSettings = document.getElementById("viewSettings");

const setupForm = document.getElementById("setupForm");
const serverUrlInput = document.getElementById("serverUrlInput");
const inviteCodeInput = document.getElementById("inviteCodeInput");
const toggleCodeBtn = document.getElementById("toggleCodeBtn");
const setupError = document.getElementById("setupError");
const connectBtn = document.getElementById("connectBtn");

const statusPill = document.getElementById("statusPill");
const statusPillLabel = document.getElementById("statusPillLabel");
const statusStrip = document.getElementById("statusStrip");
const statusTitle = document.getElementById("statusTitle");
const countdownText = document.getElementById("countdownText");
const statusDesc = document.getElementById("statusDesc");
const openSettingsBtn = document.getElementById("openSettingsBtn");
const toggleRunBtn = document.getElementById("toggleRunBtn");

const backBtn = document.getElementById("backBtn");
const minPauseInput = document.getElementById("minPauseInput");
const maxPauseInput = document.getElementById("maxPauseInput");
const intervalHelper = document.getElementById("intervalHelper");
const savedBadge = document.getElementById("savedBadge");
const disconnectBtn = document.getElementById("disconnectBtn");
const disconnectConfirm = document.getElementById("disconnectConfirm");
const cancelDisconnectBtn = document.getElementById("cancelDisconnectBtn");
const confirmDisconnectBtn = document.getElementById("confirmDisconnectBtn");

let currentState = null;
let showingSettings = false;
let savedTimer = null;

function send(message) {
  return new Promise((resolve) => {
    chrome.runtime.sendMessage(message, (res) => {
      if (chrome.runtime.lastError) {
        resolve({ ok: false, error: chrome.runtime.lastError.message });
        return;
      }
      resolve(res || { ok: false, error: "Could not reach extension." });
    });
  });
}

function showView(name) {
  viewSetup.classList.toggle("hidden", name !== "setup");
  viewMain.classList.toggle("hidden", name !== "main");
  viewSettings.classList.toggle("hidden", name !== "settings");
}

function formatCountdown(nextRunAt) {
  if (!nextRunAt) return "";
  const totalSec = Math.max(0, Math.ceil((nextRunAt - Date.now()) / 1000));
  const mm = String(Math.floor(totalSec / 60)).padStart(2, "0");
  const ss = String(totalSec % 60).padStart(2, "0");
  return `${mm}:${ss}`;
}

function render(state) {
  currentState = state;
  if (!state.connected) {
    showingSettings = false;
    showView("setup");
    return;
  }

  if (showingSettings) {
    showView("settings");
    if (document.activeElement !== minPauseInput) {
      minPauseInput.value = String(state.minPauseSec ?? 15);
    }
    if (document.activeElement !== maxPauseInput) {
      maxPauseInput.value = String(state.maxPauseSec ?? 45);
    }
    return;
  }

  showView("main");
  const st = state.status || (state.paused ? "PAUSED" : "WAITING");
  statusPill.className = "pill";
  statusStrip.classList.remove("alert");
  countdownText.classList.add("hidden");

  if (st === "RUNNING") {
    statusPill.classList.add("run");
    statusPillLabel.textContent = "Running";
    statusTitle.textContent = "Working on a profile";
    statusDesc.textContent = state.message || "Waiting before the next open.";
    if (state.nextRunAt) {
      countdownText.textContent = formatCountdown(state.nextRunAt);
      countdownText.classList.remove("hidden");
    }
    toggleRunBtn.textContent = "Pause";
    toggleRunBtn.className = "btn btn-pause";
  } else if (st === "WAITING") {
    statusPill.classList.add("run");
    statusPillLabel.textContent = "Waiting";
    statusTitle.textContent = "Ready for next profile";
    statusDesc.textContent = state.message || "Checking the queue shortly.";
    if (state.nextRunAt) {
      countdownText.textContent = formatCountdown(state.nextRunAt);
      countdownText.classList.remove("hidden");
    }
    toggleRunBtn.textContent = "Pause";
    toggleRunBtn.className = "btn btn-pause";
  } else if (st === "BLOCKED") {
    statusPill.classList.add("blocked");
    statusPillLabel.textContent = "Blocked";
    statusStrip.classList.add("alert");
    statusTitle.textContent = "LinkedIn check needed";
    statusDesc.textContent =
      state.message || "Sign in or finish the check in your LinkedIn tab, then click Resume.";
    toggleRunBtn.textContent = "Resume";
    toggleRunBtn.className = "btn btn-primary";
  } else if (st === "LIMIT_REACHED") {
    statusPill.classList.add("paused");
    statusPillLabel.textContent = "Limit reached";
    statusTitle.textContent = "Daily limit reached";
    statusDesc.textContent =
      state.message || "Resets automatically at 12:00 AM IST.";
    toggleRunBtn.textContent = "Pause";
    toggleRunBtn.className = "btn btn-pause";
  } else if (st === "OFFLINE" || st === "NO_SERVER") {
    statusPill.classList.add("warn");
    statusPillLabel.textContent = st === "OFFLINE" ? "Offline" : "No server";
    statusTitle.textContent = st === "OFFLINE" ? "You're offline" : "Server unavailable";
    statusDesc.textContent =
      state.message ||
      (st === "OFFLINE"
        ? "Connect to the internet to continue."
        : "Can't reach the AlumX server right now.");
    toggleRunBtn.textContent = "Pause";
    toggleRunBtn.className = "btn btn-pause";
  } else {
    statusPill.classList.add("paused");
    statusPillLabel.textContent = "Paused";
    statusTitle.textContent = "Paused";
    statusDesc.textContent = "Profiles won't open until you resume.";
    toggleRunBtn.textContent = "Resume";
    toggleRunBtn.className = "btn btn-primary";
  }
}

toggleCodeBtn.addEventListener("click", () => {
  const isPassword = inviteCodeInput.type === "password";
  inviteCodeInput.type = isPassword ? "text" : "password";
  toggleCodeBtn.textContent = isPassword ? "Hide" : "Show";
});

setupForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  setupError.classList.add("hidden");
  connectBtn.disabled = true;
  connectBtn.textContent = "Connecting…";

  const res = await send({
    type: "CONNECT",
    serverUrl: serverUrlInput.value,
    inviteCode: inviteCodeInput.value
  });

  connectBtn.disabled = false;
  connectBtn.textContent = "Connect";

  if (!res.ok) {
    setupError.textContent =
      res.error || "Couldn't connect. Check the server URL and invite code, then try again.";
    setupError.classList.remove("hidden");
    return;
  }
  inviteCodeInput.value = "";
  render(res.state);
});

toggleRunBtn.addEventListener("click", async () => {
  const action =
    currentState && (currentState.paused || currentState.status === "BLOCKED") ? "RESUME" : "PAUSE";
  const res = await send({ type: action });
  if (res.ok && res.state) render(res.state);
});

openSettingsBtn.addEventListener("click", () => {
  showingSettings = true;
  disconnectBtn.classList.remove("hidden");
  disconnectConfirm.classList.add("hidden");
  if (currentState) render(currentState);
});

backBtn.addEventListener("click", () => {
  showingSettings = false;
  if (currentState) render(currentState);
});

async function saveIntervals() {
  const minVal = Number(minPauseInput.value);
  const maxVal = Number(maxPauseInput.value);
  if (!Number.isFinite(minVal) || !Number.isFinite(maxVal) || minVal < 2 || maxVal < 2 || minVal > maxVal) {
    minPauseInput.classList.toggle("invalid", minVal > maxVal || minVal < 2);
    maxPauseInput.classList.toggle("invalid", minVal > maxVal || maxVal < 2);
    intervalHelper.textContent = "Min must be ≤ Max";
    intervalHelper.classList.add("invalid-text");
    savedBadge.classList.add("hidden");
    return;
  }
  minPauseInput.classList.remove("invalid");
  maxPauseInput.classList.remove("invalid");
  intervalHelper.textContent = "Random pause between min and max.";
  intervalHelper.classList.remove("invalid-text");

  const res = await send({ type: "SAVE_INTERVALS", minPauseSec: minVal, maxPauseSec: maxVal });
  if (res.ok) {
    currentState = res.state;
    savedBadge.classList.remove("hidden");
    if (savedTimer) clearTimeout(savedTimer);
    savedTimer = setTimeout(() => savedBadge.classList.add("hidden"), 1500);
  }
}

minPauseInput.addEventListener("change", saveIntervals);
maxPauseInput.addEventListener("change", saveIntervals);

disconnectBtn.addEventListener("click", () => {
  disconnectBtn.classList.add("hidden");
  disconnectConfirm.classList.remove("hidden");
});

cancelDisconnectBtn.addEventListener("click", () => {
  disconnectConfirm.classList.add("hidden");
  disconnectBtn.classList.remove("hidden");
});

confirmDisconnectBtn.addEventListener("click", async () => {
  const res = await send({ type: "DISCONNECT" });
  if (res.ok && res.state) {
    showingSettings = false;
    render(res.state);
  }
});

chrome.storage.onChanged.addListener((changes, areaName) => {
  if (areaName === "local" && changes.alumx_worker_state?.newValue) {
    render(changes.alumx_worker_state.newValue);
  }
});

send({ type: "GET_STATE" }).then((res) => {
  if (res.ok && res.state) render(res.state);
});

setInterval(() => {
  if (currentState && currentState.connected && !showingSettings && currentState.nextRunAt) {
    render(currentState);
  }
}, 1000);
