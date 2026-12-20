# AlumX Worker Extension

Minimal Chrome & Zen/Firefox (Manifest V3) browser extension that connects a student's logged-in browser to your AlumX backend.

## Install

- **Chrome / Edge / Brave:** Open `chrome://extensions`, enable **Developer mode**, click **Load unpacked**, and select this `extension` folder.
- **Zen / Firefox:** Open `about:debugging#/runtime/this-firefox`, click **Load Temporary Add-on...**, and select `manifest.json` inside this folder.

## Setup

1. In AlumX Admin -> **Workers**, generate a one-time invite code.
2. Click the AlumX extension icon, enter your **Server URL** and **Invite Code**, and click **Connect**.
3. Use **Pause / Resume** from the main popup, and adjust **Min / Max pause (sec)** inside the gear **Settings** screen (saved locally).
