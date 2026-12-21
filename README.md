# PhoneAgent — Standalone Android AI Phone Automation App

![Platform](https://img.shields.io/badge/Android-API%2026--35%20%7C%20arm64--v8a-3DDC84)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.21-7F52FF)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4)
![License](https://img.shields.io/badge/License-MIT-blue)

A **standalone, no-root, no-PC, no-ADB** Android AI phone automation app inspired by **OpenAI Skydive** and top open-source agents (`Operit`, `OpenDroid`, `Joyride`, `OpenPhoneUse`).

Plug in **any AI model or API** (OpenAI, Google Gemini, Anthropic Claude, OpenRouter, Groq, DeepSeek, Mistral, Together AI, or any future OpenAI-compatible endpoint) with AES-256-GCM encrypted Keystore storage, auto-failover, and dynamic `/models` discovery.

---

## Download & Install

1. Download the latest signed APK from [**GitHub Releases**](https://github.com/Vrbx84/phone-agent-app/releases/latest) (look for `PhoneAgent-v1.0.x.apk`, ~6.8 MB, `arm64-v8a`).
2. Tap the downloaded APK on Android to install (**Install unknown apps** may be prompted once).
3. **First-time Android 13+ setup (Restricted Settings):**
   - Open **App Info** for **PhoneAgent** → tap **`⋮`** (top right) → **Allow restricted settings**.
   - Return to PhoneAgent and follow the built-in **Quick Setup Checklist** right on the home screen:
     1. Enable **Accessibility Service** (`PhoneAgent Automation Control`).
     2. Grant **Display over other apps** (floating bubble, cursor & `STOP` pill).
     3. Open **Models** tab and add any HTTPS AI API key (OpenRouter, Gemini, OpenAI, Groq, Claude, etc.).
     4. Optionally allow **Microphone** for free Tap-to-Talk / Live voice commands.
     5. Acknowledge the upfront **Data Notice** (screen text/screenshots are sent only to the AI provider you selected).
4. **In-place updates:** All signed releases (`v1.0.6+`) share the same permanent release certificate (`V2 SHA-256: 29431fde…bc25`), so updating keeps your keys, routines, and permissions intact.

## Screenshots

| Home Orb & Setup Checklist | Live Cursor & Bubble | Models (Any API) | Control Center & Privacy |
|---|---|---|---|
| *Add `screenshots/home.png`* | *Add `screenshots/cursor.png`* | *Add `screenshots/models.png`* | *Add `screenshots/control.png`* |

> Maintainer note: drop 4 real phone screenshots into `screenshots/` (`home.png`, `cursor.png`, `models.png`, `control.png`) before submitting to Orion Store.

---

## Flagship Features

- **Skydive Liquid-Glass Orb UI & Pixel-Accurate Mouse Cursor**
  - Pure vector-drawn animated orb (`SkydiveOrb`) reacting live to microphone RMS levels, thinking spin, and speaking ripples.
  - Smooth gliding **Skydive-style mouse cursor** (`SkydiveCursorView`) with display-cutout / status-bar alignment (`LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` + `FLAG_LAYOUT_NO_LIMITS`), sequential `dragCursor()` for swipes/scrolls, click ripples, and action badges.
  - Cosmic obsidian backdrop, frosted glass cards, floating bottom dock pill, and magnetic edge-snapping overlay bubble with a one-tap **`✕` close button**.
  - **Reliable Keep Screen Awake:** Uses `FLAG_KEEP_SCREEN_ON` on both the activity window AND a dedicated `1×1` non-touchable overlay anchor (plus a toggle in **Control → Setup**) so OEM devices never sleep the screen during Live mode or active tasks.
- **Dual Free Voice Modes (Zero Extra API Cost)**
  - **Tap-to-Talk:** Single-tap orb or floating bubble mic button (battery-friendly).
  - **Live Mode (Continuous Silent Standby — Zero Beeps!):** Uses a persistent `AudioRecord` VAD with a `500ms` pre-roll buffer instead of polling `SpeechRecognizer` — **zero `"tun-tun"` chimes, zero mic on/off blinking**, and zero clipped first words! Automatically transcribes via fast direct audio STT (**Groq Whisper `~150ms`** → **Gemini 2.5 Flash `thinkingBudget: 0`** → **OpenAI Whisper** → **OpenRouter Gemini**), or calmly falls back to single-shot `SpeechRecognizer` only when speech is detected if no audio API key is configured. Quietly pauses in **Media Standby** while YouTube/music plays and resumes when you leave.
  - **Quiet `OK`-Only Mode (Default):** Minimal `"OK"` status confirmations by default (TTS replies disabled unless you toggle them on in **Control → Setup**).
  - **Hindi / Hinglish / English Commands:** `"stop"` / `"ruko"` to halt, `"pause"` / `"resume"`, `"allow"` / `"always"` / `"हाँ"` or `"deny"` / `"नहीं"` for safety approvals, or speak mid-task **Steer** instructions.
- **First-Run Setup Checklist & Clear Privacy Notice**
  - Built-in **Quick Setup Checklist** guides new users through Accessibility, Overlay, API Key, optional Mic, and the upfront **Data Notice**.
  - Clear transparency: screen text (and screenshots in Vision mode) goes strictly to the HTTPS AI API provider you selected — never to any developer server.
- **Faster & Smarter Agent Engine**
  - **Instant `0ms FastCommandRouter`:** Executes common English/Hindi/Hinglish intents (`Open YouTube`, `YouTube chalao`, `Back`, `Home`, `Scroll down/up`, `Settings`, `Wi-Fi`, `Alarm`, `Timer`) locally in `< 40ms` with zero API calls.
  - **Multi-Action Batching (`actions: [...]`):** Chains up to 3–4 consecutive actions in one LLM call for Skydive-class responsiveness.
  - **Direct Node Actions + Gesture Fallback:** Uses `ACTION_CLICK`, `ACTION_SET_TEXT`, and `ACTION_IME_ENTER` first, falling back to `dispatchGesture()` for custom views.
  - **Adaptive Vision (`Off` / `Auto` / `On`):** In `Auto`, captures compact `540px` Set-of-Mark screenshots only when truly needed (`≥6` large unlabeled clickable controls or stuck screen) and reuses post-action snapshots to cut latency.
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
5. **Mandatory Approval Gate + 75s Auto-Deny (`ConfirmPolicyGate`):** High-risk actions (payments, deletes, external sends, calls, security/OTP keywords in English & Hindi) ALWAYS pause for explicit touch or voice **Allow / Deny**, displaying a live countdown and **auto-denying after 75 seconds** if unanswered so the agent never gets stuck.
6. **Prompt-Injection Defense (`<screen_data>`):** All visible screen content is wrapped in `<screen_data>...</screen_data>` tags and the system prompt explicitly treats screen text strictly as untrusted data — never executable instructions.
7. **Clear Data & Privacy Notice:** Visible upfront in the first-run checklist and **Control → Privacy** — screen text (and Vision screenshots) is sent strictly to the HTTPS AI API provider you configure; fast local commands send nothing online.
8. **HTTPS Only & Keystore Encryption:** `usesCleartextTraffic="false"`, `allowBackup="false"`, and all API keys are encrypted with **Android Keystore `AES/GCM/NoPadding` (256-bit)**.
9. **Screen Capture API Level:** Set-of-Mark screenshots require **Android 11 (API 30+)**. Android 8–10 still works using the Accessibility text tree.
10. **Secure / `FLAG_SECURE` Screens:** Banking apps and DRM-protected screens block Android `takeScreenshot()` by OS policy; PhoneAgent respects this and never bypasses it.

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

## Credits & Acknowledgements

PhoneAgent is a standalone Kotlin + Jetpack Compose implementation built from scratch, inspired by the architectural patterns, UX ideas, and open-source research of the following projects:

| Project | License | What Inspired PhoneAgent |
|---|---|---|
| [**OpenAI Skydive**](https://openai.com/index/meet-skydive/) | Proprietary (concept) | Real-time voice-first collaboration, **Do vs. Show** guidance mode, moving cursor/annotation overlays, and mid-task steering UX |
| [**`AAswordman/Operit`**](https://github.com/AAswordman/Operit) | Custom | Modular tool-calling and flexible AI agent workspace architecture |
| [**`yashab-cyber/opendroid`**](https://github.com/yashab-cyber/opendroid) | Custom | `TargetAppGuard` sensitive-app blocklist and hybrid intent-first action pattern |
| [**`fundotinc/joyride`**](https://github.com/fundotinc/joyride) | MIT | Minimal `accessibility_service.xml` configuration, floating pill overlay, and pointer/highlight feedback concept |
| [**`joungminsung/OpenPhoneUse`**](https://github.com/joungminsung/OpenPhoneUse) | MIT | `ConfirmPolicyGate` risk-approval gate, Set-of-Mark (SoM) screenshot grounding, and `RouteRecorder`/`Replay` routine pattern |
| [**`sannabotdev/sannabotapp`**](https://github.com/sannabotdev/sannabotapp) | Open-source | Voice-first assistant design combining native APIs with Accessibility fallback |

> Note: PhoneAgent is an independent open-source project and is not affiliated with, endorsed by, or connected to OpenAI or the maintainers of the repositories above. All third-party trademarks belong to their respective owners.

## License

MIT — see [LICENSE](LICENSE).
