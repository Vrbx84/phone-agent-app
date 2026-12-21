# PhoneAgent — Standalone Android AI Phone Automation App

![Platform](https://img.shields.io/badge/Android-API%2026--35%20%7C%20arm64--v8a-3DDC84)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.21-7F52FF)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4)
![License](https://img.shields.io/badge/License-MIT-blue)

A **standalone, no-root, no-PC, no-ADB** Android AI phone automation app inspired by **OpenAI Skydive** and top open-source agents (`Operit`, `OpenDroid`, `Joyride`, `OpenPhoneUse`).

Plug in **any AI model or API** (OpenAI, Google Gemini, Anthropic Claude, OpenRouter, Groq, DeepSeek, Mistral, Together AI, or any future OpenAI-compatible endpoint) with AES-256-GCM encrypted Keystore storage, auto-failover, and dynamic `/models` discovery.

---

## Flagship Features

- **Skydive Liquid-Glass Orb UI (`SkydiveOrb`)**
  - Pure vector-drawn animated orb reacting live to microphone RMS levels, thinking spin, and speaking ripples.
  - Cosmic obsidian backdrop, frosted glass cards, floating bottom dock pill, and magnetic edge-snapping overlay bubble.
- **Dual Free Voice Modes (Zero Extra API Cost)**
  - **Tap-to-Talk:** Single-tap orb or floating bubble mic button (battery-friendly).
  - **Live Mode:** Continuous hands-free listening loop with automatic echo suppression while TTS speaks.
  - **Hindi / Hinglish / English Commands:** `"stop"` / `"ruko"` to halt, `"pause"` / `"resume"`, `"allow"` / `"हाँ"` or `"deny"` / `"नहीं"` for safety approvals, or speak mid-task **Steer** instructions.
  - **Speak Replies (TTS):** Reads summaries, Show Mode guides, questions, and safety prompts aloud.
- **Faster & Smarter Agent Engine**
  - **Multi-Action Batching (`actions: [...]`):** Chains up to 3–4 consecutive actions in one LLM call for Skydive-class responsiveness.
  - **Direct Node Actions + Gesture Fallback:** Uses `ACTION_CLICK`, `ACTION_SET_TEXT`, and `ACTION_IME_ENTER` first, falling back to `dispatchGesture()` for custom views.
  - **Adaptive Vision (`Off` / `Auto` / `On`):** In `Auto`, captures Set-of-Mark screenshots only when needed (unlabeled icons, stuck loop, or step 1) and auto-hides PhoneAgent's own bubble during capture.
  - **Smart Auto-Failover:** Automatically retries with your backup API profile if the primary model fails or hits `429`.
  - **`ask_user` Collaboration:** Asks you with option chips (touch or voice) instead of guessing when something is ambiguous.
- **Default English UI + Multilingual Conversations:** Crisp English interface by default; speaks and replies automatically in the user's language (English, Hindi, or Hinglish).
- **Zero-Friction One-Time Approvals:** Floating **Deny / Always / Allow** overlay card pops up right over the active app (no backing out!), whole-word matching eliminates false positives, and optional Trust Mode remembers approved apps & categories.
- **Zero-Token Saved Routines & History**
  - Record successful `Do Mode` runs, save as a **Routine**, and replay instantly with **zero LLM tokens** (auto self-heals via AI if a screen changes!).
- **Do Mode vs Show Mode**
  - **Do Mode:** Executes actions and native Android Intents (`open_app`, `open_wifi_settings`, `set_alarm`, `set_timer`, `dial_number`, `share_text`, `copy_text`).
  - **Show Mode:** Visual tutor — never clicks anything; highlights the target with an animated green pulsing ring.

---

## Permissions & Restrictions (Full Transparency)

### Permissions Requested

| Permission | Why It Is Needed | Optional? |
|---|---|---|
| `BIND_ACCESSIBILITY_SERVICE` | Reads visible screen layout (`AccessibilityNodeInfo`) and performs taps/swipes/typing in Do Mode or highlights in Show Mode. | Required for automation |
| `SYSTEM_ALERT_WINDOW` | Displays the floating control pill, magnetic red `STOP` kill-switch, mic trigger, and visual tap/Show ring over other apps. | Required for floating UI |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` | Keeps the user-initiated automation loop alive while switching between apps. | Required while active |
| `RECORD_AUDIO` + `FOREGROUND_SERVICE_MICROPHONE` | Powers free built-in Android `SpeechRecognizer` for Tap-to-Talk & Live voice modes. | **Optional** (app works with text if denied) |
| `POST_NOTIFICATIONS` | Shows live foreground status notification on Android 13+. | Optional |
| `INTERNET` + `ACCESS_NETWORK_STATE` | Connects directly to the HTTPS AI model API endpoint you configure. | Required for AI planning |

### Permissions Explicitly NOT Requested
- **NO** `REQUEST_INSTALL_PACKAGES` (avoids Play Protect dropper flags)
- **NO** `READ_SMS` or `SEND_SMS`
- **NO** `READ_CONTACTS`
- **NO** `CALL_PHONE` (uses `ACTION_DIAL` intent so you always press call yourself)
- **NO** `ACCESS_BACKGROUND_LOCATION`

### Built-In Safety & Android OS Restrictions
1. **Android 13+ Sideload Restricted Settings:** For sideloaded APKs, Android greys out Accessibility until you open **App Info → ⋮ (top right) → Allow restricted settings**, then enable **PhoneAgent Automation Control**.
2. **Android 14+ Microphone FGS Rule:** Live mic over other apps requires granting `RECORD_AUDIO` while the app is open; if denied, the floating bubble gracefully runs in non-mic mode without crashing.
3. **Banking / UPI / Password Blocklist (`TargetAppGuard`):** Automation automatically pauses on Google Pay, PhonePe, Paytm, BHIM, major banks, password managers, and 2FA apps (customizable in **Control → Safety**).
4. **On-Device Password Masking:** Any password input field (`isPassword == true`) is masked locally as `[HIDDEN_PASSWORD]` before reaching any LLM.
5. **Mandatory Approval Gate (`ConfirmPolicyGate`):** High-risk actions (payments, deletes, external sends, calls, security/OTP keywords in English & Hindi) ALWAYS pause for explicit touch or voice **Allow / Deny**.
6. **HTTPS Only & Keystore Encryption:** `usesCleartextTraffic="false"`, `allowBackup="false"`, and all API keys are encrypted with **Android Keystore `AES/GCM/NoPadding` (256-bit)**.
7. **Screen Capture API Level:** Set-of-Mark screenshots require **Android 11 (API 30+)**. Android 8–10 still works using the Accessibility text tree.
8. **Secure / `FLAG_SECURE` Screens:** Banking apps and DRM-protected screens block Android `takeScreenshot()` by OS policy; PhoneAgent respects this and never bypasses it.

---

## System Requirements

| Requirement | Minimum |
|---|---|
| Android Version | Android 8.0 (API 26); API 30+ for Vision Set-of-Mark screenshots |
| Architecture | `arm64-v8a` |
| Root / ADB / PC | **Not required** |

---

## Building from Source

```bash
./gradlew assembleDebug
```

Release builds run automatically on GitHub Actions via `.github/workflows/build.yml` using `RELEASE_KEYSTORE_B64` secrets (zero `.keystore` files committed).

## License

MIT — see [LICENSE](LICENSE).
