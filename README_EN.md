# EtaExpressive

<div align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png
" alt="EtaExpressive" width="128" height="128">
</div>

[简体中文](README.md)

---

<p><a href="https://github.com/alone06101/EtaExpressive/releases"><img src="https://img.shields.io/github/downloads/alone06101/EtaExpressive/total?logo=github&amp;label=Downloads&amp;color=1677FF" alt="Total GitHub Releases downloads"></a> <img src="https://img.shields.io/badge/minSdk-34-3DDC84?logo=android&amp;logoColor=white" alt="minSdk 34"> <img src="https://img.shields.io/badge/Kotlin-2.4.20-7F52FF?logo=kotlin&amp;logoColor=white" alt="Kotlin 2.4.20"> <img src="https://img.shields.io/badge/AGP-9.4.0-3DDC84?logo=android&amp;logoColor=white" alt="AGP 9.4.0"> <img src="https://img.shields.io/badge/Assistant%20Integrations-ColorOS%20%26%20HyperOS-1677FF" alt="Assistant integrations for ColorOS and HyperOS"></p>

## Changes in This Fork
Built on top of the [Eta upstream](https://github.com/Mangi-11/Eta), this fork primarily redesigns the interface appearance around the **Material Design 3 Expressive (M3E)** visual style and adds a batch of functional improvements. The following lists the core differences compared to the upstream (see commit history for full details):

### Changes Relative to Sam-Fic/EtaExpressive

This repository traces back through [Sam-Fic/EtaExpressive](https://github.com/Sam-Fic/EtaExpressive) to [Mangi-11/Eta](https://github.com/Mangi-11/Eta). On top of the inherited M3E interface and existing improvements, this fork adds:

- **Restored provider system prompt**: Upstream commit `c0dc9aac` deleted the system-prompt field on the "AI provider" page, on the grounds that the runtime already uses the assistant prompt and the provider field was vestigial. However `ProviderSetting.systemPrompt` and the database `system_prompt` column were never removed, leaving values that could not be seen, edited, or cleared. This fork restores the entry and its full save path (draft state, saved state, three locales). A blank value persists as `null`, equivalent to "never set".
- **Assistant-side "follow provider" switch**: A new switch on the personality screen (on by default). When enabled and the current provider has a prompt, that prompt becomes the base and the personality is appended after it. When disabled or the provider field is blank, behavior is unchanged.
- **Unified prompt precedence**: A single merge point, `AssistantPrompt.runtimeBase`, with precedence "provider prompt (when following) -> assistant personality -> built-in default", wired into `buildRuntimeConfig`, external-entry normalization, dispatched work-session fallback, and `AssistantRepository.systemPrompt`. Older profiles decode the missing field to its default, so no database migration is needed.
- **WebDAV cloud backup**: The backup page gains a cloud channel. Archives are uploaded to your own WebDAV server (Basic Auth), with daily or weekly automatic backups and per-archive restore from the cloud. The password is stored hardware-encrypted via AndroidKeyStore AES-GCM and the key never leaves the TEE; the UI can temporarily reveal the plaintext for verification while everything persisted stays ciphertext. Cloud restore shares the same validation chain as local import (format, schema version, size limits), so archives not produced by this app are rejected outright; uploads and downloads go through cacheDir temp files that are deleted afterwards. Cloud backup shares the same content options as local export (Linux environment, models, etc. follow the on-screen selection), and the WebDAV configuration itself travels in the backup archive.
- **Conversation copy**: Long-pressing a conversation in the side pane offers "Duplicate conversation", cloning all messages, attachments and model history into an independent conversation. The title gets a " (copy)" suffix and the original folder plus model binding are preserved. The implementation reuses the existing "export analysis -> import as new conversation" path, so message-id and run-id remapping and attachment references are handled by code that is already verified; the model history file is copied too, so the copy can continue the dialogue without losing context.
- **Automation**: `auto-release.yml` builds and publishes a release after pushes to main according to `versionName` — only when the version changed and the matching tag does not exist; unchanged versions are skipped entirely (checkout must use `fetch-tags: true`, otherwise the tag check always fails, and the release is only created after confirming no release with the same name exists, so the two publishing paths cannot collide). `sync-upstream.yml` compares upstream every day at 02:30 UTC, exits immediately when there is nothing new (no branch, no PR), and otherwise merges into a sync branch and opens a PR, or aborts and files an issue when the merge conflicts.
- **Capability assist (cross-provider collaboration)**: when the selected model lacks the capability this turn needs, another provider handles the turn in a configurable order and the next turn returns to the selected model. Six dimensions are covered: vision input, video input, image output, video output, tool calling, and context window. The entry sits at the top of the model provider list: a master switch, per-provider participation, and move up/down for priority. Detection is deliberately conservative: ordinary text chats never trigger a switch; nothing is taken over when the selected provider has no credentials (that is a configuration problem); tool capability is taken over only when the model explicitly declares it unsupported (unknown counts as supported); the context-window path only engages when the last measured turn already reached 90% of the current window, and stays out when there is no measured anchor. Speech synthesis is not included: read-aloud is a separate subsystem with its own model setting, and folding it in would conflict with the explicit user choice.
- **Steering while generating**: content sent during a run is injected into the current run immediately (supplements land at the next turn boundary; mid-stream text interrupts the current request but keeps what was already written) instead of queueing until the turn ends. Previously only attachments, references or the paused state were delivered immediately, and plain text was silently deferred to the next turn.
- **Analysis file export and import**: imports are gated by file size and message count (64MB / 100k messages / 16M chars per message) before reading, and the read path no longer copies the whole byte array; runtime events in the raw model I/O export are credential-redacted too (previously only the transcript was); imported images are written into the attachment directory and referenced as files, so models can still read historical images after a cross-device import; when a very large conversation cannot encode its model history the checkpoint is dropped instead of failing the whole import; status-type notices from the previous run (runtime_failed / stopped / model_retry / interrupted) are dropped on import so a new conversation does not open in the "can continue disconnected run" state; after importing, a dialog asks whether to keep the exported model and assistant or use the current ones, with every kept field validated for existence; both import and export show a blocking progress dialog (previously only button-level de-duplication, with no visible feedback); the binding-choice dialog is rendered globally, so both import entry points (backup page and the empty-conversation long-press) ask the same question; long-pressing an empty conversation offers "import an analysis file into this conversation", keeping that conversation title and folder and only filling in content (non-empty conversations are excluded to avoid overwriting).
- **Backup and scheduling robustness**: automatic backups retry on a 15-minute window after a failure instead of waiting a full cycle; uploads are serialized behind a mutex and use randomly named temp files, so a scheduled run and an immediate "save then back up" cannot corrupt the same archive; an unencryptable password is reported instead of silently keeping the old ciphertext; a failed password decryption now surfaces an error instead of pretending the cloud is empty; connectivity checks only require INTERNET capability, so captive-portal Wi-Fi and corporate networks are no longer treated as offline; changing only the interval or content options just reschedules the alarm instead of re-uploading a full archive. Cloning a copy no longer stacks additional " (copy)" suffixes.
- **Pre-compile static checks**: `tools/preflight.py` runs before the build and verifies that DAO annotations are immediately followed by their declarations, that doc comments are not split (code inserted between a comment and its declaration), that icon and withContext imports exist, that business files do not instantiate progress indicators directly, high-frequency cross-package symbols are imported, `@Query` `:name` bindings match the function parameters, and the three locale files share the same key set — failing in seconds instead of after an 8-minute build. Failure modes and handling steps are recorded in [docs/engineering-failure-modes.md](docs/engineering-failure-modes.md).
- **Imports are no longer gated on runtime recovery**: recovery makes cross-process calls that can block uninterruptibly when the runtime service is unreachable, and it only refreshes external run state of existing conversations — no data conflict with importing a new one, so it is no longer a precondition. Only genuinely conflicting states still block: a streaming reply, context compression, running sub-agents, a model switch, or a pending manual compression.
- **Token-saving tool profiles**: narrow the local tools per task — all / chat only / coding / phone control — remembered per provider+model, narrowing only (a tool you turned off can never be reopened by a profile).
- **Default thinking depth**: pick the initial effort for new conversations (OFF stays with the "thinking enabled by default" switch); also fixes "picking high/max inside a conversation does nothing after turning the default switch off" — the global switch now only decides the fallback for unspecified depth.
- **Native math rendering (RaTeX)**: block formulas (a formula occupying its own paragraph) and code blocks tagged `latex`/`tex` get a "formula preview" underneath, rendered by RaTeX (pure-Rust KaTeX-compatible engine, no WebView); the color follows the body text (no black formulas in dark mode), oversized formulas scale down and only clip past a floor, and an unclosed formula during streaming stays as text. Inline `$x^2$` is deliberately not rendered: the model strips the delimiters in practice, so it never triggers while costing that paragraph its reveal animation.
- **Long tool output is archived instead of rerun**: results over 8192 chars keep the first 8000 and last 2000, the full text is saved to the compaction archive first, and the hint now hands the model a `context-checkpoint` reference to read back via `read_compacted_history` — the old hint asked it to re-call the tool with a narrower range, which for shell/grep meant running the command again.
- **MCP tools are no longer silently truncated**: tool cap 128→512, page cap 8→24, new 512 KB catalog budget; a truncated refresh now says "possibly incomplete", and a server that keeps returning the same cursor stops immediately instead of spinning until the page limit.
- **Runtime-recovery lock fallback**: startup recovery, the recovery pump and the re-pump inside its finally block now all have timeouts, plus a 60-second watchdog that force-releases the lock — a stuck recovery can no longer block import/export/backup restore with "recovering the previous run".
- **Imported history self-consistency**: an exported model history may carry orphan `tool` rows or `tool_calls` declarations without results; after import every send is rejected with HTTP 400 (shown as a reconnect failure). Imports now normalize first: orphan `tool` rows are dropped and dangling declarations are cleared while keeping their text, on both import paths.
- **Crash fix**: skill-view cleanup (`revokeRunSkills` / `pruneRunSkills`) asserted the delete result with `check()`, so a directory that could not be removed threw and killed the process (on device: random crashes when opening a conversation, with only "cannot revoke skill directory" as the message). It now logs and skips — a failed cleanup only means the entry survives this round, while the safety boundary is still enforced inside the delete helper by its out-of-root check.
- **Test stability**: `DispatchSchemaDriftMigrationTest` and `EtaDatabaseIdentityRecoveryTest` verify how the production entry opens the fixed database name `eta.db`, while Robolectric makes every test class in the same JVM share the app private directory. SQLite connections left by other test classes are outside the singleton, so after clearing the database they can still checkpoint an older version back to the same path, which showed up on CI as different cases failing at random. `DatabaseTestRetryRule` adds a deterministic retry (up to 3 attempts, backing off and closing the singleton), so only persistent failures turn red.
- **Build chain fixes**: Corrected the Compose AAR version downloaded by the `build-debug` workflow (aligned to `1.13.0-alpha01` with `ComposeSemanticsAarTransform.VERSION` and `libs.versions.toml`), stale version assertions in `buildSrc`, and an outdated expectation in the traversal patch test; the signature check now verifies this repository's own certificate.

> Prompt behavior is identical to upstream whenever the provider system prompt is left blank.

### Appearance and UI
- **Material Design 3 Expressive (M3E) Adaptation**: Chat bubbles, cards, buttons, and transition animations have been redesigned referencing the example specifications of [Material Design 3 Expressive](https://m3.material.io), making the overall visual style closer to Google's latest Material expressive design.
- **Detail Polish**: Details are continuously being refined. You are welcome to try it out. If you have any suggestions, please feel free to submit an issue or pull request.

### Functional Improvements
- **MCP Self-Configuration**: Added the `eta_configure_mcp` tool, allowing the Agent to configure MCP servers (add, remove, update, query, refresh discovery, enable/disable tools) directly through conversation; configurations take effect from the next turn of conversation.
- **Local Skill Installation**: Added the `skills_install_local` tool, supporting direct installation of Skills from local phone directories (e.g., download folders, extracted ZIPs, Linux workspace paths); it automatically validates whether the directory contains only a single Skill and supports overwriting existing versions.
- **CI and Test Stability**: Fixed timing-sensitive assertions and lint errors in multiple unit tests, ensuring the `verify` job passes stably in GitHub Actions.
- **Release Workflow**: Aligned with the actual release process, adding automatic generation of bilingual (Chinese/English) changelogs and Release Assets uploads.

For a complete list of new features, please refer to this repository's [Releases](https://github.com/alone06101/EtaExpressive/releases) and [commit history](https://github.com/alone06101/EtaExpressive/commits/main).

## About This Project

**A System-Level Android AI Assistant That Steps Beyond the Sandbox**

EtaExpressive is more than just a chat box. Connect your own model to your phone: it can call system APIs, see the screen, run a terminal, read and write files, and retrieve on-device information such as notifications, calendars, and photos. Asking questions and getting things done can happen seamlessly within the same conversation.

It is based on [Eta](https://github.com/Mangi-11/Eta). The upstream project has built the Agent Runtime, system entry points, and tool layer; this project continues to improve daily usability: compression strategies, backup and restore, open-with actions, vision models, the browser, and the Linux environment. You choose the model and provider, and **you must supply your own API Key (BYOK)**.

**What it can actually reach:**
- **System:** Alarms, volume, media, and device status directly via Android APIs, without navigating through UI menus step by step.
- **Screen:** An accessibility-based GUI Agent for tapping, scrolling, and typing; you can stop or take over at any time.
- **Terminal:** Android Shell and Alpine / Debian Linux, capable of running files, scripts, and daemon tasks.
- **On-device data:** Notifications, photos, calendars, SMS, etc.; some sources require Root, as well as a matching ROM and app.
- **System entry points:** With LSPosed, it can take over the power button, Breeno, and Super XiaoAI, routing tasks from the original assistant entry points to EtaExpressive.

Requires **Android 14 or later on ARM64 (arm64-v8a) devices**. The APK only packages ARM64 native libraries and does not provide 32-bit ARM or x86 builds. The app itself is not brand-locked, and core features do not require Root. Root and LSPosed can further unlock system access and assistant entry points, depending on authorization and ROM support.

[Download APK](https://github.com/alone06101/EtaExpressive/releases/latest) · [Getting Started](#getting-started)

## Interface Preview
| GUI Agent | Using as a System Voice Assistant |
| :-------: | :-----------: |
| ![EtaExpressive GUI Agent Execution Demo](docs/Screenshots/demo_gui_agent.gif) | ![Initiating EtaExpressive Tasks from Breeno Assistant Entry](docs/Screenshots/demo_tools.gif) |

More interfaces: Chat, Device Tools, and Settings
| Chat Home | Calling Subagents | System API Calls |
| :-----------------------------------------: | :------------------------------------------------------------: | :-------------------------------------------------------: |
| ![Chat Home](docs/Screenshots/chat_home.jpg) | ![Calling Subagents](docs/Screenshots/call_subagents.jpg) | ![System API Calls](docs/Screenshots/chat_device_direct.jpg) |
| Using Decision Model | Custom Tool Capabilities | Skills |
| :------------------------------------: | :-------------------------------------: | :------------------------------------: |
| ![Decision Model](docs/Screenshots/decision_model.jpg) | ![Tool Capabilities](docs/Screenshots/tools.jpg) | ![Skills](docs/Screenshots/skills.jpg) |

## Core Capabilities
### Execution Tools
- **System API Calls**: Set alarms, control media, adjust volume, and read device status via Android APIs and system intents, without step-by-step UI navigation.
- **GUI Agent**: Combines accessibility UI trees, control targeting, and on-demand screenshots to execute taps, scrolls, and inputs; displays execution status via an overlay, supporting stopping and takeover.
- **Built-in Browser**: Loads pages via WebView, extracts main text, manipulates the DOM, and captures screenshots; supports desktop/mobile modes. You can also open the same browser session to take control.
- **Terminal and Files**: Android user/root Shell, Alpine / Debian Linux, file reading/writing, and script execution, supporting sessions, asynchronous commands, and daemon tasks.

A single task can combine multiple tools: for example, reading web materials first, then organizing files with a script; or finding order clues in notifications, then opening the app to confirm the status.

### Context and Extensions
- **Personal Context**: Retrieve notifications, app usage, and location on demand. Dedicated retrieval for photos, calendars, SMS, recordings, health summaries, and chat images requires Root, and some sources also require corresponding ROM and app support.
- **Long-term Memory**: Uses the local `MEMORY.md` to save cross-conversation context. Core content is added to the context within budget, and the rest is read on demand; supports editing, clearing, and disabling.
- **Skills**: Load task methods, reference materials, and script resources on demand. Supports installation from public GitHub repositories and local ZIP import; installation does not execute scripts or grant additional permissions.
- **MCP**: Connects to remote tools via Streamable HTTP, supporting Bearer Token; tools are enabled individually and participate in tasks alongside local tools.

### Agent Runtime
The Agent Runtime runs inside the EtaExpressive App. Requests from the chat page and system assistants share the same Agent Loop. The model selects tools via Tool Calling, execution results return to the context, and it decides the next step. Tool calls are validated against JSON Schema, and permissions are checked before execution. The Hook process is only responsible for the entry point and result return.

The Runtime also manages streaming events, steering, cancellation, and incremental transcripts. Appended instructions enter the next turn after the current turn completes. Sessions and results are archived locally; after an interruption, it attempts to recover existing records without automatically replaying actions. For detailed design, see [Agent Runtime](docs/AGENT_RUNTIME.md).

## A Terminal Redesigned for Mobile Devices
The terminal in EtaExpressive can be invoked by the Agent or operated directly by you. Multiple sessions retain their respective working directories and environments; compact mode displays input and output by command, while the PTY console supports TUI, shortcuts, and ANSI rendering. Asynchronous commands and daemon tasks can have their logs viewed and be actively stopped.

- **Linux Environment**: Optional Alpine or Debian. Ordinary devices use PRoot, while Rooted devices can also choose chroot. The two backends are installed independently and do not automatically migrate data; simulated root in PRoot does not provide Android system privileges.
- **Development Tools**: Python, Node.js, SSH, APK analysis, and Kimi Code can be installed on demand.
- **File Management**: Private workspaces support import and export; authorized Android directories can be shared to `/workspace/mounts/` in Linux, and Linux files can also be browsed within the App.

EtaExpressive itself can read projects, modify code, run commands, and verify results. If you want to continue programming work on your phone, [Kimi Code](https://github.com/MoonshotAI/kimi-code)'s **Kimi Web** provides a Web UI better suited for mobile devices, allowing you to continue conversations, view code modifications, and check execution results in the browser, enjoying a complete Coding Agent workflow for Vibe Coding anytime, anywhere.

After installing Linux, Node.js, and Kimi Code in EtaExpressive, you can launch Kimi Web with one click from the home page, or run `kimi` in the terminal. Kimi uses independent model configurations and sessions, requiring separate login or configuration; you can return to continue using it after leaving the page, or actively stop it from EtaExpressive.

## Models and BYOK
Using EtaExpressive's AI features requires your own model service **API Key**. You can add OpenAI-compatible, Anthropic Messages, or other custom services, or pull/manual add models. There are no built-in providers; keys and configurations are in your own backup.

The Provider layer supports OpenAI-compatible Chat Completions, Responses API, and Anthropic Messages, including SSE, Tool Calling, image input, video cover frames, and reasoning content. You can customize service addresses, request headers, and request bodies, and adjust context length and reasoning tiers. Vision capabilities are automatically determined by model ID, or can be manually overridden when editing the model; text models do not send images by default.

"Custom Request Headers" in the provider configuration are collapsed by default, allowing you to add, edit, and delete name/value pairs, which are saved and used for model lists and conversation requests; "Test Connection" will use the unsaved configuration. Supports overriding `User-Agent`, while authentication and transport request headers are still managed by EtaExpressive. When connecting to the official OpenCode endpoint, EtaExpressive automatically sends a stable `x-opencode-session` for each conversation segment, eliminating the need for manual entry; the default client identifier remains `Eta`.

## System Assistant Entry Points
- **Long-press Power Button**: Choose to wake up the system default assistant, Gemini, or EtaExpressive.
- **EtaExpressive System Assistant**: Open the EtaExpressive text conversation panel from the power button entry, supporting screen context and continuous follow-up questions.
- **Breeno / Super XiaoAI Takeover**: Retain the OEM assistant's power button entry point, but route requests to EtaExpressive using your own configured model.

Power button takeover requires LSPosed and corresponding system support.

## Unlocking Gemini and Circle to Search
- **Gemini Unlock**: Completes Gemini system assistant capabilities, supporting systematic Google App integration, lock screen and screen-on voice input, and screen-off hotword compensation.
- **Circle to Search**: Unlocks Circle to Search, triggered by long-pressing the gesture bar or two-finger screen recognition.

Requires LSPosed and corresponding system support. For specific functionality and adaptation instructions, see [Technical Implementation](docs/TECHNICAL.md).

## Permissions and Data Boundaries
System tools, sensitive reads, sensitive operations, terminal and files, web browsing, and memory have independent switches, currently enabled by default. The Runtime rechecks permissions before execution; revoking permissions or disconnecting will not overwrite saved configurations.

- **Data Destination**: Conversation, images, and tool results required for tasks will be sent to the configured model service; a local Runtime does not imply local inference. Custom HTTP addresses will transmit API Keys and request content in plaintext.
- **Local Records**: Raw parameters and results of sensitive tools and MCP are not written to persistent sessions, though model replies are still saved. Notification history saves the last 7 days, up to 1,000 entries, after authorization; MCP authentication tokens are saved encrypted.
- **Sessions and Backups**: Supports message copying, editing, deleting from a specific turn, and reply regeneration. Backups are in ZIP format, which can overwrite conversations, assistants, skills, MCP, settings, chat attachments, and optionally the complete Linux environment; backups include API Keys.
- **Execution Boundaries**: Tasks can be stopped or taken over. Background execution is subject to Android and OEM process management; manual startup is required after a force stop or reboot; system and app updates may also require Hook re-adaptation.

## Getting Started
1. Download the APK from [Releases](https://github.com/alone06101/EtaExpressive/releases/latest). After installation, fill in your API Key and select a model in "Model Provider". Task execution requires Tool Calling, and understanding images requires the model to support image input.
2. Configure tool switches and permissions as needed: GUI Agent requires accessibility services; notifications and app usage require separate authorization; location tools require "Allow all the time". The tools page shows the available capabilities of the current device.
3. Start a conversation. When Linux is needed, install the distribution, base tools, and required development tools in "Linux Tool Environment"; for system entry points, refer to [System Assistant Entry Points](#system-assistant-entry-points).
- **Ordinary Devices**: Android 14+ ARM64 devices can use chat, browser, memory, Skills, MCP, ordinary terminal, and private workspaces; GUI and on-device information retrieval require on-demand authorization. Linux supports corresponding 64-bit devices.
- **Rooted Devices**: Further opens system setting modifications, app management, protected files, dedicated personal data retrieval, Root Shell, and chroot.
- **LSPosed and Adapted ROMs**: Opens OEM assistant takeover, system shortcut entries, and Google capability enhancements; some features additionally require Root.

Dedicated retrieval for contacts, SMS, and calendars currently still requires Root. For full conditions and validation scope, see [Device Support Instructions](docs/ROOTLESS_SUPPORT.md).

## Deep Dive
- [Device Support and Permission Boundaries](docs/ROOTLESS_SUPPORT.md): Ordinary devices, Root, file workspaces, and background execution.
- [Technical Implementation](docs/TECHNICAL.md): Device tools, data retrieval, browser, terminal, and system integration.
- [Agent Runtime](docs/AGENT_RUNTIME.md): Agent Loop, Provider, steering, transcript, and result recovery.
- [HyperOS System Entry Points](docs/HYPEROS_SYSTEM_ENTRY.md): Adaptation conditions and validation boundaries for power button and Circle to Search.
- [Native Terminal Components](docs/TERMINAL_NATIVE.md): PTY, PRoot, and build methods for bundled source code.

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
- [Zafiro](https://github.com/niki914/zafiro): Style reference for user conversation bubbles. Its bubble design is highly similar to Google Material Design 3 Expressive example bubbles, hence adopted and adapted into this project.
- [Material Design 3 Expressive](https://m3.material.io): Official Google Material Design 3 Expressive site; the program's interface design language and visual style are referenced from its examples and specifications.
- [KernelSU](https://github.com/tiann/KernelSU): Design reference for this app's "Appearance and Theme" sub-settings page.
- vd-preview-gateway: local preview gateway for development-time forensics (MIT, copyright AcidGr, full text in `tools/vd-preview-gateway/LICENSE`); not distributed with the APK.
- Additionally, thanks to all open-source models deployed and run locally on phones—including speech synthesis and recognition models, Embedding models, etc.—they enable EtaExpressive to complete voice interaction, semantic retrieval, and local inference without relying on the cloud.

## Community
- Feedback: [GitHub Issues](https://github.com/alone06101/EtaExpressive/issues)
- Source Code and Releases: [alone06101/EtaExpressive](https://github.com/alone06101/EtaExpressive)

## License
This project, like the upstream Eta, is open-sourced under [GPL-3.0](LICENSE). See [LICENSE](LICENSE) for details.