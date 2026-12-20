/**
 * Production AlumX Worker background script (Chrome MV3 service worker & Zen/Firefox MV3 event page).
 *
 * Uses the hybrid real-browser method (zero manual Voyager API calls, zero cookie reading):
 *   1. Pulls a job slug from POST /worker/lease
 *   2. Opens https://www.linkedin.com/in/<slug>/ in one quiet background tab
 *   3. Checks for login/checkpoint redirect on the real tab URL
 *   4. Runs extractProfileFromPage() (embedded page JSON first, DOM fallback second)
 *   5. Closes the background tab and submits the result to POST /worker/submit
 */

import { extractProfileFromPage } from "./tab-extractor.js";

const STORAGE_KEY = "alumx_worker_state";
const ALARM_NAME = "alumx_worker_tick";
const TAB_LOAD_TIMEOUT_MS = 25_000;

const DEFAULT_STATE = {
  connected: false,
  serverUrl: "",
  workerToken: "",
  workerName: "",
  paused: false,
  status: "IDLE", // IDLE | RUNNING | WAITING | PAUSED | BLOCKED | LIMIT_REACHED | OFFLINE | NO_SERVER
  message: "",
  minPauseSec: 15,
  maxPauseSec: 45,
  nextRunAt: null
};

let processing = false;
let shortTimer = null;

async function getState() {
  const stored = await chrome.storage.local.get(STORAGE_KEY);
  return { ...DEFAULT_STATE, ...(stored[STORAGE_KEY] || {}) };
}

async function setState(patch) {
  const current = await getState();
  const next = { ...current, ...patch };
  await chrome.storage.local.set({ [STORAGE_KEY]: next });
  return next;
}

function normalizeServerUrl(raw) {
  const trimmed = String(raw || "").trim().replace(/\/+$/, "");
  const parsed = new URL(trimmed);
  if (parsed.protocol !== "https:" && parsed.hostname !== "localhost" && parsed.hostname !== "127.0.0.1") {
    throw new Error("Server URL must use https://");
  }
  return parsed.origin;
}

function clearScheduledTick() {
  if (shortTimer !== null) {
    clearTimeout(shortTimer);
    shortTimer = null;
  }
  chrome.alarms.clear(ALARM_NAME);
}

async function scheduleNextTick(delayMs) {
  clearScheduledTick();
  const when = Date.now() + delayMs;
  await setState({ nextRunAt: when });
  if (delayMs <= 30_000) {
    shortTimer = setTimeout(() => {
      shortTimer = null;
      runTick();
    }, delayMs);
    chrome.alarms.create(ALARM_NAME, { when: when + 2_000 });
  } else {
    chrome.alarms.create(ALARM_NAME, { when });
  }
}

function randomDelayMs(minSec, maxSec) {
  const low = Math.max(2, Number(minSec) || 15);
  const high = Math.max(low, Number(maxSec) || 45);
  return Math.round((low + Math.random() * (high - low)) * 1000);
}

function isBlockedUrl(url) {
  if (!url) return false;
  const lower = url.toLowerCase();
  return (
    lower.includes("/login") ||
    lower.includes("/uas/") ||
    lower.includes("/authwall") ||
    lower.includes("/checkpoint") ||
    lower.includes("/challenge")
  );
}

function waitForTabComplete(tabId, timeoutMs) {
  return new Promise((resolve, reject) => {
    let settled = false;
    const finish = (err, tab) => {
      if (settled) return;
      settled = true;
      clearTimeout(timer);
      chrome.tabs.onUpdated.removeListener(onUpdated);
      chrome.tabs.onRemoved.removeListener(onRemoved);
      if (err) reject(err);
      else resolve(tab);
    };

    const timer = setTimeout(() => {
      finish(new Error("Profile page timed out while loading."));
    }, timeoutMs);

    const onUpdated = (updatedId, changeInfo, tab) => {
      if (updatedId !== tabId) return;
      if (tab?.url && isBlockedUrl(tab.url)) {
        finish(null, tab);
        return;
      }
      if (changeInfo.status === "complete") {
        finish(null, tab);
      }
    };

    const onRemoved = (removedId) => {
      if (removedId === tabId) {
        finish(new Error("Background tab was closed before finishing."));
      }
    };

    chrome.tabs.onUpdated.addListener(onUpdated);
    chrome.tabs.onRemoved.addListener(onRemoved);
  });
}

async function fetchProfileViaTab(slug) {
  const profileUrl = `https://www.linkedin.com/in/${encodeURIComponent(slug)}/`;
  let tab = null;
  try {
    tab = await chrome.tabs.create({ url: profileUrl, active: false });
    const loadedTab = await waitForTabComplete(tab.id, TAB_LOAD_TIMEOUT_MS);

    if (isBlockedUrl(loadedTab?.url)) {
      return {
        ok: false,
        code: "SESSION_REJECTED",
        fatal: true,
        error: "Sign in or finish the check in your LinkedIn tab, then click Resume."
      };
    }

    const injected = await chrome.scripting.executeScript({
      target: { tabId: tab.id },
      func: extractProfileFromPage,
      args: [slug]
    });

    const result = injected?.[0]?.result;
    if (!result) {
      return {
        ok: false,
        code: "FAILED",
        fatal: false,
        error: "Could not read profile data from tab."
      };
    }
    return result;
  } catch (err) {
    return {
      ok: false,
      code: "FAILED",
      fatal: false,
      error: err?.message || "Failed to load profile tab."
    };
  } finally {
    if (tab?.id !== undefined) {
      try {
        await chrome.tabs.remove(tab.id);
      } catch {
        // Tab may already be closed.
      }
    }
  }
}

async function submitToServer(state, payload) {
  await fetch(`${state.serverUrl}/worker/submit`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${state.workerToken}`
    },
    body: JSON.stringify(payload)
  });
}

async function runTick() {
  if (processing) return;
  const state = await getState();
  if (!state.connected || state.paused) return;

  processing = true;
  try {
    let leaseRes;
    try {
      leaseRes = await fetch(`${state.serverUrl}/worker/lease`, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${state.workerToken}`
        }
      });
    } catch {
      await setState({
        status: navigator.onLine ? "NO_SERVER" : "OFFLINE",
        message: navigator.onLine
          ? "Can't reach the AlumX server right now."
          : "Connect to the internet to continue."
      });
      await scheduleNextTick(20_000);
      return;
    }

    if (leaseRes.status === 401 || leaseRes.status === 403) {
      clearScheduledTick();
      await setState({
        connected: false,
        workerToken: "",
        paused: false,
        status: "IDLE",
        message: "",
        nextRunAt: null
      });
      return;
    }

    if (leaseRes.status === 204) {
      const limitReached = leaseRes.headers.get("X-Alumx-Limit-Reached") === "true";
      if (limitReached) {
        await setState({
          status: "LIMIT_REACHED",
          message: "Today's limit reached. Resets at 12:00 AM IST."
        });
        await scheduleNextTick(3 * 60 * 1000);
        return;
      }
      await setState({
        status: "WAITING",
        message: "Ready for the next profile."
      });
      await scheduleNextTick(randomDelayMs(state.minPauseSec, state.maxPauseSec));
      return;
    }

    if (!leaseRes.ok) {
      await setState({
        status: "NO_SERVER",
        message: "AlumX server returned an error. Retrying soon."
      });
      await scheduleNextTick(20_000);
      return;
    }

    const job = await leaseRes.json();
    const slug = job.slug;
    await setState({
      status: "RUNNING",
      message: "Reading a profile in the background."
    });

    const outcome = await fetchProfileViaTab(slug);
    if (outcome.ok && outcome.profile) {
      await submitToServer(state, {
        slug,
        status: "FINISHED",
        fullName: outcome.profile.fullName,
        profilePic: outcome.profile.profilePic,
        educationSummary: outcome.profile.educationSummary,
        graduationYear: outcome.profile.graduationYear,
        positions: outcome.profile.positions,
        educations: outcome.profile.educations
      });
      await setState({ status: "RUNNING", message: "Waiting before the next open." });
      await scheduleNextTick(randomDelayMs(state.minPauseSec, state.maxPauseSec));
      return;
    }

    await submitToServer(state, {
      slug,
      status: outcome.code || "FAILED",
      error: outcome.error || "Profile extraction failed."
    }).catch(() => {});

    if (outcome.fatal) {
      clearScheduledTick();
      await setState({
        paused: true,
        status: "BLOCKED",
        message: outcome.error || "Sign in or finish the check in your LinkedIn tab, then click Resume.",
        nextRunAt: null
      });
      return;
    }

    await setState({ status: "WAITING", message: outcome.error || "Skipping profile. Moving to next." });
    await scheduleNextTick(randomDelayMs(state.minPauseSec, state.maxPauseSec));
  } finally {
    processing = false;
  }
}

async function resumeIfConnected() {
  const state = await getState();
  if (state.connected && !state.paused) {
    scheduleNextTick(3_000);
  }
}

chrome.runtime.onStartup.addListener(() => {
  resumeIfConnected();
});

chrome.runtime.onInstalled.addListener(() => {
  resumeIfConnected();
});

chrome.alarms.onAlarm.addListener((alarm) => {
  if (alarm.name === ALARM_NAME) {
    runTick();
  }
});

chrome.runtime.onMessage.addListener((message, _sender, sendResponse) => {
  (async () => {
    switch (message?.type) {
      case "GET_STATE": {
        sendResponse({ ok: true, state: await getState() });
        return;
      }
      case "CONNECT": {
        let serverUrl;
        try {
          serverUrl = normalizeServerUrl(message.serverUrl);
        } catch {
          sendResponse({ ok: false, error: "Enter a valid https:// server URL." });
          return;
        }
        const inviteCode = String(message.inviteCode || "").trim();
        if (!inviteCode) {
          sendResponse({ ok: false, error: "Enter your invite code." });
          return;
        }
        let res;
        try {
          res = await fetch(`${serverUrl}/worker/register`, {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ inviteCode })
          });
        } catch {
          sendResponse({
            ok: false,
            error: "Couldn't connect. Check the server URL and invite code, then try again."
          });
          return;
        }
        if (!res.ok) {
          sendResponse({
            ok: false,
            error: "Couldn't connect. Check the server URL and invite code, then try again."
          });
          return;
        }
        const data = await res.json();
        const next = await setState({
          connected: true,
          serverUrl,
          workerToken: data.token,
          workerName: data.name || "",
          paused: false,
          status: "WAITING",
          message: "Ready for the next profile.",
          nextRunAt: null
        });
        sendResponse({ ok: true, state: next });
        runTick();
        return;
      }
      case "PAUSE": {
        clearScheduledTick();
        const next = await setState({
          paused: true,
          status: "PAUSED",
          message: "Profiles won't open until you resume.",
          nextRunAt: null
        });
        sendResponse({ ok: true, state: next });
        return;
      }
      case "RESUME": {
        const next = await setState({
          paused: false,
          status: "WAITING",
          message: "Ready for the next profile."
        });
        sendResponse({ ok: true, state: next });
        runTick();
        return;
      }
      case "SAVE_INTERVALS": {
        const minPauseSec = Math.max(2, Math.trunc(Number(message.minPauseSec)));
        const maxPauseSec = Math.max(2, Math.trunc(Number(message.maxPauseSec)));
        if (Number.isNaN(minPauseSec) || Number.isNaN(maxPauseSec) || minPauseSec > maxPauseSec) {
          sendResponse({ ok: false, error: "Min must be ≤ Max" });
          return;
        }
        const next = await setState({ minPauseSec, maxPauseSec });
        sendResponse({ ok: true, state: next });
        return;
      }
      case "DISCONNECT": {
        clearScheduledTick();
        const current = await getState();
        if (current.connected && current.serverUrl && current.workerToken) {
          const controller = new AbortController();
          const timer = setTimeout(() => controller.abort(), 4000);
          try {
            await fetch(`${current.serverUrl}/worker/disconnect`, {
              method: "POST",
              headers: {
                Authorization: `Bearer ${current.workerToken}`
              },
              signal: controller.signal
            });
          } catch {
            // Proceed with local disconnect even if the server is unreachable.
          } finally {
            clearTimeout(timer);
          }
        }
        const next = await setState({
          ...DEFAULT_STATE
        });
        sendResponse({ ok: true, state: next });
        return;
      }
      default:
        sendResponse({ ok: false, error: "Unknown command" });
    }
  })().catch(() => {
    sendResponse({ ok: false, error: "Something went wrong. Please try again." });
  });
  return true;
});
