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

Lineage: [alone06101/EtaExpressive](https://github.com/alone06101/EtaExpressive) → [Sam-Fic/EtaExpressive](https://github.com/Sam-Fic/EtaExpressive) → [Mangi-11/Eta](https://github.com/Mangi-11/Eta). Beyond the inherited M3E interface and earlier fixes, the changes are grouped below; per-change details live in [Releases](https://github.com/alone06101/EtaExpressive/releases), the [commit history](https://github.com/alone06101/EtaExpressive/commits/main) and [engineering failure modes](docs/engineering-failure-modes.md).

**Prompt chain**

- Restored the system-prompt field on the provider page and its full save path. Upstream commit `c0dc9aac` removed the input while `ProviderSetting.systemPrompt` and the `system_prompt` column stayed, leaving values invisible, uneditable and unclearable; an empty string now persists as `null`, which equals "never set".
- Added a "follow provider" switch on the assistant persona page (on by default): a non-empty provider prompt becomes the base with the persona appended; off, or an empty provider field, behaves exactly like upstream.
- Added the single merge point `AssistantPrompt.runtimeBase` with the order "provider prompt (when following) → persona → built-in default", wired into runtime config, external entry normalization, dispatched work-session fallback and `AssistantRepository.systemPrompt`. Old profiles decode missing fields by default with no database migration.

**Backup and restore**

- **WebDAV cloud backup**: upload backup archives to your own WebDAV server (Basic Auth) with daily or weekly automation and per-item cloud restore. Passwords use AndroidKeyStore AES-GCM hardware encryption, keys never leave the TEE, and the UI can show a temporary plaintext view while everything written to disk stays encrypted. Cloud restore shares the local import validation chain (format, schema version, size limits); transfers use cacheDir temp files that are deleted afterwards.
- Failed automatic backups retry within 15 minutes instead of waiting a full period; uploads are mutex-guarded and temp files use random names so alarms and "backup right after save" cannot corrupt the same archive.
- Encryption unavailability is reported instead of silently reusing an old ciphertext; cloud list decryption failures are errors rather than "no backups"; network detection only checks INTERNET capability so captive portals and enterprise Wi-Fi are no longer misread as offline; changing only the period or content options reschedules alarms without re-uploading.

**Sessions, import and export**

- **Conversation copies**: long-press a session in the sidebar to clone it with all messages, attachments and model history, suffixed "copy" and keeping its category and model binding; repeated clones do not stack suffixes. It reuses the verified "export analysis → import as new session" path for id and run-id remapping and attachment references, so copies keep full context.
- **Analysis import and export**: gates on size and message count (64MB / 100k messages / 16M characters per message) without copying whole byte arrays; raw model I/O export redacts runtime event credentials; imported images are written into the attachment directory and referenced as files; oversized sessions degrade to a checkpoint-free history instead of failing the import; stale run-state notifications are dropped; a dialog then chooses between the exported and the current model and assistant, validating each item.
- **Self-consistent import history**: orphaned `tool` lines or dangling `tool_calls` in exported files made upstream reject every request with HTTP 400 ("reconnect failed"). Import now drops orphaned lines and clears dangling declarations while keeping the body, on both import entry points.
- **Import no longer blocked by run recovery**: recovery only refreshes the external state of existing runs and does not conflict with writing a new session, so it is no longer a precondition. Genuine conflicts — generating, compacting, subagent running, model switching, manual compaction pending — are still blocked.
- **Recovery lock fallback**: startup recovery, the recovery pump and recursive re-pumping all have timeouts plus a 60-second watchdog, so import, export and restore cannot be blocked forever by "recovering the previous run".

**Runtime and tools**

- **Capability assist**: cross-provider capability fill (see Models and BYOK), deliberately conservative — normal chat never triggers, a preferred provider without its own key is never overridden, tool assist only when a model explicitly lacks tool support, and window assist only when the previous round measurably hit 90% of the window. Speech synthesis is excluded to avoid fighting the dedicated read-aloud model setting.
- **Mid-run interjection**: content sent while generating is injected as steering into the current run (queued at turn boundaries, interrupting streaming text while keeping what was written) instead of silently waiting for the next turn.
- **Token-saving tool profiles**: narrow local tools per task (all / chat only / code troubleshooting / phone operations), remembered per provider and model, narrowing only — tools the user disabled cannot be re-enabled by a profile.
- **Long tool output as archived recall**: results over 8192 characters keep head 8000 / tail 2000, the full text goes into the compaction archive, and the prompt hands back a `context-checkpoint` reference for `read_compacted_history` instead of re-running shell or grep.
- **MCP no longer truncates silently**: tool cap 128 → 512, page size 8 → 24 and a 512KB directory budget; over-limit results say they may be incomplete, and a non-advancing cursor stops immediately.
- **Dangling tool declarations no longer lock a long session**: when a tool is killed mid-run, the assistant's call declarations never receive results, so upstream rejects every later request as invalid ("reconnect failed") and the compaction cut points disappear for good. Before sending, those declarations are degraded to plain text (content kept, only the call field dropped); when the same assistant turn was written twice, the first declaration is dropped so upstream stops answering every question with HTTP 400. Complete batches are untouched and strict validation stays fail-closed.
- **Compaction marker aligns by content**: the marker no longer guesses its position by counting back N user messages; it aligns against the retained user contents, so editing and jumping to a history entry cannot be thrown off by a single off-by-one.
- **MCP self-configuration and local Skill install**: see Context and extensions.
- **Scenario presets**: seven built-in presets (default / concise / coding / life / research / rigorous / technical); the assistant editor applies the matching append instructions to the persona in one tap. They are plain JSON assets and can be added to.
- **Browser address bar**: a dedicated row above the tab strip; tap to edit (URI keyboard, Enter to navigate, cancel), with back / forward / refresh (stop while loading) on the right. Submitting with no tab open creates one, bare hosts get `https://`, and other input is treated as a search.
- **Scheduled tasks**: Settings → Scheduled tasks creates background prompt runs on daily / weekdays / fixed-interval / cron schedules, with always / on-change / silent delivery, isolated or dedicated conversations, per-run timeout and automatic pausing after repeated failures. A single system alarm wakes the app; reboots, clock or timezone changes reschedule automatically.
- **Task detail**: lists status, trigger source and summary of every run, with run-now and edit in the top bar; the runner logs under the ScheduledTask logcat tag so "did not run" is diagnosable.
- **Run-now feedback**: tapping run-now immediately toasts "started", the row shows a spinner and the notification offers a stop action; the runtime wait is capped at 120s, after which the run fails with an explicit reason.
- **Timeout and stop**: a single run waits at most 120s (plus a 15s stop grace), then is recorded as `TIMEOUT` and the runtime is explicitly told to stop; the execution trace goes to `files/scheduled_run.log` and is gated by the `scheduled_run_diag` setting.
- **Concurrency and validation**: background triggers consult the on-disk state to skip a task that just ran; manual runs do not consume the failure budget; result notifications open the task detail; an unparsable cron expression is rejected on save.
- **Fix**: tapping a task result notification now opens the task detail (the intent was emitted before, but the navigation effect was declared before pushRoute, so it never resolved).
- **Diagnostics**: revision-locate failures now record the immediate caller frame (R8 renames classes, so the previous class-name match always produced -1).
- **Measured**: a manual scheduled run returned in 3.5s with its result persisted, and result notifications open the task detail.
- **Revision diagnostics**: failures are tagged per entry (edit / delete / branch / regenerate); the edit path also records target-id hit count, message count, history size and turn count.
- **Revision fallback**: when strict text alignment fails, the turn is located by its run turnId, fixing "cannot locate" for edit/delete/branch in large conversations.
- **Finer diagnostics**: failure logs now include the failing stage (target / user / locate), the turn hit count in history and the resolved historyIndex.
- **"Cannot locate" fixed**: the history prefix no longer rejects the whole range for a dangling tool_call (it is demoted to text), and a trailing-ordinal fallback locates the turn after compaction.
- **Answer self-review**: Settings → Model features → "Answer self-review". When on, A answers, B challenges the answer (gaps, flaws, weak spots) and proposes fixes, then A rewrites a final reply that replaces the draft. With no explicit B, one enabled model of the same provider is picked at random; internal runs are tagged self_review so they never recurse.
- **Self-review visibility**: progress shown as a collapsible block right under the answer (original draft / reviewer critique / refined answer), and the card is not persisted to the database.
- **Reviewer picker**: choose "random" or a specific enabled model; the toggle now writes through the shared Prefs entry (it previously went to a different preferences file and appeared stuck off).
- **Stable model page**: model rows are no longer separate recycled list items (one item carries the whole block) and the list state is rebuilt after a full remote replacement or a bulk "fill from models.dev" (scroll returns to top), so Compose 1.13-alpha no longer positions recycled nodes from a stale RectList and scrolling does not crash.
- **Model usage tags**: each row reports Text / Image gen / Video gen / Speech / Vision / Video in from its modalities, shows "Usage unknown" when output modalities are missing, and adds "No tool calls" when the catalog declares no tool support.
- **Hardened catalog import**: `data`, `models` and bare arrays are all accepted; models whose declared protocol does not match the current connection are no longer dropped silently — the fetch result reports the count and asks you to switch the endpoint mode; the model page gains "fill from models.dev", which only adds missing modelIds and never overwrites existing entries.
- **models.dev catalog**: a bundled models.dev snapshot seeds models for built-in providers when the official list is empty — context window, modalities, tool calling and reasoning flags — without overwriting a hand-maintained list.
- **GitHub sign-in and terminal credential sync**: device-code sign-in writes credentials into the Linux environment (`~/.git-credentials`, the `.gitconfig` credential helper and `gh hosts.yml`) so `git` and `gh` work in the terminal; the entry lives under Settings → Context extensions and the account page can revoke it at any time.
- **Per-conversation memory pin**: the memory context is cached per conversation (revision + window) and reused while nothing external changed it, so rebuilding the system prefix no longer throws away a long session's cache. It also keeps the built-in system prompt byte-stable.

**Interaction and rendering**

- **Default thinking depth**: the initial level for new sessions is configurable (OFF stays with the "enable thinking by default" switch), fixing the case where high / max could not be selected in-chat after turning the default off.
- **Real math typesetting (RaTeX)**: block formulas and `latex` / `tex` code blocks gain a formula preview rendered by RaTeX (pure Rust, KaTeX-compatible, no WebView); colours follow the text, wide formulas scale down, and unclosed formulas during streaming stay as source.
- **Material Design 3 Expressive**: bubbles, cards, buttons and transitions follow [Material Design 3 Expressive](https://m3.material.io), with page transitions provided by miuix NavDisplay while components remain M3.

**Build and quality**

- **Crash diagnostics**: a crash writes version, device, thread, scene, the full stack and the last 200 log lines into `eta-crash.log`, which is included in the exported diagnostics archive; Releases ship `mapping.txt`, and `tools/retrace.sh` turns a release stack back into source locations.
- **Static preflight**: `tools/preflight.py` runs before the build and checks DAO annotations for detached declarations, comments split by inserted code, missing icon and `withContext` imports, direct loading indicators in feature files, missing cross-package imports, `@Query` bindings versus function parameters, three-locale string key parity, and **a changed `versionName` without a README update**. It fails in seconds instead of after an 8-minute build; failure modes are documented in [engineering failure modes](docs/engineering-failure-modes.md).
- **Crash fix**: skill-view cleanup (`revokeRunSkills` / `pruneRunSkills`) no longer asserts deletions with `check()` — a busy directory threw and killed the process (random crashes when opening a session on device). It now logs and skips; the delete function's own bounds checks keep the safety boundary.
- **Test stability**: `DispatchSchemaDriftMigrationTest` and `EtaDatabaseIdentityRecoveryTest` share Robolectric's app-private directory, and connections left by other tests could write an old checkpoint back to the same path. `DatabaseTestRetryRule` adds deterministic retries (up to three, with backoff and singleton shutdown) so only persistent failures turn red.
- **Build chain**: aligned the Compose AAR version downloaded by `build-debug` with `ComposeSemanticsAarTransform.VERSION` and `libs.versions.toml`, fixed the `buildSrc` version assertion and stale traversal-patch expectations, and switched signature verification to this repository's own certificate fingerprint. The release workflow publishes by `versionName` and checks for an existing release first, avoiding collisions with the tag path.

> Prompt behaviour: with an empty provider prompt, behaviour matches upstream exactly.

## Quick start

1. Download the APK from [Releases](https://github.com/alone06101/EtaExpressive/releases/latest), open "Model providers", enter an API key (or sign in with a Codex / Grok subscription) and add a model. Tasks need tool calling; image understanding needs a vision-capable model.
2. Open the permissions page and grant system and tool permissions as needed, then enable autostart and background locking for EtaExpressive in system settings.
3. (Optional) Install a distribution, base tools and any developer tooling in the Linux environment page.
4. (Optional, Root / LSPosed) Grant root, enable the module in the LSPosed manager, select its scopes and reboot.

## Further reading

- [Technical details](docs/TECHNICAL.md): device tools, data retrieval, browser, terminal and system integration.
- [Agent Runtime](docs/AGENT_RUNTIME.md): Agent Loop, providers, steering, transcript and recovery.
- [Device support and permission boundaries](docs/ROOTLESS_SUPPORT.md): no-Root / Root / LSPosed capabilities and background behaviour.
- [HyperOS system entry](docs/HYPEROS_SYSTEM_ENTRY.md): power key and Circle to Search requirements.
- [Terminal native components](docs/TERMINAL_NATIVE.md): PTY, PRoot and building the bundled sources.
- [Engineering failure modes](docs/engineering-failure-modes.md): what preflight catches, why, and how to fix it.
- [Decision model routing](docs/decision-model-routing.md), [semantic media search](docs/media-semantic-search.md), [third-party notices](docs/THIRD_PARTY_NOTICES.md).

## Credits

- [Eta](https://github.com/Mangi-11/Eta): the upstream project this repository is based on.
- [y2485871697/Eta](https://github.com/y2485871697/Eta): reference repository; many practical features originate here.
- [Number444/Eta](https://github.com/Number444/Eta): source of the Xiaomi Super Island implementation — focus-notification `param_v2` protocol, dual-channel expansion and on-device test documentation.
- [liyunkkk/Eta](https://github.com/liyunkkk/Eta): source of the Dynamic Island thought stream — streaming preview of reasoning and output, semantic tool labels and breathing notification cards.
- [NatumRagnag/Eta](https://github.com/NatumRagnag/Eta): source of the Xiaomi host bridge — HyperOS 4 UIAgent tool bridge, internal ToolsBridge and Vision / external agent services.
- [yooma1/Eta666](https://github.com/yooma1/Eta666): source of the Mijia direct connection — mijia cloud client (OAuth2, device sync, property read/write, actions), MIoT spec parsing and Chinese voice matching ported unchanged; the settings UI was rewritten for this repo's M3 list layout.
- [badnng/Hyper-pick-up-code](https://github.com/badnng/Hyper-pick-up-code): reference for pickup-code recognition, whose recognition and rule engine were ported (AGPL-3.0-only) — see [third-party notices](docs/THIRD_PARTY_NOTICES.md).
- [Pi Coding Agent](https://github.com/earendil-works/pi): core reference for the Agent Runtime — Agent Loop, tool calling, steering and transcript state.
- [dsh-superagent](https://github.com/deepseek-ai/dsh-superagent-prototype): proactive agent research prototype and origin of the dispatcher idea.
- [TaiJi](https://github.com/zhushanwen321/tai-ji): AI agent desktop workspace; reference for the dispatcher session shape and mechanisms.
- [OmniBot](https://github.com/omnimind-ai/OmniBot): an Android AI agent reference project.
- [opencode](https://github.com/sst/opencode): terminal AI coding agent; protocol reference for remote access (second-generation wire format verified against its serve implementation).
- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) / [sherpa-ncnn](https://github.com/k2-fsa/sherpa-ncnn): offline speech runtimes; Kotlin JNI bindings are bundled as-is (Apache-2.0) for local recognition, synthesis and VAD.
- [OpenMinis](https://github.com/OpenMinis/OpenMinis): origin of the adapted built-in browser (GPL-3.0), with package and asset isolation, Linux guest path mapping, cookie offloading and user takeover.
- [lzhhhhc/imagine](https://github.com/lzhhhhc/imagine): image generation protocol reference for reference-image and mask editing, size presets and the JSON editing protocol.
- [st-chatu8](https://github.com/damoshen123/st-chatu8): SillyTavern plugin; design inspiration for the NovelAI workspace, with no source copied.
- [libxposed API](https://github.com/libxposed/api): modern Xposed API.
- [miuix](https://github.com/compose-miuix-ui/miuix): navigation and transition library only; UI components themselves are Material Design 3 Expressive.
- [multiplatform-markdown-renderer](https://github.com/mikepenz/multiplatform-markdown-renderer): Markdown rendering for messages and overlays.
- [Zafiro](https://github.com/niki914/zafiro): style reference for user message bubbles.
- [Material Design 3 Expressive](https://m3.material.io): the design language and visual reference.
- [KernelSU](https://github.com/tiann/KernelSU): design reference for the appearance and theme sub-settings page.
- vd-preview-gateway: a development-time local preview gateway (MIT, copyright AcidGr, see `tools/vd-preview-gateway/LICENSE`), not shipped in the APK.
- And every open model that runs locally on phones — speech synthesis and recognition, embeddings and more — which lets EtaExpressive handle voice interaction, semantic search and local inference without a cloud.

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