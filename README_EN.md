# EtaExpressive

<div align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="EtaExpressive" width="128" height="128">
</div>

**English** | [简体中文](README.md)

<p><a href="https://github.com/alone06101/EtaExpressive/releases"><img src="https://img.shields.io/github/downloads/alone06101/EtaExpressive/total?logo=github&label=Downloads&color=1677FF" alt="GitHub Releases downloads"></a> <a href="https://github.com/alone06101/EtaExpressive/stargazers"><img src="https://img.shields.io/github/stars/alone06101/EtaExpressive?logo=github&label=Stars&color=1677FF" alt="GitHub Stars"></a> <img src="https://img.shields.io/badge/minSdk-34-3DDC84?logo=android&logoColor=white" alt="minSdk 34"> <img src="https://img.shields.io/badge/Kotlin-2.4.20-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.4.20"> <img src="https://img.shields.io/badge/AGP-9.4.0-3DDC84?logo=android&logoColor=white" alt="AGP 9.4.0"> <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-1677FF" alt="GPL-3.0"></a></p>

**An Android system-level AI assistant and mobile agent that reaches beyond the sandbox.**

EtaExpressive is not just a chat box. Plug in the model of your choice and it can call Android APIs, read the screen and tap through apps, run a terminal and edit code, and search notifications, calendar and photos on the device — all inside one conversation.

This repository is built on [Mangi-11/Eta](https://github.com/Mangi-11/Eta) and inherits the M3E interface and experience work from [Sam-Fic/EtaExpressive](https://github.com/Sam-Fic/EtaExpressive). Upstream already provides the Agent Runtime, system entries and tool layer; this fork keeps iterating on the prompt chain, backup and restore, session import, runtime tools and build quality. See [What this fork changes](#what-this-fork-changes).

- **System-level entry points** — set it as the default digital assistant and long-press the power key for a screen-aware conversation; on supported ROMs it can also route Gemini and unlock Circle to Search.
- **Personal context** — notifications, SMS codes, calls, calendar, gallery (OCR and visual search), recording summaries, health, clipboard and chat images, plus Breeno Memory and ColorOS aggregated search on ColorOS.
- **A complete Agent Runtime** — Agent Loop, concurrent subagents, tool calling and run recovery; cross-app tasks can run silently on a trusted background virtual display and hand back to the main screen at checkout.
- **A development environment on the phone** — Android shell, Alpine / Debian Linux, a touch-friendly PTY console and a private file workspace: clone, build and test without a PC.

Runs on **ARM64 (arm64-v8a) devices with Android 14 or newer**; APKs ship ARM64 native libraries only. Any brand works and basic features need no Root. Root and LSPosed unlock the background virtual display, deeper personal data and system entry points.

[Download APK](https://github.com/alone06101/EtaExpressive/releases/latest) · [What you can ask](#what-you-can-just-ask-it-to-do) · [Core capabilities](#core-capabilities) · [Permissions](#permissions-and-device-support) · [Quick start](#quick-start) · [Fork changes](#what-this-fork-changes)

## What you can just ask it to do

- **Screen-aware help from the power key** — *long-press the power key and ask about the current screen, or let it fill in a form and submit it in place.*
- **Facts buried in the phone** — *"Turn this week's notifications, calendar and travel receipts into next week's plan, write it to the calendar and set an alarm for departure day."*
- **Silent cross-app flows** — *"Switch my seat to a window one in the flight app. I'm watching a video, don't disturb me — hand back at the confirmation page."*
- **Vibe coding on the phone** — *"Clone this repo in Linux, run the tests and fix the two that fail."*
- **Diagnosis and forensics** — *"My battery drains and notifications are silent lately. Check the system state, pull recent logcat and tell me why."*
- **Turn material into output** — *"Read the whiteboard photos in my gallery and save a meeting note as a file."*
- **An assistant with a personality** — *"Talk to me in this tone from now on, and read tomorrow's schedule."*

## Screenshots

| GUI Agent | Used as the system voice assistant |
| :-------: | :-----------: |
| ![EtaExpressive GUI Agent demo](docs/Screenshots/demo_gui_agent.gif) | ![Starting a task from the Breeno entry](docs/Screenshots/demo_tools.gif) |

More screens: chat, device tools and settings

| Chat home | Calling subagents | Native system API calls |
| :---: | :---: | :---: |
| ![Chat home](docs/Screenshots/chat_home.jpg) | ![Calling subagents](docs/Screenshots/call_subagents.jpg) | ![Native system API calls](docs/Screenshots/chat_device_direct.jpg) |
| Decision model | Custom tools | Skills |
| :---: | :---: | :---: |
| ![Decision model](docs/Screenshots/decision_model.jpg) | ![Custom tools](docs/Screenshots/tools.jpg) | ![Skills](docs/Screenshots/skills.jpg) |

## Core capabilities

### System assistant and personal ecosystem

- **Full personal context**: on-demand access to notification history, app usage, location, SMS codes, calls and contacts, calendar, gallery (OCR and visual search), recording summaries, health summaries, clipboard and chat images. On ColorOS it also connects **Breeno Memory** and the **aggregated search service (DMP)**, exposing flash notes, saved article and video summaries, memos, memory collections, bills, trips, deliveries and saved places to the model. Deep sources need Root and, for some, matching ROM and app support.
- **Native system and first-party operations**: read and write the calendar, manage alarms and timers, edit notes, and control brightness, volume, Do Not Disturb, flashlight, Wi-Fi, Bluetooth, hotspot, NFC and app freezing through Android and first-party APIs instead of tapping through UI.
- **Native digital assistant and system entry points**: set EtaExpressive as the default digital assistant to long-press the power key with screen context; Android 16+ Live Updates (Fluid Cloud) are supported; on adapted ROMs the power key can route to EtaExpressive or Gemini, and Circle to Search can be unlocked (long-press the gesture bar or two-finger press).
- **GUI agent and background virtual display**: accessibility trees plus raw screenshots drive cross-app actions, with in-place takeover on the main screen. With Root or LSPosed, cross-app tasks default to a trusted background virtual display, with a live thumbnail capsule and takeover at any time.

### Execution tools

- **System API calls**: alarms, media control, volume and device state through Android APIs and intents, with no step-by-step UI automation.
- **GUI agent**: accessibility tree, widget targeting and on-demand screenshots for taps, scrolling and typing; an overlay shows progress and supports stop or takeover.
- **Built-in browser**: load pages in WebView, extract readable text, manipulate the DOM and take screenshots, in desktop or mobile mode; you can take over the same browser session manually.
- **Terminal and files**: Android user and root shell, Alpine / Debian Linux, file reads and writes, script execution, persistent sessions, async commands and daemons.

Tools compose: read the web, then shape the result with a script; or find an order clue in notifications and confirm its state in the app.

### Context and extensions

- **Long-term memory**: a local `MEMORY.md` holds cross-conversation background; the core is budgeted into context and the rest is read on demand, with edit, clear and disable controls.
- **Skills**: load task methods, references and scripts on demand, installable from public GitHub repositories or local ZIPs without executing scripts or granting extra permissions. The agent can also install a Skill from a local directory with `skills_install_local`.
- **MCP**: Streamable HTTP remote tools with Bearer Token support, enabled per tool; the agent can add, edit, remove and refresh servers and tools through `eta_configure_mcp`, effective next turn.

### Agent Runtime

The runtime lives inside the app; chat and system-assistant requests share one Agent Loop. The model picks tools through Tool Calling, results return to context and drive the next step. Calls are validated against JSON Schema and permissions are re-checked before execution; the hook process only intercepts entries and returns results.

The runtime also manages streaming events, steering, cancellation and an incremental transcript. Follow-up instructions enter the next turn after the current one ends; sessions and results are archived locally and recovery resumes records without replaying actions. See [Agent Runtime](docs/AGENT_RUNTIME.md).

### Models and BYOK

AI features use your own **API key**. The provider layer supports OpenAI-compatible Chat Completions, the Responses API and Anthropic Messages, covering SSE, tool calling, image input, video cover frames and reasoning content. Service URLs, headers and bodies are configurable, as are context length and thinking levels. Vision support is inferred from the model ID and can be overridden; text models never receive images by default. There is no hosted service — keys and settings stay in your own backups.

- **Subscription sign-in**: besides API keys, Codex (ChatGPT) and Grok subscriptions are supported.
- **Connection diagnostics**: "Test connection" uses unsaved settings. Custom headers are collapsed by default and apply to both model listing and chat requests once saved. Connections to the official OpenCode endpoint automatically carry a stable `x-opencode-session`; the default client identifier stays `Eta`.
- **Capability assist (this fork)**: when the preferred model lacks a capability, the turn is temporarily handed to another provider in a configurable order and returns to the preferred model afterwards. Six dimensions are covered: vision input, video input, image output, video output, tool calling and context window.
- **Prompt chain (this fork)**: the provider system prompt, assistant persona and built-in default merge into a single base, `AssistantPrompt.runtimeBase`, with a "follow provider" switch; when the provider field is empty, behaviour matches upstream.

## A terminal redesigned for mobile

The terminal is callable by the agent and usable by you. Sessions keep their own working directory and environment; a compact mode shows command input and output, and the PTY console renders TUIs, shortcuts and ANSI. Async commands and daemons expose logs and can be stopped.

- **Linux environments**: Alpine or Debian. Regular devices use PRoot; Root devices can also use chroot. The two backends install independently and never migrate data; simulated root inside PRoot grants no Android privileges.
- **Developer tooling**: Python, Node.js, SSH, APK analysis and Kimi Code can be installed on demand.
- **File management**: the private workspace supports import and export; authorized Android directories can be shared into Linux at `/workspace/mounts/`, and Linux files are browsable in the app.

For longer programming sessions, **Kimi Web** from [Kimi Code](https://github.com/MoonshotAI/kimi-code) offers a mobile-friendly web UI to keep chatting, review diffs and read results. After installing Linux, Node.js and Kimi Code, launch it from the home screen or run `kimi` in the terminal.

## System assistant entry and system enhancements

- **Long-press the power key**: choose the system default assistant, Gemini or EtaExpressive.
- **EtaExpressive system assistant**: a text conversation panel opened from the power key, with screen context and follow-ups.
- **Breeno and Super XiaoAi takeover**: keep the vendor entry point and route requests to EtaExpressive with your own model.
- **Gemini unlock**: completes Gemini assistant support, including making Google the system app, voice input on the lock and wake screens, and hotword wake compensation while the screen is off.
- **Circle to Search**: triggered by long-pressing the gesture bar or a two-finger press.
- **Live Updates**: task progress on Android 16+ Live Updates / Fluid Cloud.

Takeover and unlocking need LSPosed and matching system support; requirements and verification boundaries are in [HyperOS system entry](docs/HYPEROS_SYSTEM_ENTRY.md) and [Technical details](docs/TECHNICAL.md).

## Permissions and device support

- **Regular devices (no Root)**: full chat and models, main-screen GUI agent, calendar / notifications / location / app usage, memory / Skills / MCP, browser, plain terminal with PRoot Linux, file workspace and the native assistant entry.
- **Root devices**: background virtual display, system switches and first-party operations (alarms, notes), app management, deep personal data (SMS / calls / gallery search / health / chat images), root shell and chroot.
- **LSPosed with an adapted ROM**: background virtual display, ColorOS / HyperOS power-key routing, direct Breeno Memory queries and Circle to Search.

System tools, sensitive reads, sensitive writes, terminal and files, web browsing and memory each have their own switch. The runtime re-checks permissions before every execution; revoking access or disconnecting does not overwrite saved settings. Full conditions are in [Device support and permission boundaries](docs/ROOTLESS_SUPPORT.md).

- **Where data goes**: the conversation, images and tool results a task needs are sent to the configured model service; a local runtime is not local inference. Custom HTTP endpoints transmit the API key and request body in clear text.
- **Local records**: raw arguments and results of sensitive tools and MCP are not persisted into conversations, while model replies are saved. Notification history keeps 7 days and up to 1000 entries after authorization; MCP tokens are stored encrypted.
- **Sessions and backups**: messages can be copied, edited, deleted from a given turn and regenerated. Backups are ZIP archives covering conversations, assistants, skills, MCP, settings, chat attachments and optionally the full Linux environment; they contain API keys, so keep them safe.
- **Run boundaries**: tasks can be stopped or taken over at any time. Background execution depends on Android and vendor process management; after a force stop or reboot, runs must be started again. System and app updates may require hook re-adaptation.

## What this fork changes

## References and Acknowledgements
- [Eta](https://github.com/Mangi-11/Eta): The upstream project this project is based on.
- [y2485871697/Eta](https://github.com/y2485871697/Eta): Reference repository; many practical features come from this branch.
- [Number444/Eta](https://github.com/Number444/Eta): Reference branch, source of Xiaomi Super Island implementation: official protocol for focus notification param_v2, dual-channel island expansion mechanism (expands only on first post, auto-dismisses in 8 seconds), and full-link on-device measurement documentation.
- [liyunkkk/Eta](https://github.com/liyunkkk/Eta): Reference branch, source of Dynamic Island thought stream implementation: streaming preview of thinking/output, semantic tool labeling, and notification card breathing chronometer.
- [NatumRagnag/Eta](https://github.com/NatumRagnag/Eta): Reference branch, source of Xiaomi host bridging implementation: HyperOS 4 UIAgent tool bridge, internal ToolsBridge, and vision / external Agent services.
- [yooma1/Eta666](https://github.com/yooma1/Eta666): Reference branch, source of Mijia direct-control support: the Mijia cloud client (OAuth2 login / device sync / property read-write / actions), MIoT spec parsing, and Chinese voice matching were ported as-is, with the `mijia_control` tool catalog adopted unchanged; the settings UI was rewritten in this repo's M3 segmented-list style.
- [badnng/Hyper-pick-up-code](https://github.com/badnng/Hyper-pick-up-code): Implementation reference for pickup-code recognition. The core recognition and rule-engine logic is ported from this project (AGPL-3.0-only); attribution and licensing notes are in the [third-party notices](docs/THIRD_PARTY_NOTICES.md).
- [Pi Coding Agent](https://github.com/earendil-works/pi): Core reference for Agent Runtime, including Agent Loop, Tool Calling, steering, and transcript state management.
- [dsh-superagent](https://github.com/deepseek-ai/dsh-superagent-prototype): Open-source proactive agent research prototype by DeepSeek. Source of the "Dispatch Agent" concept: main Session only routes and assesses, ticket/authorization/admission pipeline, and behavioral disciplines like structured questioning and truthful reporting.
- [TaiJi](https://github.com/zhushanwen321/tai-ji): AI Agent desktop workspace. Reference for the "Dispatch Console" session form and mechanism: restricted tool whitelist dispatch mode, self-contained briefs, notify-once completion notification claims, and anti-injection discipline.
- [OmniBot](https://github.com/omnimind-ai/OmniBot): Reference project for Android AI Agent direction.
- [opencode](https://github.com/sst/opencode): Terminal AI coding agent. Protocol reference for remote OpenCode integration; the second protocol wire was verified from its serve implementation (v2.2.5).
- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) / [sherpa-ncnn](https://github.com/k2-fsa/sherpa-ncnn): offline speech runtime. The Kotlin JNI bindings of both projects are bundled (Apache-2.0), powering local speech recognition, synthesis, and VAD.
- [OpenMinis](https://github.com/OpenMinis/OpenMinis): adapted source of the built-in browser. The browser code is adapted from this project (GPL-3.0) with package/resource isolation, Linux guest path mapping, cookie offload, and user takeover; see `third_party/openminis-browser/NOTICE.md`.
- [lzhhhhc/imagine](https://github.com/lzhhhhc/imagine): image-generation protocol reference. Reference-image/mask editing, size tiers, and the JSON edit protocol were verified against its ApiModels and ImageRepository implementations.
- [st-chatu8](https://github.com/damoshen123/st-chatu8): a SillyTavern plugin and the design inspiration for the NovelAI workbench; no source was copied, only its public interface behavior as the compatibility target.
- [libxposed API](https://github.com/libxposed/api): Modern Xposed API.
- [miuix](https://github.com/compose-miuix-ui/miuix): Page transition dedicated library — NavDisplay navigation container provides stack transition animations and system screen corner adaptation; the UI components themselves are Material Design 3 Expressive, not using miuix components.
- [multiplatform-markdown-renderer](https://github.com/mikepenz/multiplatform-markdown-renderer): Markdown rendering library for chat messages and overlay content, with Compose multiplatform rendering and Material 3 styling.
- [erweixin/RaTeX](https://github.com/erweixin/RaTeX): native LaTeX layout engine for chat formulas, with its Android native library bundled (MIT).
- [KaTeX fonts](https://github.com/KaTeX/KaTeX): font assets used by the formula renderer and bundled under the SIL Open Font License 1.1.
- [Zafiro](https://github.com/niki914/zafiro): Style reference for user conversation bubbles. Its bubble design is highly similar to Google Material Design 3 Expressive example bubbles, hence adopted and adapted into this project.
- [Material Design 3 Expressive](https://m3.material.io): Official Google Material Design 3 Expressive site; the program's interface design language and visual style are referenced from its examples and specifications.
- [KernelSU](https://github.com/tiann/KernelSU): Design reference for this app's "Appearance and Theme" sub-settings page.
- vd-preview-gateway: local preview gateway for development-time forensics (MIT, copyright AcidGr, full text in `tools/vd-preview-gateway/LICENSE`); not distributed with the APK.
- Additionally, thanks to all open-source models deployed and run locally on phones—including speech synthesis and recognition models, Embedding models, etc.—they enable EtaExpressive to complete voice interaction, semantic retrieval, and local inference without relying on the cloud.

## Community

- Bugs and feedback: [GitHub Issues](https://github.com/alone06101/EtaExpressive/issues) with version, device and reproduction steps.
- Feature ideas: open an issue describing the scenario and expected behaviour; it is picked up faster than a PR.
- Source and releases: [alone06101/EtaExpressive](https://github.com/alone06101/EtaExpressive).

## License

Licensed under [GPL-3.0](LICENSE), the same as upstream Eta; see [LICENSE](LICENSE). Upstream copyright belongs to [Mangi-11](https://github.com/Mangi-11).

- **Localized strings**: self-review cards, character cards and scheduled-task health prompts now use three-locale resources instead of hardcoded Chinese.
- **Fixed**: the health banner now reuses the upstream scheduled_health_* keys (the previous build referenced missing base keys).
- **Structured review**: B now answers in four fixed sections (gaps / flaws / additions / advice) and the card shows which model reviewed the answer.
- **Fixed stuck review cards**: cancelling now finalizes the card, and stale "reviewing…" cards are closed when the conversation is opened.
- **Stale blocks finalized every turn**: stuck review cards and thinking blocks whose run is no longer active are closed at the end of each turn, not only when switching conversations.
- **Review policy**: choose every turn / long answers only (>=800 chars) / manual only, to control the two extra calls.
- **Fixed stuck "thinking" blocks**: in-progress thinking rows are finalized whenever no run is active, not only on run-id mismatch.
- **Hide thinking blocks**: a switch removes reasoning blocks from the chat (display only; model context unchanged).
- **Character card tests**: cover v2 JSON with nested data, PNG chara chunk parsing and keyword-gated lorebook injection.
- **Self-review log completed**: cancellations triggered by a new message are logged, so every start has an ending.
- **Fixed hide-thinking switch stuck off**: the key was written locally but read from the remote store; it is now registered as a local agent key. Also added a render fallback that finalizes in-progress thinking blocks whenever the chat is idle.
- **Thinking blocks removed from the chat view** (no switch needed; model context and history unchanged); the hide-thinking setting is gone.
- **Scheduled list pagination** (20 per page with load-more) and **review card shown only when finished** (no in-progress banner; the 3-part comparison card is unchanged).
- **Thinking blocks hidden by default**: the chat no longer shows reasoning blocks; the "Hide thinking blocks" switch defaults to on and can be turned off to inspect reasoning (display only).
- **Release version fixed**: .117/.118 shipped without bumping versionName, so releases kept reusing .116; corrected in .119.
- **Shorter release names**: from .120 the version is `5.7.0-etaexp.NNN` (was `5.7.0-etaexpressive.NNN`), tags follow `v5.7.0-etaexp.NNN`.