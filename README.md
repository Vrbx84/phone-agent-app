# PhoneAgent — Standalone Android AI Phone Automation App

![Platform](https://img.shields.io/badge/Android-API%2026--35%20%7C%20arm64--v8a-3DDC84)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.21-7F52FF)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4)
![License](https://img.shields.io/badge/License-MIT-blue)

A **standalone, no-root, no-PC, no-ADB** Android AI phone automation app inspired by **OpenAI Skydive** and top open-source agents (`Operit`, `OpenDroid`, `Joyride`, `OpenPhoneUse`).

Plug in **any AI model or API** (OpenAI, Google Gemini, Anthropic Claude, OpenRouter, Groq, DeepSeek, Mistral, Together AI, or any future OpenAI-compatible endpoint) with encrypted Keystore storage and dynamic `/models` discovery.

---

## Key Features

- **Dual Free Voice Modes (No Extra API Cost)**
  - **Tap-to-Talk:** Single-tap glowing orb or floating bubble mic button (battery-friendly).
  - **Live Mode:** Continuous hands-free listening loop with echo suppression while TTS speaks.
  - **Voice Controls (Hindi / Hinglish / English):** Say `"stop"`/`"ruko"`, `"allow"`/`"हाँ"` or `"deny"`/`"नहीं"` for safety gates, or speak mid-task **Steer** instructions.
  - **Speak Replies (TTS):** Reads completion summaries, Show Mode guides, and safety alerts aloud.
- **Skydive-Style Liquid-Glass UI & Do/Show Modes**
  - Animated cosmic **SkydiveOrb** reacting live to microphone RMS levels, thinking spin, and speaking ripples.
  - Frosted glass cards & floating bottom dock pill.
  - **Do Mode:** Executes taps, typing, scrolling, and fast Android Intents (`open_app`, `set_alarm`, `open_settings`, `open_url`) with live tap-ring feedback.
  - **Show Mode:** Visual tutor mode — never clicks anything! Highlights the exact target element on screen with a green glowing ring + label.
- **Universal Any-Model API System**
  - Native protocols: **OpenAI-Compatible**, **Google Gemini Native**, and **Anthropic Claude Native**.
  - 1-tap presets + custom `Base URL`, `Model ID`, `Auth Header`, `Auth Prefix`, and extra JSON headers.
  - **Load Models** button fetches live model lists directly from the provider API.
  - **Test** button verifies connectivity and shows latency in ms.
- **Event-Driven Speed & Mid-Task Steering**
  - Uses `onAccessibilityEvent` settle detection instead of sluggish fixed sleeps.
  - Queue live **Steer** instructions mid-task without canceling the run.
- **Safety-First Architecture**
  - **TargetAppGuard:** Automatically pauses if banking, UPI (`GPay`, `PhonePe`, `Paytm`, `BHIM`, etc.), password manager, or authenticator apps open.
  - **ConfirmPolicyGate:** Mandatory **Allow / Deny** approval card before payments, deletes, external sends, or security/OTP actions (English + Hindi keyword guards).
  - **Floating Red STOP Pill:** Draggable overlay with an instant kill-switch.

---

## System Requirements

| Requirement | Minimum |
|---|---|
| Android Version | Android 8.0 (API 26); API 30+ for `takeScreenshot()` Set-of-Mark Vision |
| Architecture | `arm64-v8a` |
| Root / ADB / PC | **Not required** |

---

## Security & Privacy

- API keys encrypted with **Android Keystore `AES/GCM/NoPadding` (256-bit)**.
- `android:allowBackup="false"` and `android:usesCleartextTraffic="false"` (HTTPS enforced).
- Minimal permissions only (`INTERNET`, `ACCESS_NETWORK_STATE`, `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `BIND_ACCESSIBILITY_SERVICE`).
- **No** `REQUEST_INSTALL_PACKAGES`, **no** `READ_SMS`, **no** `READ_CONTACTS`.

---

## Android 13+ Sideload Tip

If Accessibility is greyed out after installing an APK:
**App Info → ⋮ (top right) → Allow restricted settings → enable PhoneAgent Automation Control.**

---

## Building from Source

```bash
./gradlew assembleDebug
```

Release builds run automatically on GitHub Actions via `.github/workflows/build.yml` using `RELEASE_KEYSTORE_B64` secrets (zero `.keystore` files committed).

## License

MIT — see [LICENSE](LICENSE).
