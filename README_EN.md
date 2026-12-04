<h1 align="center">EtaExpressive</h1>

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="EtaExpressive" width="112">
</p>

<p align="center">
  <a href="README.md">简体中文</a> · <b>English</b>
</p>

<p align="center">
  <a href="https://github.com/alone06101/EtaExpressive/releases"><img src="https://img.shields.io/github/downloads/alone06101/EtaExpressive/total?logo=github&label=Downloads&color=1677FF" alt="Downloads"></a>
  <a href="https://github.com/alone06101/EtaExpressive/stargazers"><img src="https://img.shields.io/github/stars/alone06101/EtaExpressive?logo=github&label=Stars&color=1677FF" alt="Stars"></a>
  <img src="https://img.shields.io/badge/minSdk-34-3DDC84?logo=android&logoColor=white" alt="minSdk 34">
  <img src="https://img.shields.io/badge/Kotlin-2.4.20-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.4.20">
  <img src="https://img.shields.io/badge/AGP-9.4.0-3DDC84?logo=android&logoColor=white" alt="AGP 9.4.0">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-1677FF" alt="GPL-3.0"></a>
</p>

> **This repository is a fork of [Sam-Fic/EtaExpressive](https://github.com/Sam-Fic/EtaExpressive)**, which derives from [Mangi-11/Eta](https://github.com/Mangi-11/Eta). It follows upstream and adds:
>
> 1. **Upstream sync**: merged all 53 commits of v5.7.6 (security hardening, selected-text translation, on-device OCR, RaTeX math), resolving 14 files / 28 conflict hunks — upstream implementation wins, while this fork keeps its tool profiles, pagination, self-review and icon system. Notes live in [the sync log](docs/upstream-sync-notes.md).
> 2. **Seven image-generation channels**: OpenAI-compatible, xAI Grok, Volcengine Seedream, SiliconFlow, Gemini AI Studio, Alibaba Qwen-Image and Vertex AI. A new generate_image tool lets the model draw on its own, and results render inline in chat.
> 3. **Local image gallery**: Settings → Extensions → Image gallery lists every generated image with full-screen preview; saving and sharing reuse the existing chat-image pipeline.
> 4. **Capability hand-off and prompt chain**: when the preferred model lacks a capability for the current turn, the turn is temporarily routed to another provider in a configurable order, then returns to the preferred one.
> 5. **HyperOS power-key de-duplication**: one long press triggers exactly one launch; Xiaomi's assistant re-writes are corrected back to the managed target.
> 6. **Math preprocessing fix**: a CRLF code fence that never closes no longer crashes the cursor (upstream 71a3e9cdd); inline and block LaTeX both render.
> 7. **Notification listener self-healing**: reading active notifications before the grant lands no longer kills the process.
> 8. **Design-system rule R9**: Compose pages under ui/screens must reference EtaDimens; R1–R8 cover color literals, icon sources and empty-state containers.
> 9. **CI and release rules for this fork**:
>    - Releases are produced by auto-release only when the pushed commit changes versionName; **versionName and README must land in the same commit**, otherwise preflight blocks the release commit. Use gh workflow run auto-release.yml --ref main to re-publish manually.
>    - pr-check runs lintDebug, 5878 unit tests, assembleDebug and the Room schema gate (~22 min); the signed-release pipeline also runs 856 python contracts plus tools/preflight.py.
>    - Run both gates locally first: python3 tools/preflight.py and unittest discover under app/src/test/python.
>    - On an 11 GB phone the Kotlin + Compose build can be killed by the OS (exit 137); judge performance only with a release APK on device.
>
> The full change list (**115 entries**, grouped by theme: prompt chain, sessions and backup, runtime tools, UI and interaction, build and quality) is in [fork changes](docs/fork-changes.md).
>
> Release tags look like v5.7.6-etaexp.NNN. Latest: **v5.7.6-etaexp.123**.

**EtaExpressive** is a system-level Android AI assistant and mobile device agent that steps outside the sandbox. Plug in a model of your choice: it calls Android APIs, reads the screen, taps the UI, runs a terminal, edits code, and searches notifications, calendar and photos. Questions and actions live in the same turn.

## Goals

Build an agent that actually lives inside the phone: your models, your data, system-level actions — not another chat box.

- **System-level entry**: set it as the default digital assistant and long-press the power key with screen context; on adapted ROMs it also routes Gemini and unlocks Circle to Search.
- **A real Agent Runtime**: Agent Loop, concurrent sub-agents, tool calling and reconnect recovery; cross-app tasks can run silently on a trusted virtual display and hand over at the confirmation page.
- **Doing, not suggesting**: GUI control, Android APIs, terminal and files, built-in browser — one runtime, JSON Schema validated, permissions re-checked before execution.
- **A mobile dev environment**: Android shell, Alpine / Debian Linux, touch PTY terminal and a bundled workspace.
- **BYOK and auditable**: no hosted backend; keys and configuration stay in your own backup; raw arguments of sensitive tools never enter persisted conversations.

## Download and install

Requires **Android 14 (API 34) or newer on ARM64 (arm64-v8a)**; the APK ships ARM64 native libraries only.

1. Download app-release.apk from [Releases](https://github.com/alone06101/EtaExpressive/releases/latest). The signing key differs from upstream: uninstall upstream builds first; fork builds upgrade each other normally.
2. Add a provider with your API key (or sign in with Codex / Grok) and pick a model. Tool calling is required; image understanding needs an image-capable model.
3. Grant the system and tool permissions you want, and enable autostart plus background lock in system settings.
4. Optional on Root / LSPosed devices: grant root, enable the module in LSPosed, select scopes and reboot.

## What you can just ask it to do

- **Power key with screen context** — long-press to ask about the current screen, or let it fill and submit a form in place.
- **Facts from the phone** — "Turn this week's notifications, calendar and bills into next week's plan, write it to my calendar and set an alarm for departure day."
- **Silent cross-app flows** — "Change my seat to a window in the flight app; don't disturb me while I watch video, hand over at the confirmation page."
- **Vibe coding on a phone** — "Clone this repo in Linux, run the tests, investigate the two failures and fix them."
- **Diagnose and collect evidence** — "The battery drains and notifications are silent; inspect system state, grab the recent logcat and give me a conclusion."
- **Turn material into output** — "Read the whiteboard photos in my gallery and turn them into meeting notes saved as a file."
- **Draw something** — "Generate an illustration from this description and save it to my gallery."

## Screenshots

| GUI Agent | Used as the system voice assistant |
| :-------: | :-----------: |
| ![EtaExpressive GUI Agent in action](docs/Screenshots/demo_gui_agent.gif) | ![Launching EtaExpressive from the XiaoBu assistant entry](docs/Screenshots/demo_tools.gif) |

## Core capabilities

### System assistant and personal ecosystem

- **Personal context**: notification history, app usage, location, SMS codes, calls and contacts, calendar, photos (OCR and visual search), recording summaries, health, clipboard and chat images; on ColorOS it plugs into XiaoBu Memory and the aggregated search service (DMP). Deep sources require root, some also require the matching ROM.
- **Native system operations**: read and write the calendar, manage alarms and timers, edit notes, and control brightness, volume, DND, torch, Wi-Fi, Bluetooth, hotspot, NFC and app freezing through Android APIs.
- **Assistant entry**: default digital assistant with power-key launch, Android 16+ Live Updates, and Circle to Search on adapted ROMs.
- **GUI and virtual display**: accessibility tree plus full-frame vision for cross-app operation, with in-place takeover on the main screen; with root or LSPosed, tasks run silently on a trusted virtual display with a live preview capsule.

### Execution tools

- **Android APIs**: alarms, media, volume, device state — without walking the UI.
- **GUI agent**: accessibility tree, control lookup and screenshots for taps, scrolling and typing, with a status overlay and instant takeover.
- **Built-in browser**: load pages, extract text, manipulate the DOM and capture screenshots; desktop or mobile mode, and you can take over the same session.
- **Terminal and files**: Android user / root shell, Alpine / Debian Linux, file IO and scripts, with persistent sessions, async commands and daemons.
- **Image generation**: seven channels, model-initiated generate_image, inline rendering, full-screen view, save to gallery and share, plus a local gallery of past generations.

### Context and extensions

- **Long-term memory**: a local MEMORY.md with a budgeted core in context and the rest read on demand.
- **Skills**: task methods, references and scripts loaded on demand; install from public GitHub repos or local ZIPs, without executing scripts or extra grants.
- **MCP**: Streamable HTTP remote tools with bearer tokens, enabled per tool; the agent can manage servers and tools itself.

### Agent Runtime

The runtime lives in the app; the chat screen and the system assistant share one Agent Loop. The model picks tools via tool calling, results return to context and drive the next step. Calls are validated against JSON Schema, permissions are re-checked before execution, and the hooked process only intercepts entries and returns results. See [Agent Runtime](docs/AGENT_RUNTIME.md).

### Models and BYOK

All AI features use your own API key. Providers cover OpenAI-compatible Chat Completions, the Responses API and Anthropic Messages, including SSE, tool calling, image input, video cover frames and reasoning content; base URL, headers and body are customizable, as are context length and reasoning effort.

- **Subscription login**: Codex (ChatGPT) and Grok subscriptions in addition to API keys.
- **Connection diagnostics**: "Test connection" uses unsaved settings; custom headers apply to both model lists and chat requests.
- **Capability hand-off (fork)**: vision, video, image output, video output, tool calling and context window can be delegated to another provider for one turn.
- **Image channels (fork)**: OpenAI-compatible / xAI Grok / Volcengine Seedream / SiliconFlow / Gemini AI Studio / Alibaba Qwen-Image / Vertex AI — examples in [image channels](docs/ai-image-channels.md).

## A terminal redesigned for mobile

The terminal is usable by the agent and by you. Sessions keep their own working directory and environment; a compact mode shows command input and output, and the PTY console supports TUI apps, shortcuts and ANSI rendering. Async commands and daemons expose logs and can be stopped.

- **Linux environments**: Alpine or Debian. PRoot on ordinary devices, chroot additionally on rooted ones; the two backends install independently and a simulated root inside PRoot grants no Android privileges.
- **Toolchain**: Python, Node.js, SSH, APK analysis and Kimi Code install on demand.
- **Files**: private workspace with import/export; authorized Android directories mount at /workspace/mounts/.

## System assistant entry and enhancements

- **Long-press power key**: launch the system assistant, Gemini or EtaExpressive — one launch per press.
- **EtaExpressive assistant**: a text panel with screen context and follow-up turns.
- **XiaoBu / Super XiaoAi routing**: keep the vendor entry, route the request to EtaExpressive with your own model.
- **Gemini unlock**: complete Gemini's assistant abilities, including Google App as a system app and lock-screen voice input.
- **Circle to Search**: long-press the gesture bar or two-finger press.
- **Live Updates**: task progress through Android 16+ Live Updates / fluid cloud.

Takeover and unlock require LSPosed plus ROM support; conditions are in [HyperOS system entry](docs/HYPEROS_SYSTEM_ENTRY.md).

## Permissions and device support

- **Ordinary devices (no root)**: full chat and models, GUI agent on the main screen, calendar / notifications / location / usage stats, memory / Skills / MCP, browser, plain terminal and PRoot Linux, file workspace, native assistant entry.
- **Rooted devices**: background virtual display, system toggles and first-party app operations, app management, deep personal data (SMS / calls / photo search / health / chat images), root shell and chroot.
- **LSPosed with an adapted ROM**: background virtual display, ColorOS / HyperOS power-key routing, XiaoBu Memory bridge, Circle to Search unlock.

System tools, sensitive reads, sensitive actions, terminal and files, web browsing and memory each have their own switch; the runtime re-checks permissions before execution and an accidental revoke never overwrites saved settings. Details in [device support](docs/ROOTLESS_SUPPORT.md).

- **Data flow**: prompts, images and tool results go to the model service you configured; a local runtime is not local inference; custom HTTP endpoints transmit keys and payloads in clear text.
- **On-device records**: raw arguments and results of sensitive tools and MCP are not persisted; notification history keeps 7 days up to 1000 entries after the grant; MCP tokens are encrypted.
- **Sessions and backup**: copy, edit, delete from a turn and regenerate replies; backups are ZIP files that include API keys — keep them safe.
- **Operating limits**: tasks can be stopped or taken over at any time; background work depends on Android and vendor process management, and system updates may need new hooks.

## Quick start

1. Install the APK, add a provider with an API key or subscription, and pick a model.
2. Grant the permissions you need, enable autostart and background lock.
3. Optional: install a distribution and developer tools in the Linux environment.
4. Optional on Root / LSPosed: enable the module, select scopes and reboot.

## Deep dive

- [Technical implementation](docs/TECHNICAL.md): device tools, data retrieval, browser, terminal and system integration.
- [Agent Runtime](docs/AGENT_RUNTIME.md): Agent Loop, providers, steering, transcript and recovery.
- [Device support and permission boundaries](docs/ROOTLESS_SUPPORT.md).
- [HyperOS system entry](docs/HYPEROS_SYSTEM_ENTRY.md): power key and Circle to Search conditions.
- [Terminal native components](docs/TERMINAL_NATIVE.md): PTY, PRoot and bundled sources.
- [Upstream sync log](docs/upstream-sync-notes.md): conflict decisions, post-merge checklist and playbook.
- [Image channels](docs/ai-image-channels.md), [Vertex access](docs/vertex-ai-via-openai-compat.md), [engineering failure modes](docs/engineering-failure-modes.md), [third-party notices](docs/THIRD_PARTY_NOTICES.md).

## References and acknowledgements

This project stands on a lot of open source work: upstream [Mangi-11/Eta](https://github.com/Mangi-11/Eta) and [Sam-Fic/EtaExpressive](https://github.com/Sam-Fic/EtaExpressive) provide the Agent Runtime, system entries and tool layer; the interface follows Material Design 3 Expressive; math is typeset with [RaTeX](https://github.com/erweixin/RaTeX) and KaTeX fonts; the browser is adapted from [OpenMinis](https://github.com/OpenMinis/OpenMinis); speech runs on [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx). The full list and licenses are in [third-party notices](docs/THIRD_PARTY_NOTICES.md).

## Community

Issues and pull requests are welcome. Run both local gates (preflight and python contracts) before submitting, and follow the conventions in [design rules](docs/RULES.md) and [engineering failure modes](docs/engineering-failure-modes.md).

## License

[GPL-3.0](LICENSE). Third-party components and models ship under their own licenses; see [third-party notices](docs/THIRD_PARTY_NOTICES.md).
