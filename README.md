# Vihu

**Talk, it taps.** An open-source voice + screen agent for Android (MIT License), inspired by Freefall. Speak into a floating mic button, and Vihu reads the active screen via Android Accessibility APIs, plans the next action using **Gemini** or **OpenRouter**, checks safety guardrails, and performs taps, typing, scrolling, or app launches automatically.

> **Status:** Early MVP (`v0.1.0-mvp`). Starts in **Dry-run mode** by default so you can preview what Vihu *would* tap before letting it act for real.

## Features
- **Works with Gemini & OpenRouter:** Bring your own API key (defaults to Gemini).
- **Floating mic bubble:** Works on top of any app using Android `SpeechRecognizer`.
- **On-screen actions:** Reads UI elements and executes `tap`, `type`, `scroll`, `back`, `home`, and `open_app`.
- **Safety guard:** Pauses before sensitive actions (payments, UPI, deletes, uninstalls, sends).
- **Cloud APK builds:** Built automatically via GitHub Actions — no laptop required.

## Download APK
1. Open the **Actions** tab in this repository.
2. Tap the latest green **Build Android APK** run.
3. Under **Artifacts**, download **`vihu-debug-apk`** (`app-debug.apk`) and install it on your Android phone.

## How to Use
1. Open **Vihu**.
2. Grant **Accessibility Service**, **Draw Over Apps**, and **Microphone** permissions.
3. Select **Gemini** or **OpenRouter**, paste your API key, and tap **Save Settings**.
4. Keep **Dry-run mode** ON for your first test, then tap **Start Floating Mic**.
5. Switch to any app, tap the orange 🎙 button, and speak a command (e.g., *"Open YouTube"* or *"Scroll down"*).

## License & Credit
MIT License. Adapted conceptually from the open-source **Freefall** project (`Copyright (c) 2026 Freefall contributors`). See `LICENSE` for full terms.
