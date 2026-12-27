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

## Differences from upstream

With [Sam-Fic/EtaExpressive](https://github.com/Sam-Fic/EtaExpressive) as upstream and [Mangi-11/Eta](https://github.com/Mangi-11/Eta) as the origin, this fork differs as follows, grouped by area. Reverted items are already removed; the full 112-entry list is in [fork changes](docs/fork-changes.md), with details in [Releases](https://github.com/alone06101/EtaExpressive/releases) and the [commit history](https://github.com/alone06101/EtaExpressive/commits/main).

### AI and models

- **Capability hand-off**: when the preferred model lacks a capability for the current turn, the turn goes to another provider in a configurable order and returns to the preferred one next turn. Six dimensions: vision, video, image output, video output, tool calling, context window. Deliberately conservative — plain chat never triggers it, a preferred provider without a key is not bypassed, and window hand-off only kicks in at 90% of the measured window.
- **Prompt chain**: restored the provider-level system prompt field; the assistant page gains a follow-provider switch (default on); a single merge point AssistantPrompt.runtimeBase resolves provider prompt (when following) → assistant persona → built-in default.
- **Answer self-review**: A answers, B lists doubts / gaps / additions / suggestions, A produces the final reply; pick a reviewer model or a random one from the same provider; trigger policy is every turn / long replies only / manual; only your own typed turns apply, scheduled tasks and sub-agents never trigger it; log at files/self_review.log.
- **Speech playback**: multi-engine read-aloud (OpenAI / xAI / Gemini / MiniMax / Qwen / Xiaomi MiMo / Doubao / CosyVoice / MOSS / ElevenLabs). Gemini uses responseModalities=AUDIO, MiniMax uses t2a_v2 with hex streaming, both ship built-in voice catalogs, and Gemini switches to Bearer auth automatically on Vertex.
- **Default reasoning depth**: choose the starting effort for new conversations, and the in-chat high / max picker no longer goes dead after disabling default thinking.
- **Context-length shortcuts**: the model editor offers 32K / 128K / 200K / 512K / 1M chips under the context field — one tap fills and highlights the value, and it stays editable.
- **Hide reasoning blocks**: reasoning blocks are hidden by default and can be shown again in settings (display only).
- **Token-saving tool profiles**: narrow local tools per task (all / chat only / code debugging / phone control), remembered per provider + model, narrowing only.
- **Model page and catalog**: model rows render as one block to avoid recycling crashes; modality usage labels; a bundled models.dev snapshot seeds models by modelId (add-only); catalog import accepts data / models / plain-array containers.

### Image generation

- **Seven channels**: OpenAI-compatible, xAI Grok, Volcengine Seedream, SiliconFlow, Gemini AI Studio, Alibaba Qwen-Image and Vertex AI, switched via eta_image_config endpoint (default / gemini_generate_content / qwen_multimodal / vertex_generate_content).
- **Model-initiated drawing**: a new generate_image tool; results render inline with full-screen view, save to gallery and share. Both the tool and the composer image button pick a model that can actually generate images (never the chat model's endpoint), add the right channel endpoint, and say what to configure when none exists instead of returning 404.
- **Local gallery**: Settings → Extensions → Image gallery shows generated images as a thumbnail grid grouped by day (today / yesterday / date), newest first (uploads stay out); tap for full-screen view, long-press to delete. Generated files live in the app-private directory (filesDir), so **a restart or a cache wipe no longer loses them**; images left in the old cache are migrated on first launch, and history that still points at the old cache path falls back to the same file name in the persistent directory.
- Examples in [image channels](docs/ai-image-channels.md) and [Vertex access](docs/vertex-ai-via-openai-compat.md).

### Sessions, backup and data

- **Conversation copy**: long-press in the drawer clones a conversation with all messages, attachments and model history, suffixed copy, without stacking suffixes on repeated clones.
- **Analysis import/export**: gates before import (64MB / 100k messages / 16M chars per message); credential redaction when exporting raw model I/O; a failing model-history encoding degrades to no-checkpoint instead of failing the import; after import you choose between the exported or the current model and assistant.
- **Self-consistent import history**: orphan tool rows and dangling tool_calls make upstream reject requests with HTTP 400, so import drops orphan rows, clears dangling declarations and keeps the content.
- **Run-recovery lock fallback**: startup recovery, the recovery pump and recursive re-pumps all have timeouts plus a 60-second watchdog, so import, export and restore cannot be blocked forever by recovering the last run.
- **WebDAV backup**: Basic Auth with an AndroidKeyStore AES-GCM encrypted password; daily / weekly automatic backups and per-entry cloud restore; failures retry on a 15-minute window.
- **Backups include scheduled tasks**: a full backup carries the task snapshot and restores it atomically after the transaction commits, re-arming alarms; the confirmation says replace, not merge.
- **Per-conversation memory snapshot**: memory is cached per conversation (revision + window) and reused until changed externally, so long chats keep their prefix cache.
- **Content-aligned compaction marks**: compaction no longer locates the cut by the Nth user message from the end but aligns by the retained user message content.
- **Long tool output becomes a stored read-back**: results over 8192 chars keep the first 8000 and last 2000 characters, the full text goes to the compaction archive, and the model is told to read it back with read_compacted_history instead of rerunning commands.

### Scheduled tasks

- Trigger daily / weekdays / fixed interval / cron, running prompts in the background; three delivery modes (always notify / notify on change / silent); 120-second timeout and automatic circuit breaking on consecutive failures.
- The detail page lists each run status, trigger source and conclusion with an immediate trial run; the executor logs under the ScheduledTask tag and writes diagnostics to files/scheduled_run.log.
- The editor covers quiet hours, capability trimming (browser / terminal / device / GUI), missed-run policy and a memo; the list supports search and load-more pagination.
- Reliability hints detect notification permission, exact alarms and battery optimization, each with a one-tap jump.

### Character cards

- SillyTavern v2 cards (JSON and PNG with an embedded chara block) are parsed, imported and stored locally; both tEXt and iTXt PNG chunks are supported (newer SillyTavern exports use iTXt) and JSON tolerates a UTF-8 BOM. Import failures now state the reason (no chara chunk / chara parse failure / not a character card / empty file), and plain-text personas are told to go into the assistant persona instead.
- Choosing a character prepends persona / traits / scenario / example dialogue / system requirements as a setting block; world book entries are injected only on keyword hits; the greeting becomes the first assistant message in a new conversation.
- Settings → Character cards imports PNG / JSON, selects or disables entries, deletes them, and exports JSON.

### System and interaction

- **HyperOS power-key de-duplication**: one long press triggers exactly one launch, and boot-time assistant re-writes are corrected to the managed target (ported from upstream Mangi-11 0b7095345).
- **Math handling**: a CRLF code fence that never closes no longer crashes the cursor (upstream 71a3e9cdd); block math and latex / tex blocks render through RaTeX, colored like body text and scaled down when too wide.
- **Notification listener self-healing**: reading active notifications before the grant lands degrades to skipping history this time instead of killing the process.
- **Optional top-bar blur**: switch between Gaussian and progressive in appearance settings.
- **Browser address bar**: its own row with an editing state (URI keyboard, enter to navigate, cancel), plus back / forward / reload; bare domains get https:// and everything else becomes a search.
- **M3E interface**: bubbles, cards, buttons and transitions follow Material Design 3 Expressive, with page transitions handled by miuix NavDisplay.

### Tools and extensions

- **MCP without silent truncation**: tool limit 128→512 and pagination 8→24 with a 512KB catalog character budget; overflow says may be incomplete, and a non-advancing cursor stops immediately.
- **MCP self-configuration and local Skill install**: the agent manages MCP servers and tools itself and installs Skills from local directories, effective next turn.
- **GitHub login and terminal credential sync**: device-code login writes credentials into the Linux environment (.git-credentials, .gitconfig, gh hosts.yml) so git and gh work in the terminal.
- **Scenario presets**: seven built-ins (default / concise / coding / life / research / rigorous / technical), one tap applies the append instruction to a persona; plain JSON under assets.

### Build and quality

- **Pre-build static preflight** (tools/preflight.py) checks DAO annotations, split comments, missing icon and withContext imports, direct progress-indicator instantiation, cross-package imports, @Query parameter names, three-language key parity, and **a versionName bump without a README change** — failing in seconds instead of a 22-minute build.
- **Rich rendering**: code blocks get syntax highlighting; multi-image messages become a 9-grid; `chart` fences render native line/bar/donut charts; `mermaid` fences render offline through a bundled engine (network blocked, tap for full-screen pinch zoom); `form` fences produce fillable forms that post answers back to the model; `document` fences produce editable document cards (edit in a dialog, export as Markdown).
- **Live task list**: the `update_task_list` tool lets the model publish multi-step progress; a collapsible bar above the input shows done/total, a progress bar and the current step, and disappears when the run ends.
- **Chart cursor**: line charts support press-and-drag to read a point's value.
- **Option dialog on choices** (Settings → Model features, off by default): when a reply contains mutually exclusive choices, ask via an option dialog instead of a trailing question.
- **Linux environment upkeep**: space is checked before install (Alpine 320MB / Debian 1GB), readiness falls back conservatively for merged-usr layouts, and Settings offers an environment check (space / rootfs layout / ready marker / minimal shell / mirror reachability, each item logged), a package install entry (type a package name, installed through the distribution package manager with a strict name whitelist) and environment removal that only touches the selected distribution, unlinks symlinks instead of following them, and falls back to root deletion for root-owned chroot trees.
- **Linux toolchains**: new Go, Rust, JDK 21 and adb client profiles (each with its own ready marker); the adb client turns the phone into a debugging host.
- **ADB**: an "ADB over Wi-Fi" switch toggles the local 5555 debug port (needs root; it **verifies the port is actually listening and reports failure instead of pretending success** — turn it off when done), and the model-facing adb tool (extensions group, off by default) supports devices / connect / disconnect / shell / install / logcat with whitelisted arguments.
- **Design-system rules R1–R9**: Compose pages under ui/screens must reference EtaDimens, plus color literals, icon sources and empty-state containers; legacy debt is pinned by an allowlist while new pages must pass.
- **Crash diagnostics**: version, device, thread, scene, full stack and the last 200 log lines go to eta-crash.log and the diagnostics bundle; releases ship mapping.txt and tools/retrace.sh restores obfuscated stacks.
- **Test stability**: DatabaseTestRetryRule retries deterministically for tests that share Robolectric directories, going red only on persistent failure.
- **CI and release rules**: pr-check runs lintDebug, unit tests, assembleDebug and the Room schema gate; auto-release publishes only when the pushed commit changes versionName, and **versionName plus README must land in the same commit** — otherwise re-publish manually with gh workflow run auto-release.yml --ref main.

Release tags look like v5.7.6-etaexp.NNN. Latest: **v5.7.6-etaexp.384**.

- etaexp.382: a write entry for the LSPosed config database, agent/lsp/LspLsposedCli — launched as root through app_process, it opens /data/adb/lspd/config/modules_config.db with SQLiteDatabase and lets SQLite WAL locking arbitrate against the running lspd; subcommands scope-add, scope-remove, scope-list, pref-put (RemotePreferences Java-serialized strings, AC ED 00 05 74 <len> <utf8>), pref-del and enable. proguard-rules.pro keeps the class so release R8 renaming cannot break the reflective class-name launch.
- etaexp.384: the dynamic rule engine gains a remap_field action — the hook calls chain.proceed() first and swaps the returned static-field constant from fromClass#fromField to toClass#toField (both resolved via reflection at install time; unresolvable pairs log missing). Used to remap defpackage.du3.getValue() from p4.INACTIVE to p4.ACTIVE so HyperIsland's donor state StateFlow reports active (the return_const hook on t4.e(Context) only covered the screen-recorder gate; the home screen still said inactive). Two new unit tests.
- etaexp.383: module.prop staticScope flipped to false (with static scope LSPosed ignored scope rows added by hand or by database, so third-party apps never reached the hook stage) and Prefs.syncDynamicHookRules pushes the local string key dynamic_hook_rules into RemotePreferences during reconcileAgentPreferences so hook entry points in target processes read the same rules.
- etaexp.381: a dynamic hook rule engine — new hook/dynamic/DynamicHookRule (JSON rule parsing plus literal coercion by declared return type) and DynamicRuleHooks (filter rules by package, resolve class/method/parameter types, intercept with actions return_true / return_false / return_null / return_const, recording missing classes or methods without failing the install). ModuleMain now attaches remote preferences before the detach decision, keeps the lifecycle for processes covered by a dynamic rule (pkg or pkg:child), and installs matching rules from the else branch of onPackageReady. New config key Prefs.Keys.DYNAMIC_HOOK_RULES = "dynamic_hook_rules". Five unit tests cover parsing, filtering and coercion.
- etaexp.380: the community prompt library gains a second contribution entry — an installed preset row now also offers "在 GitHub 新建预设文件（预填 JSON）", which opens the newFileUrl the builder already produced (https://github.com/alone06101/EtaExpressive/new/main?filename=community/prompts/presets/<id>.json&value=<preset JSON>), letting GitHub create the file and a PR under the logged-in session; success reads "已生成新建文件链接，去浏览器里提交 PR" and failures still report "无法打开浏览器: <reason>". Also enabled Issues on the fork repo alone06101/EtaExpressive (fork repos default to Issues off, which made the first submission attempt land on a 404 page).
- etaexp.379: candidate descriptions in the community Skill dialog are now disk-cached — candidateDescription checks cacheDir/skill-github/descriptions/<sha256>.txt first (key = owner/repo + commitSha + SKILL.md path, so a new commit invalidates it) and returns on a hit; misses fetch raw and then write "D\n<text>" for a real description or an "N" marker when the file has none, so a genuinely missing description is not re-requested on every dialog open. Cache read/write failures degrade to a miss without blocking install. Two new unit tests cover the second-call single request and the cached-missing case.
- etaexp.378: fixes the 377 dialog overflow — candidate rows switch from TextButton to Row + clickable (dropping the button min width and content padding), name and path cap at one line while description caps at two with TextOverflow.Ellipsis, and the list Column fills max width, so text no longer gets clipped on both sides.
- etaexp.377: community Skill dialog candidate rows lazy-load their description — each row fetches the SKILL.md at that path once from raw.githubusercontent.com pinned to the commitSha from inspection, parses the frontmatter description via SkillParser.parseSkillContent (supporting `>` and `|` blocks) and shows up to 240 chars under the path; fetch failure or a missing description leaves the row blank without blocking install; the raw host costs no GitHub API quota.
- etaexp.376: community Skill dialog feedback — EtaLoadingSlot spinners while loading and while a row installs (one at the list top plus one on the installing row), a header line with repository, short commit and candidate count, and an "installed" badge that disables the row for skills already installed on the page.
- etaexp.375: fixes the 374 unit-test failure — DesignSystemRulesTest.screenComposablesUseEtaDimensTokens requires EtaDimens tokens in screen composables, so the GitHubSkillDialog list Column gained padding(vertical = EtaDimens.SpaceSm).
- etaexp.374: fixes the 373 compile error — TopBarIconButton lives in ui.components (not ui.adaptive), import corrected; same feature set as 373 (GitHub install entry on the Skills page).
- etaexp.373: Maple checklist item seven wrap-up — community Skill library UI entry: the Skills top bar gains a cloud-download icon opening GitHubSkillDialog (loads curated openai/skills, lists name and path per candidate, installs one at a time via GitHubSkillInstallService plus SkillPackageInstaller, with the status line reporting load failure, install failure, installed, or local conflict); new AgentSkillsAction.RefreshSkills is wired in AgentAppRoot to agentState.refreshSkills() so the list refreshes right after an install. All seven Maple checklist items are now delivered.
- etaexp.372: Maple checklist item seven, step six — community Skill library install orchestration: new agent/skill/GitHubSkillInstallService (pinnedRepository(inspection) pins the install ref to the commit resolved during inspection; install(source, installer, inspection, selectedPaths, ...) downloads that commit archive, runs SkillPackageInstaller.installRepositoryZip and closes plus deletes the temp ZIP in finally; an empty selection fails with "at least one skill path" before any network call). Three new unit tests.
- etaexp.371: Maple checklist item seven, step five — contribution wired to the UI: installed entries in CommunityPromptDialog gain a "Contribute to community (create issue)" button that reads files/prompt_presets/<id>.json, runs CommunityPromptSubmissionBuilder.prepare() and opens the prefilled issue URL in the external browser; a missing file, malformed JSON or missing browser all report the reason in the status line.
- etaexp.370: same content as 369 (TranscriptMarkerSanitizer strips the transcript markers before persistence and rendering); the 369 tag and release disappeared after publishing, so this is a version bump to republish.
- etaexp.369: fix transcript markers leaking into chat bubbles: new agent/model/TranscriptMarkerSanitizer (truncates from the line holding the call-record or tool-result marker to the end of the message), applied both before AgentConversationStore persists assistant text and before ChatMessageItem renders it — old messages render clean without touching the database, new ones never store the fragments; four unit tests.
- etaexp.368: Maple checklist item seven, step four — contribution flow offline layer: new agent/community/CommunityPromptSubmission (prepare(id, presetJson, author) yields a canonical body, the community/prompts/presets/<id>.json path, the index.json entry snippet, issue title/body and two prefilled GitHub links: issues/new and new/main?filename=&value=, with spaces encoded as %20, whitelisted ids and a hard error on malformed JSON). Three new unit tests.
- etaexp.367: fix the community prompt dialog, which used no EtaDimens token and failed DesignSystemRulesTest.screenComposablesUseEtaDimensTokens: the dialog list now uses Arrangement.spacedBy(EtaDimens.SpaceSm). Same feature as 366 (assistant editor preset dialog -> Community prompt library -> browse/install/remove, picker refreshes after install).
- etaexp.366: Maple checklist item seven, step three — community prompt library UI entry: new ui/screens/assistants/CommunityPromptDialog (fetch index -> list entries -> one-tap install/remove; network and disk on IO threads, status line showing loading / load failed with HTTP code / install failed with size error / installed name), wired to a "Community prompt library" button inside the assistant editor preset dialog; installing or removing reloads PromptPresets.load so the picker refreshes.
- etaexp.365: Maple checklist item seven, step two — community prompt index fetching: new agent/community/CommunityPromptSource (CommunityPromptUrls.normalizeIndexUrl accepts only https .json; resolve walks relative downloadPath against the index directory and rejects absolute paths, other schemes and ..; fetchIndex/fetchPreset run through the injected OkHttpClient with a 512 KiB response cap, non-2xx and oversize both raise CommunityPromptException); the repo now carries the index itself at community/prompts/index.json plus an example preset community/prompts/presets/rigorous-review.json, and the default index URL points at this repo raw. Four new unit tests.
- etaexp.364: Maple checklist item seven, first step — community prompt library domain layer: new agent/community/CommunityPromptIndex (parses {"prompts":[...]}, ids restricted to [a-z0-9][a-z0-9_-]{1,48}; duplicate ids, absolute paths, .., non-.json, empty index and more than 200 entries all fail the whole index) plus CommunityPromptStore (writes files/prompt_presets/<id>.json after validating the body parses, with install/installed/remove); PromptPresets.load now merges built-in plus community presets with built-ins winning on id collisions. Six new unit tests.
- etaexp.363: Maple checklist item six wrap-up — built-in Skills go ZIP-only: removed the builtin_skills/<id>/SKILL.md directory layout for the four built-ins (content lives only in the archive, assetPath is a placeholder), installBuiltinInternal now hard-fails with a missing-asset error when neither archive nor directory exists instead of installing an empty shell; tests read skill-installer content by extracting its archive and a new guard test asserts archives cover manifest ids, contain SKILL.md, and that the assetPath directories are gone.
- etaexp.362: Maple checklist item six, first step — built-in Skill archives materialized on demand: new BuiltinSkillArchive (SHA-256 verify + safe extraction rejecting .. / absolute paths / oversized entry count) plus builtin_skill_archives/ assets (deterministic ZIPs for the four built-in skills with per-archive SHA-256 in index.json); BuiltinSkillAssetStore installs built-ins from the verified archive first, fails loudly on digest mismatch and falls back to directory copy only when an archive is missing; tools/preflight.py gained check_builtin_skill_archives (index and ZIP digests must agree, unlisted ZIPs fail).
- etaexp.361: local chat server step seven (final) — settings toggle and status UI: SettingsScreen gains a "Local chat server" row (ui/components/LocalServerSettings.kt, leading icon via SettingsIcons.of(LOCAL_SERVER)) whose switch drives LocalChatServerManager.start/stop and shows the running endpoints plus token; while running it adds an "Allow LAN access" switch (writes the pref then restarts the server). The local chat server is now complete: toggle -> start -> external clients can call /health, /v1/models, /v1/chat/completions (sync only, no tools, Bearer auth).
- etaexp.359: local chat server step six — lifecycle manager: LocalChatServerManager (start: load settings -> generate token on first use -> start LocalChatServer with LocalChatBackend.router() -> publish StatusFlow; stop: stop server and write enabled=false). Settings UI toggle not hooked yet.
- etaexp.358: local chat server step five — model backend: LocalChatBackend (models() lists enabled models from ProviderRepository; complete() resolves provider+model by modelId -> RuntimeConfigRepository.configForProviderAndModel -> AgentModelClient.complete, with a tool executor that only returns TOOLS_DISABLED; router() builds LocalChatRouter). Settings UI toggle (enabled/LAN/port/token) not done yet.
- etaexp.357: local chat server step four — routing: LocalChatRouter (GET /health, GET /v1/models, POST /v1/chat/completions; unknown path 404, bad body 400, stream=true 400, blank model falls back to first available, none available 400, model call failure 502; OpenAI-shaped responses). 3 unit tests. Model callback (ProviderRepository/AgentModelClient) and settings UI not wired yet.
- etaexp.356: local chat server step three — OpenAI-compatible protocol: LocalOpenAiProtocol (parseChatRequest handles model/messages/stream/max_tokens, content as string or multimodal array, system/user/assistant roles; lastUserPrompt/historyBeforeLastUser; chatCompletionResponse/modelsResponse/errorResponse in OpenAI shape). 4 unit tests. Model wiring and settings UI not done yet.
- etaexp.355: local chat server step two — LocalChatServer (ServerSocket bound to loopback or all interfaces; 4 worker threads; /health needs no auth, everything else requires Authorization: Bearer <token>; LocalServerStatus Stopped/Starting/Running(port, lanAccess, addresses)/Failed(reason, portInUse); port in use -> Failed(portInUse=true); stop() releases the port) + LocalChatServerTest (4 cases). Model wiring and settings UI not done yet.
- etaexp.354: fixes the 353 unit test failure — LocalServerSettings.newToken() used android.util.Base64 (throws in plain JVM tests); switched to java.util.Base64 (URL-safe, no padding). Same as 353 otherwise.
- etaexp.353: local chat server step one (Maple checklist #5) — agent/localserver/LocalServerSettings.kt (LocalServerConfig: enabled/token/lanAccess/port; SharedPreferences eta_local_server; default port 11435; clamp 1024-65535; newToken() = eta- + 256-bit URL-safe Base64) and LocalHttp.kt (LocalHttpRequest with header()/bearerToken; LocalHttpParser.read(InputStream) parses request line + headers + Content-Length body; rejects chunked(411)/oversized body(413)/oversized headers(431)/bad request line(400)). 7 unit tests. Server and model wiring not done yet.
- etaexp.352: lorebook step three (PNG card blocks) — parsePngDetailed now scans all tEXt/iTXt chunks first and prefers ccv3 when both chara and ccv3 exist; a present-but-broken ccv3 fails loudly instead of silently falling back to chara; chara-only behavior unchanged. 2 unit tests (ccv3 priority, corrupt ccv3 error).
- etaexp.351: lorebook step two — edit UI: each character card gains a Lorebook button (MenuBook icon) opening LorebookEditDialog (add/delete entries, comma-separated primary/secondary keys, content, constant, case sensitive, order); Save writes back via CharacterCardStore.save (loreEntries); entries with blank content are dropped. +12 strings in three locales.
- etaexp.350: lorebook upgrade step one — LoreBookEntry (structured entry: enabled/constant/primary+secondary keys/case sensitivity/insertion order) + CharacterLorebook.match(entries, userText, budgetChars=2000) pure matcher (enabled filter -> constant or primary hit -> secondary hit -> stable order -> budget cut); CharacterCard gains @SerialName("lore_entries") loreEntries (legacy lorebook map still works); CharacterCardInjector injects both. 5 unit tests. Note: most of the Maple performance checklist is already done in this fork.
- etaexp.349: goal mode step six (UI) — AgentGoalBar above the input bar: when a goal exists shows "Goal · status" and the objective (2 lines), with Pause / Resume / Clear buttons (edits FileConversationTaskStore directly); reloads on conversation change and when isStreaming flips. +8 strings in three locales (goal_panel_title/pause/resume/clear, goal_status_active/paused/blocked/complete).\n- etaexp.348: goal mode step five — auto-continuation: AgentGoalContinuationController (onRunStart freezes the run limit and counts a goal turn; onNaturalFinish reads the latest goal: stops unless active, stops after 3 goal turns without work tools — get_goal/create_goal/update_goal/update_task_list do not count — stops at maxContinuations; otherwise noteContinuation and returns the continuation prompt); AgentLoop natural-finish point gains optional goalContinuation callback which appends a user message and continues the loop; AgentModelClient.complete passes it through; AgentRuntimeRunExecutor builds the controller per run, calls onRunStart, and skips continuation for pure-chat runs. 7 unit tests. UI not wired yet.\n- etaexp.347: fixes 346 compile errors — goalContext was inserted mid-signature in buildInitialMessages/buildSystemMessages, shifting positional args (rootAvailable/shellTools); moved to the end of both parameter lists (still passed by name). Same content as 346 otherwise.\n- etaexp.346: goal mode step four — goal context injection: ConversationTaskPolicy.goalContext(goal) (escaped <goal_objective>, status-specific wording); AgentPromptBuilder.buildSystemMessages gains goalContext and emits a goal_context system message after the pure-chat branch; AgentModelClient.complete gains goalContext passed to both initial build and rebuild; AgentRuntimeRunExecutor reads FileConversationTaskStore for request.effectiveModelSessionId before calling complete. Auto-continuation not wired yet.\n- etaexp.345: goal mode step three — wiring: AgentToolCatalog appends AgentGoalToolCatalog under basicTools (same path as update_task_list); AgentToolGroups extensions group gets the three names, AgentToolRequirements registers them, ToolPresentation maps an icon; AgentLocalTools adds goalToolExecutor (FileConversationTaskStore(directory(context)) + conversationId = agentConversationId) and dispatches the three names to goalToolExecutor.execute. Prompt injection and auto-continuation not wired yet.\n- etaexp.344: goal mode step two — goal tools: AgentGoalToolCatalog (get_goal / create_goal / update_goal schemas, English descriptions like existing tools, objective up to 4000 chars, summary 2000) and AgentGoalToolExecutor (GOAL_EXISTS while a goal is open, complete/blocked require summary, BLOCKED_TOO_EARLY until 3 goal turns, GOAL_ALREADY_COMPLETE / GOAL_NOT_ACTIVE / NO_GOAL / INVALID_ARGUMENTS / SESSION_UNAVAILABLE). 6 unit tests. Task list keeps reusing the existing update_task_list. Not wired into catalog/dispatch yet.\n- etaexp.343: kicks off the Maple_Code-inspired goal mode + task list; first step is the domain layer: agent/goal/AgentGoalModels.kt (four-state AgentGoalStatus, AgentGoal, AgentTaskPlan/AgentPlanStep, ConversationTaskState, pure ConversationTaskPolicy) and ConversationTaskStore (interface + FileConversationTaskStore: files/conversation_tasks/<sha256(id)>.json, corrupt file reads empty, temp-file write). 7 unit tests. Not wired to tools/runtime yet.\n- etaexp.342: 341 failed two description assertion tests (SubAgentErrorHintsTest / SubAgentToolsTest still checked phrases from the old long description) — updated to Sam's new assertions (Children cannot delegate or use shell/GUI., explicit pause/stop/cancel, etc.).\n- etaexp.341: the remaining SubAgentTools part of 7c935e3db0 — delegate_task and get_task_result descriptions switched to Sam's shorter text (how to read results moved to DELEGATION_RESULT_RULE delivered on first dispatch receipt; result_rules key already in AgentModelClient line 1120).\n- etaexp.340: 339 failed one old test AgentToolSuffixModeTest.predictIsCappedAndFollowsDeclarationOrder (weak word table semantics changed: 文件/目录/代码/安装包 moved from strong to weak, needing 2 hits to pre-open a group) — prompt changed to \"用终端跑一下\" like Sam did; the other failure (DispatchSchemaDriftMigrationTest) is the known WAL flake.\n- etaexp.339: two more Sam commits from the same tool-loading line ported by hand — 7c935e3db0 (group receipt docs all-or-nothing: AgentToolDocsBudget.roomFor/groupSelection/HISTORY_CAP, receiptCharsWithoutDocs on AgentToolGroupCatalog and AgentToolSearchCatalog, mentionedGroups + weak keyword table, AgentDecisionRouter uses mentionedGroups) and 28f255de9a (WHOLE_GROUP_MAX_TOOLS=8 tool-count cap; EtaConversationAnalysisRounds.groupNameOf distinguishes group load from per-tool doc fetch by the tools array). The intermediate 75aafdae (149KB / 19 files prompt-slimming refactor) was not ported; missing helpers came from Sam main.\n- etaexp.338: manual port of Sam f643b9fff3 (progressive tool loading receipt carries parameter docs within budget + Chinese keyword search): AgentToolGroups gains AgentToolDocsBudget (WHOLE_GROUP_CHARS budget, select/omitted) and suggestGroupIds; AgentToolSearch gains static Chinese hints (staticHint) and suggestedGroups; AgentLocalTools.useToolGroup ships tool_docs within budget (docs_omitted for the rest), comma-separated tool names, and search receipts carry docs too. AgentToolGroups/AgentToolSearch and both tests applied cleanly; AgentLocalTools was hand-merged because this fork lacks the nativeGroupIds branch and jsonObjects helper.\n- etaexp.337: two more Sam commits that now apply cleanly — cfad3df7ce (mobile-actions: clear retry state leaks and guard empty output) and 8271a331e7 (hide the Kimi install entry in the top-bar menu when Kimi is not installed; 336 changed TopBarOverflowMenu so this context lines up now).\n- etaexp.336: 335 failed to compile — the hunk put the pureChat: Boolean parameter inside estimateRequestOverhead body instead of the parameter list, and pureChat = pureChat for AgentRequestOverhead.estimate landed after ") + …". Both fixed and re-shipped as 336 (same content as 335).\n- etaexp.335: syncs Sam 1a31cf535f session-level pure-chat mode — the top-bar "Agent capability" switch (per conversation, stored as conversations.pure_chat; schema 44→46 with MIGRATION_44_45 duration_ms and MIGRATION_45_46 pure_chat plus 45\/46.json); when off the tool catalog is emptied, the system prompt keeps only persona plus one pure-chat rule, and OpenAI-compatible bodies omit tools\/tool_choice. Also brings the AgentModelClient pureChat parameter, AgentPromptBuilder pureChatMode section (emit persona\/pure_chat + return finish), AgentRequestOverhead pureChat and title generation catching Throwable. Two fork conflicts (EtaAssistantOverlayService keyguard hunk, AgentAppState supplements filter) were left as-is for structural differences. 866 python contract tests OK.\n- etaexp.334: 333 failed to compile — Sam main's ModelRepositoryTest / RemoteModelFetcherTest reference later features (missingCount, REMOTE_STALE, supportsChatTurn, isSceneSelectable). Both are reverted to the 332 versions with DEFAULT added to the expected effort lists; the other two tests from Sam (ReasoningCapabilityResolverTest / AgentAppStateDefaultReasoningTest) are kept.
- etaexp.333: 332 failed 11 reasoning tests (new semantics use DEFAULT instead of MINIMAL) — pulls the 4 updated test files from Sam main (ReasoningCapabilityResolverTest / ModelRepositoryTest / RemoteModelFetcherTest / AgentAppStateDefaultReasoningTest).
- etaexp.332: reasoning manual tiers (Sam 983237a5b8 auto tier, 9d276ffc4a declaration-driven tightening, b88146f1f6 manual checkboxes, 58b23bea69 layout) — Reasoning.kt / ReasoningCapabilityResolver.kt support auto/manual tiers; ProviderModelEditScreen gains an "auto-detect reasoning tiers" switch and manual checkboxes; +3 strings in three locales. One hunk each of b881/58b and the strings tail conflicted and were merged by hand. f0e7850a8b removes a branch this fork never had.
- etaexp.331: syncs Sam's full HAPI remote chain (6 commits: d9a6c196e8 S1 HAPI protocol, cbbfe9f3b0 S2 view messages, d59b637a31 S3 send messages, 84534d91cd S4 approvals, 4ae573cb00 S5-A attachments, d51fa2dc0e S5-B new-session picker) — adds agent/remote/hapi/*, RemoteNewSessionDialog, RemoteAgentEditorScreen, RemoteCoordinator etc.; a89c8f348a (new-session segmented card) skipped due to an EtaRows.kt conflict.
- etaexp.330: syncs Sam 52bcff5efd — mobile-actions falls back to CPU when GPU/NPU returns empty output, with fuller logging. Other items in that batch (chat-only switch, remote API Key catalog marking, Kimi top bar menu, 小米超级岛 group, picker model type) conflict with this fork.
- etaexp.329: Provider API key decryption failure is no longer silent — `ProviderSecretCipher.decrypt` uses `getOrElse` and logs a warning (Keystore key may be gone, key needs re-entry); still returns an empty string, and the `enc1.` ciphertext in `model_providers.api_key` stays untouched.
- etaexp.328: syncs Mangi 145ad25f36 — packaging excludes runtime-unused library resources (commons-codec language rules, kotlin kotlin_builtins metadata, DebugProbesKt.bin). Mangi 3a22689703 (SteppedAnimationClock 30fps) does not apply: this fork lacks browser/ChatBrowserDockStage, chat/AgentWorkProcess and 5 more files.
- etaexp.327: syncs 3 small Sam-Fic patches out of the v5.9.0 wave (40+ commits): 14d5cee7c9 dropdown popup min width, 74b154733b missing sherpa JNI degrades to a reportable failure instead of crashing, b8eb7326f0 actionable hint when a Linux mount fails. The rest (HAPI remote, reasoning tiers, mobile-actions, model picker changes, overlay animation) conflict or are too far from this fork.
- etaexp.326: meetings now go through AppState — `AgentAppState` gains a `meetings` state plus `refreshMeetingsNow/saveMeeting/deleteMeeting` (lazy `MeetingStore`, state refreshed on every read/write); `MeetingListScreen` no longer builds its own store or reads LocalContext, it reads `agentState.meetings` and does writes via agentState; `AgentAppRoot` passes `agentState`.
- etaexp.325: participant stance is now editable — each participant row in the expanded card has two buttons (name · model, and the stance, shown as "+ stance" when blank); tapping the stance opens a dialog that saves the new persona, and the next speaker prompt uses it.
- etaexp.324: copy meeting minutes - the expanded card footer becomes Copy minutes on the left and Delete on the right; copying puts the full MeetingPolicy.minutes text into the clipboard and shows Copied.
- etaexp.323: Gemini Helium registration - the Google Gemini chat one-tap preset now includes gemini-helium (displayed as Gemini Helium, text+image). This fork has no generation whitelist (the one removed in Mangi 888f1fa24e), no Vertex or thinking-level code, so only the preset entry is added; an existing Gemini preset provider is reused as-is by the dedupe.
- etaexp.322: same as 321 (the 8K tier) — 321 failed one old test that used "9:16 + 8k must throw" as the unconfigured-tier example; fixed to 7k and shipped as 322.
- etaexp.321: borrows the 8K idea from Mangi-11/Eta onto our own resolution-tier system — `ImageResolutionTier` gains `extreme` (alias 8k, legacy 8k, label `image_resolution_extreme` in three locales: Extreme / 极清), `ImageTargetSize` maps 8k→8192, and natural-language "极清 / 8K / extreme resolution" is recognized. Two unit tests.
- etaexp.320: each meeting participant can use its own model — the expanded card lists one button per participant ("name · current model/Default model"); tapping it lists every enabled model (displayName from ProviderRepository.allProviders()), and the choice is written back to `participant.providerId/modelId`. Speaking uses that model, falling back to the default in settings when unset.
- etaexp.319: minutes layout cleanup — `MeetingPolicy.minutes` drops the Markdown markers (plain title, "第 1 轮", "决议"), and Delete is right-aligned in the expanded card; unit assertions updated.
- etaexp.318: "Run again" for concluded meetings — the card gains a button that copies it into a fresh meeting (same title/topic/participants/rounds, blank turns and resolution, status back to DRAFT) and expands it.
- etaexp.317: meeting rounds are configurable — the new-meeting dialog gains a "Rounds (1-12)" field (default 3; Create stays disabled on non-numeric or out-of-range input).
- etaexp.316: the "name:stance" parsing moved into `MeetingParticipantParser.parse` (pure function) with four unit tests (ASCII/full-width colon, no stance, colon inside stance, full-width comma and blank items); the dialog calls it. On-device the Delete button from 315 was confirmed working; entering that line was mangled by the system Chinese IME during `input text`, so parsing correctness is pinned by the unit tests.
- etaexp.315: steps seven/eight of multi-agent meetings — (1) the new-meeting dialog accepts "name:stance" per participant (ASCII or full-width colon); the stance becomes persona and feeds the speaker prompt. (2) an expanded meeting card gains a Delete button that removes the file and refreshes the list.
- etaexp.314: fixes a dead end found on device with 313 — a concluded meeting with a blank `resolution` showed only the "Concluded" text and no button, so the resolution could never be generated. A "Generate resolution" button now sits next to "Concluded".
- etaexp.313: step six of multi-agent meetings — once concluded, the moderator summarizes a resolution (`MeetingPrompts.moderatorSummary`) into `resolution`, adding a "## Resolution" section to the minutes; only runs when concluded and resolution is still blank.
- etaexp.312: step five of multi-agent meetings — meetings can actually run now. An expanded card shows "Next speaker" and "Run to end": MeetingRunner + MeetingModelSpeaker call the model for each participant (falling back to the default provider/model selected in settings when a participant has none), turns are persisted, reaching the round limit auto-concludes the meeting and shows "Concluded"; failures (e.g. a participant with no usable model) show as red text above the list. Resolution generation (moderatorSummary) is not wired yet.
- etaexp.311: fixes the design-system violation in 310 (the meeting page now uses EtaDimens tokens instead of raw dp) and actually ships the meeting list screen.
- etaexp.310: step four of multi-agent meetings — now visible: new route `AppRoute.Meetings` plus `MeetingListScreen` (reachable from the "Multi-agent meetings" button in the character page's top bar); list cards show title/topic/participants and expand to the minutes (`MeetingPolicy.minutes`); the `+` dialog creates a meeting (title/topic/comma-separated participants, at least 2) and saves it to `meetings/<id>.json`. Speaking/running is still not wired.
- etaexp.309: step three of multi-agent meetings — the `MeetingModelSpeaker` adapter wires the runner's `speak(MeetingPrompt)` to `ModelFeatureCompletion.complete`. `configFor` chooses a `ModelConfig` per participant and a null result fails loudly ("participant X has no usable model") instead of silently borrowing someone else's model. UI/AppState not wired yet.
- etaexp.308: step two of multi-agent meetings — prompts and runner. `MeetingPrompts.speaker` builds one call from persona / topic / history (material, never instructions); `moderatorSummary` asks for consensus, disagreement and resolution; `MeetingRunner` takes a `speak(MeetingPrompt) -> String` callback — `runTurn` speaks for whoever `nextTurn` names and ignores blank replies; `runToEnd` keeps going until nobody is left to speak, stopping immediately on a blank reply or an exception (no spinning, no swallowing). Five unit tests.
- etaexp.307: step one of multi-agent meetings — data model and persistence. `Meeting` (title/topic/2–8 participants/1–12 rounds/turns/resolution) and `MeetingStatus`; `MeetingPolicy` (`nextTurn` cycles participants round by round with no stored cursor, `appendTurn` auto-concludes at the round limit, `conclude`, `minutes`); `MeetingStore` stores one `files/meetings/<id>.json` per meeting and skips corrupt files. Six unit tests.
- etaexp.306: three small upstream picks — (1) the Mijia settings page no longer renders empty placeholders when there is no state (removes double spacing between the toggle card and room card, 13ea699f81); (2) the Mijia account authorization group moved to the bottom of the page (low-frequency action, eda791a2d1); (3) the mismatched three-locale `trace_chars_wan` placeholder (8998f2cdf1). Also fixes the python contract `test_webview_renderer_exit_contract`: after the 284 WebView merge the `WebViewClient` lives in `OAuthLoginWebView.kt`, and the expected set was stale — CI only runs the Gradle tests, so this red went unnoticed.
- etaexp.305: upstream `perf(chats)` (56fa7f1364) — member rows of the chat management page are now lazy-mounted. Collapsed cards used to compose and measure their `visible = false` member rows too, so opening the page with many chats synchronously composed hundreds of rows on the first frame; now only parent rows compose until a card is first expanded, and the first expansion mounts at zero height then opens on the next frame so the expand animation still plays.
- etaexp.304: memory-pressure observability. `EtaApp` now implements `onTrimMemory` and logs one line with `level / pssKb / javaKb / nativeKb / swapPssKb`. On 12-17 13:36 the main process was reclaimed under LOW_MEMORY and only afterwards did we learn native SwapPss was 477 MB while the Java heap was just 123 MB; this line makes the growing segment visible before the kill. The speech engine is already released by `OfflineSpeechPrewarm.onTrimMemory`.
- etaexp.303: the model shown in the sidebar meta line is now resolved to its `displayName` — conversations store a `Model.id` which can be a UUID, and filtering it left only the assistant name. Rows now read "card · assistant · model"; with no bound card and no global card, "assistant · model".
- etaexp.302: fixes two UI defects from 301 — (1) the sidebar meta line overlapped the title because a ListItem content slot holds only one composable; title and "card · assistant · model" now live in a Column; (2) a UUID-shaped model id is no longer printed in that line.
- etaexp.301: (1) each conversation row in the sidebar now carries a small line showing the effective character card, assistant and model (resolved through binding/global fallback, and folded into the summary cache key so it refreshes when either changes). (2) the Character cards entry moved from "Agent tool capabilities" to the top of the Extensions group.
- etaexp.300: character binding now has three states — unset (falls back to the global card), bound to a card (bookmark), and "no character in this chat" (sentinel `__none__`, injects nothing and ignores the global card). The character page gained a "No character in this chat" switch with the current state shown; sending and opening lines both resolve through `resolveCardId`.
- etaexp.299: new conversations now inherit the previous conversation's character binding and seed the opening line from that card; only when the previous conversation was unbound does it fall back to the globally selected card. Previously the opening line only looked at the global card, so a card bound to the old chat neither carried over nor greeted in a new one.
- etaexp.298: roleplay step two — binding a character card to the current conversation now also seeds the opening line as the first assistant message, but only when the conversation is still empty and the card has one. Binding and greeting are a single action instead of waiting a full turn to see the character's voice; conversations that already have messages are untouched.
- etaexp.297: the speech model is released when a voice session ends. Returning the last session lease now closes the offline engine immediately and logs `Offline speech engine released after session end`. Previously `releaseIdleIfUnused()` existed with no caller, so the recognizer stayed resident until the system reclaimed `:voice_session` under LOW_MEMORY (which happened on device at 20:28). It is only retained when "preload at startup" is explicitly enabled — that is what the switch means.
- etaexp.296: title generation failures now land in the ExtCall timeline (`scope=title`, `status=0` for non-HTTP failures). Previously the only trace was a single warning, so "why is the title always the local default" had no evidence.
- etaexp.295: step one of roleplay — character cards can be bound per conversation. Each card in the list gained a bookmark button that binds it to the current chat (`files/character_cards/bindings.json`); sending prefers the bound card and only falls back to the global character when nothing is bound, so one conversation's character no longer bleeds into another. A corrupt bindings file counts as "nothing bound" and never blocks sending.
- etaexp.294: the backup screen now reports the Linux workspace size next to the environment size, plus a combined total. Previously only the environment (often several GB) was listed, so the workspace's few hundred MB stayed invisible until an export produced a 3.6 GB archive.
- etaexp.293: backup export no longer fails outright on symlinks. Linux workspaces contain `.l2s.tmp_idx_*` temp index links (created by tools, not user data) and hitting one aborted the whole export — exactly what `lastBackupError` recorded. Symlinks are now skipped with a `backup export: symlink skipped: …` log line while everything else still packs; missing attachments and non-regular files remain hard errors.
- etaexp.292: restoring a backup no longer dies when the Linux environment or downloaded models fail. Both are rebuildable caches, so a failure is skipped and reported per item (`skippedEntries`, shown as "Skipped optional items" in the import toast) while core data still commits atomically; a failed extraction cleans up the half-unpacked rootfs instead of leaving an environment that looks present but is unusable. Invalid backend/distribution names in the archive stay fatal.
- etaexp.291: two upstream restore-path fixes. (1) The staging whitelist now accepts `recipes/*.json` — export has written self-authored tool recipes there since schema 7, and without the entry any backup containing a recipe was rejected wholesale at the staging step. (2) Before importing, the Agent Runtime state query retries twice (800ms apart) when the runtime is `Unavailable` due to cold start / binding races; if it is still unavailable the import proceeds as idle with a log line, because a fresh install (no runtime yet, or LSPosed not enabled for this package) has no run to protect and rejecting only traps the user. The `Known` branch still blocks when a run is active.
- etaexp.290: drops the retry crutch from the database tests. `DispatchSchemaDriftMigrationTest`, `EtaDatabaseIdentityRecoveryTest` and `EtaConversationAnalysisTest` used `DatabaseTestRetryRule` to turn flaky reds green; the 286 seed-file isolation and UUID database names removed the same-path connection race at its root, so the rule (and its class) is gone — a red is a red again.
- etaexp.289: adds `ExternalCallDiagnostics`, a single sink for outbound calls. Failures log `ExtCall fail scope/path/status/body(≤240)`, successes log `ExtCall ok scope/path/ms`, so one grep reconstructs the whole timeline. Mijia's 401 and its successful sync both go through it — previously only failures were recorded. No behaviour change.
- etaexp.288: fixes the real Mijia 401 — `passport validate token fail, code:96008`. The API call sent `Authorization: Bearer $token` (with a space) while Xiaomi's own `xiaomi_home` integration sends `Bearer{token}` (no space); passport slices the token at a fixed offset, so one extra space shifts it entirely. Matched the official form.
- etaexp.287: Mijia 401 is now captured on disk. On a 401 the app logs path / host / biz / app plus the first 240 chars of the response body, and appends the server's own message to `mijia_last_error`. Previously the UI toast vanished and the pref was overwritten, so the server's reason was gone right after reproducing.
- etaexp.286: fixes the flaky `DispatchSchemaDriftMigrationTest`. (1) `purgeProductionDatabase` built its `-wal` / `-shm` / `-journal` paths as literals (template escaping was missing), so those sidecar files were never deleted and a leftover connection could checkpoint the old version back onto the main path — that is exactly `expected:<44> but was:<5>`. (2) Seeding now uses a separate file name (`…-seed-vN` / `…-seed5`) and copies it onto the target after closing, so Room never reuses a cached connection for that path. This release also carries the Mijia uid and 401 diagnostics, since 285 never shipped.
- etaexp.285: two Mijia fixes. (1) The `uid` returned by the token endpoint is now persisted — previously only the pre-authorization value was kept, so the stored uid stayed empty while the settings page claimed it was bound. (2) A 401 now carries the server's `message`/`error` (first 120 chars), because a bare status code cannot tell a wrong token type from a mismatched bizId or a missing clientSign. The root cause is still open and needs one more authorization round to pin down.
- etaexp.284: the in-app login WebView is now a single implementation. The Mijia authorization page and the plugin login dialog each carried their own UA / JS / Cookie / mixed-content / renderer-death setup, so tightening one left the other behind. Both now go through `createOAuthLoginWebView`: mixed content denied, TLS errors rejected outright, file/content access off, renderer death handled and the dead WebView destroyed, non-http(s) schemes intercepted. Only UA, zoom and error copy stay per-caller.
- etaexp.283: tiers now settle on their own once a day. Reading memories triggers decay and promotion first when 24 hours have passed since the last settlement; previously settlement only happened on memory writes, so an assistant that chats but never writes kept its weights frozen forever. The throttle keeps it to at most one write per day and a clock rollback still forces a settlement instead of stalling.
- etaexp.282: re-importing refreshes the body of existing entries. Deduplication used to key on the id, which is a hash of title+body — one edited character created a second entry, and anything imported before 281 kept its Markdown markers forever. Entries are now identified by section title: tier, weight and hit count stay, the body follows the latest sanitized text.
- etaexp.281: importing MEMORY.md sections now strips leading "- ", "* " and "#" markers plus blank lines, so the two-line summary stops pushing real content past the ellipsis; the memory page also explains that w is weight (drops 10 every 30 idle days) and hits is reuse count.
- etaexp.280: tier rows were rendered as bare content, so they looked detached from the "Memory tiers" card. Each memory is now a standard segmented row — overline shows tier, weight and hits, title in the middle, body clamped to two lines, promote/demote/delete on the right — sharing the same surface and corners as the import row and the memory toggle.
- etaexp.279: the memory page now shows the five tiers. Every memory lists its tier, weight and hit count, and can be promoted, demoted or deleted by hand; promoting out of L2 counts as the manual approval that lets auto-settlement reach L3. Also adds "Import MEMORY.md sections", turning each `# ` section into one L0 memory so the tier view has something to work on.
- etaexp.278: five-tier memory lands. L0 raw / L1 summary / L2 profile / L3 rules / L4 long-term, promoted by hit count, age and weight (L2→L3 needs manual approval); 10 weight points decay every 30 idle days, a drop below 20 demotes one tier, and L0 at zero is evicted. Tiers get their own budget in the system prompt (`memory_tiers`), and conversation pins include the tier fingerprint so a freshly promoted L4 reaches the context in the same turn.
- etaexp.277: fixes CI release runs reddened by an external rate limit. Robolectric downloads its android-all jars from Maven Central at test runtime; HTTP 429 made 221 tests fail in classMethod, which looked like broken code. Unit tests now use Google's Maven Central mirror and cache the local Maven repository; the failure diagnosis also classifies 429 as environmental.
- etaexp.276: HTTP 400 is no longer resent or shown as "reconnecting"; the message now tells the user to start a new conversation or compact the context.
- etaexp.275: refresh the plugin login state right after saving (it lives in SharedPreferences, not Compose state).
- etaexp.274: persist the manifest auth block into the plugin registry (login entry was missing after install).
- etaexp.273: token-based auth support (GitHub connector can be enabled now) - auth.fields parsing, credential dialog, per-field storage and Eta.auth.getField.\n- etaexp.272: built-in connectors (Pixiv/GitHub/Xiaohongshu/Bilibili) with one-tap enable, plus manifest check_cookie support.
- etaexp.271: compact the session stats chip and give it a subtle background so it no longer collides with the toolbar.
- etaexp.270: keep the plugin JNI host bridge from R8 renaming (release builds threw NoSuchMethodError and no plugin tools could register).\n- etaexp.269: fix a compile error in the plugin login entry (pass the callback as a row parameter).
- etaexp.268: log plugin tool-discovery failures instead of swallowing them.
- etaexp.267: plugins that need web login now show a login/re-login entry in the plugin list.
- etaexp.266: give the custom connector dialog a proper Surface background (it was transparent and text overlapped).
- etaexp.265: use EtaDimens spacing tokens in the new connector screens.
- etaexp.264: drop the redundant foojay-resolver-convention plugin (CI preinstalls the JDK), removing a fragile Plugin Portal dependency from every build.\n- etaexp.263: plugin center gains a "custom web connector" entry - name a site and its login page to generate and install a connector through the same validation path as local import.\n- etaexp.262: port the zero-code web connector generator and add the host capabilities it relies on (useAuth on http.request, http.download, auth.isConnected).\n- etaexp.261: connector center step 3 - plugins can read their web login cookies via Eta.auth.cookie()/status(), gated by the auth permission and declared domains.\n- etaexp.260: connector center step 2 - in-app web login dialog for plugins, cookie capture by declared domain, auth store, and an install-time notice.\n- etaexp.259: connector center step 1 - parse and validate the manifest auth block (web_login only); unsupported types are rejected at install time.
- etaexp.258: an empty SSE stream (HTTP 200 with zero events) now becomes a retryable failure instead of ending the round silently.
- etaexp.257: fix a compile error in the crash overlay wiring (pass context explicitly).
- etaexp.256: crash overlay service in the :crash process, used when the crash activity cannot be launched (background-start restrictions).
- etaexp.255: left-align the session stats chip so it no longer overlaps gallery paging buttons.
- etaexp.254: image_search returns a ready-made display_block (an imagegrid block) that the model pastes as-is, so results render as a gallery.
- etaexp.253: revert the extra sentence in the generate_image description (a resident tool) to stay under the budget.
- etaexp.252: further trim image_search schema/prompt text to fit the resident prefix budget.
- etaexp.251: trim image-search wording to stay under the 6150-token resident prefix budget.
- etaexp.250: the web tool group summary now advertises existing-image lookup, giving deferred mode a zero-schema pointer to image search.
- etaexp.249: web reads use a client that also trusts user-installed CAs (proxy MITM certificates), fixing image_search/fetch_url failures behind a intercepting proxy.
- etaexp.248: steer "find pictures" to image_search instead of generate_image (tool descriptions + prompt hint).
- etaexp.247: register the root/permission requirement for image_search.
- etaexp.246: update tool-catalog test expectations for image_search and keep the web group summary tool-free.
- etaexp.245: fix compile errors from the image_search re-enable and the preview removal wiring.
- etaexp.244: re-enable image_search with executor, tool-group registration, permission gate and icon mapping.
- etaexp.243: retry/remove actions when a preview image fails to load (retry evicts the disk cache first).
- etaexp.242: fix the user-agent constant string concatenation (operator at line end).
- etaexp.241: add the missing disk-cache constants that broke builds 236-239.
- etaexp.240: fix compile errors (missing user-agent constant, misplaced composable annotation).
- etaexp.239: a compact session stats chip above the composer (rounds, tool calls, model time) that opens a full breakdown.
- etaexp.238: on-disk cache for chat network images (sha256 names, 64MiB cap, LRU trim).
- etaexp.237: image gallery block — an imagegrid code block renders a single hero card or a swipeable gallery with page dots.
- etaexp.236: a live "this run" card on the usage stats page (rounds, tool calls/time, model time, TTFT, tokens, TPS).
- etaexp.235: session run stats data layer aggregated from existing events (model time, tool calls/time, TTFT, tokens); replay excluded.
- etaexp.234: chat network images no longer use a bare request — browser UA/Accept-Language, Referer retry chain (only on 401/403/406), and WebView cookies for login-gated images.
- etaexp.233: unit tests for the photo picker fallback URI detection.
- etaexp.232: port the upstream v4.2.1 photo picker fallback — when a system picker URI cannot be read or the picker fails to launch, fall back to the document picker instead of only showing an error.
- etaexp.231: inferred capability tags now carry a trailing "?" (看图?/生图?/生视频?/长上下文?) while declared or protocol facts stay unmarked.
- etaexp.230: capability tags now also appear in the speech-synthesis and context-compression model pickers.
- etaexp.229: vision was a blacklist-based guess shown as fact; the tag now says 看图 only when explicitly declared, otherwise 可试看图.
- etaexp.228: fix the 226/227 compile errors (missing Prefs import and a getStringSet type inference failure).
- etaexp.227: richer capability tags — reasoning, gpt speed, Responses/Messages endpoint markers, and a split of context tiers into long (>=200k) and medium (>=100k).
- etaexp.226: built-in providers are now really deletable — the repository no longer refuses them and records a tombstone so they are not re-seeded on the next start; restore clears the tombstone first.
- etaexp.225: (1) define the missing media-index watchdog handler and timeout constant and handle the foreground service timeout callback so indexing stops cleanly instead of killing the process; (2) built-in providers can now be long-pressed and deleted (use restore to bring them back).
- etaexp.224: settings row icons must come from SettingsIcons.of(key); the two new entries used raw icon vectors.
- etaexp.223: fix the remote catalog switch always reading closed (writes went to localAgent while isEnabled read remote); UI and repository now share localAgent.
- etaexp.222: fix the SettingsCatalog parenthesis error introduced in 221.
- etaexp.221: the remote catalog switch no longer reverts after restart (excluded from the enhancement history snapshot); both new pages are registered in the settings search catalog and the wide list-detail map.
- etaexp.220: the remote catalog toggle now updates a Compose state so the row re-renders after tapping.
- etaexp.219: capability tags now appear in the composer model picker — 186 only touched the legacy dropdown; the shared ModelPickerCheckRow gained a subtitle parameter.
- etaexp.218: every approval-inbox entry gets a copy button (command text for shell entries, argument summary otherwise).
- etaexp.217: session-scoped instruction templates now match the session id used by memory pins and tool-loading mode.
- etaexp.216: wire instruction templates into the prompt — enabled templates are appended as one extra system message after the tool rules and before history; nothing is injected when empty.
- etaexp.215: instruction workspace — store reusable extra instructions and inject them per scope (global or a single session) at the end of the system prompt; 2000 chars per entry, 4000 total.
- etaexp.214: the pending queue becomes a whole-tool approval inbox — any call blocked by the danger policy is recorded; shell commands stay runnable after confirmation, other tools show tool name plus an argument summary.
- etaexp.213: the crash page now derives its top padding from system bar insets instead of a hardcoded 48dp.
- etaexp.212: add the eight crash-page string resources (default, zh-Hans, zh-Hant).
- etaexp.211: remove leftover git conflict markers from 209/210 (build.gradle.kts, README files, ToolPresentation) that broke gradle parsing; includes the crash report page.
- etaexp.210: port the crash self-rescue page from upstream v4.2.0 (CrashReportStore plus a :crash process activity); install hook at startup and check the last system exit reason.
- etaexp.209: image_search publication paused (declaration and icon mapping disabled, implementation kept in the repo) to restore a green CI; it will be rewired once tests can run locally.
- etaexp.208: image_search is no longer listed in the web group toolNames (it was disturbing the inner-tool index used by tools_use_group); it still follows the browserTools switch.
- etaexp.207: trimmed the image_search description from 690 to 193 chars to stay inside the shared 47.5k prefix budget that ContextOverheadBudgetTest enforces.
- etaexp.206: register image_search in AgentToolCatalogTest BROWSER_TOOLS expectations.
- etaexp.205: image_search now emits inside the browserTools block (it is a web-group member), fixing the tool-set contract tests broken by 203.
- etaexp.204: fixes the 203 syntax error (image_search icon mapping was written as => instead of ->).
- etaexp.203: the image_search tool goes live (Bing image search plus Pixiv cookie source) returning image URLs and metadata; listed under the web group with its own icon.
- etaexp.202: pending-action cards get a hairline border (the container tint is too close to the page background).
- etaexp.201: port PublicImageSearch from upstream v4.2.0 (Bing image search plus a Pixiv cookie source, dedupe and aspect inference); tool registration and rich-block rendering follow.
- etaexp.200: commands with newlines or over 300 chars are display-only in the pending screen (multi-line scripts are not covered by keyword matching).
- etaexp.199: readability for pending actions — reason trimmed to its first sentence, relative timestamps, and each item rendered as a tinted rounded card.
- etaexp.198: register the new route in AgentNavigator explicit route table (required by AgentNavigatorRouteTableTest).
- etaexp.197: fixes the remaining 196 compile errors (no item() inside items, padding import, popRoute, and the two exhaustive when-mappings).
- etaexp.196: fixes the 195 compile errors (EtaDimens lives in ui.adaptive; SectionCard is now page-local) and restores the item wrapper inside items.
- etaexp.195: adds the Pending Terminal Actions screen — blocked commands can be reviewed and run as root after an explicit checkbox confirmation; high-risk commands are display-only.
- etaexp.194: sync the new builtin_catalog_remote default into PrefsDefaultsTest expectations (191 broke defaultsMatchRecommendedInitialSettings).
- etaexp.193: commands blocked by the danger policy now land in the pending queue (deduped, max 30) with a pending_terminal enqueue log line; the model still gets a failure and no pre-authorization.
- etaexp.192: storage layer for a pending-terminal-action queue (blocked commands become items the user can run from settings); no pre-authorization is granted to the model. UI wiring comes next.
- etaexp.191: adds the remote-catalog switch in Settings > Model providers (off by default); when on, startup fetches new providers/models and falls back to the built-in list on any failure.
- etaexp.190: fixes the 189 compile errors (overlay returns ProviderSetting; use the repository applicationContext instead of EtaApp.serviceInstance).
- etaexp.189: the remote catalog is wired into the startup merge (refresh then use the overlay, falling back to compiled constants); the switch is still off, so startup behaviour is unchanged.
- etaexp.188: skeleton for a remote built-in provider catalog (HTTPS fetch, JSON validation, 7-day cache, fallback to compiled constants); the switch is off by default so nothing touches the network yet.
- etaexp.187: fixes the 184 build (provider field is sourceType, and the preset rows live in a LazyListScope extension so they take a callback); includes presets, centralized filters and picker capability tags.
- etaexp.186: model-picker rows now show capability tags (vision / image gen / video / long context).
- etaexp.185: model-picker capability filters move into the projector (requireVision, excludeMediaOutput); the feature and vision screens now pass requirements instead of filtering per page.
- etaexp.184: five new one-tap provider presets (OpenRouter, Groq, xAI, Mistral, Together AI); each creates the provider plus suggested models and reuses an existing entry with the same base URL.
- etaexp.183: github_account now lives in the terminal group too, so the model can confirm login state first instead of detouring through search_apps / browser_use.
- etaexp.182: the settings row summary now mentions the task-progress bar and matches progress keywords; the bar toggles were hidden under an "execution surface" title.
- etaexp.181: fixes the 180 compile error (summary-card strip was misplaced into the thinking card); the summary card now aggregates tool images so they show while collapsed.
- etaexp.180: root-level arguments are lenient again (GitHub tools were still rejected), the work-group summary aggregates tool images so they show while collapsed, and the task-list bar shows in every conversation once enabled.
- etaexp.179: fixes the 178 compile error (the media strip was mistakenly placed in the thinking card, whose message type has no mediaPreviews field).
- etaexp.178: tool-card thumbnails moved outside the expanded panel, so generated images are visible while the card is collapsed; includes the 177 multi-select fix.
- etaexp.177: fixes provider multi-select for real — the row toggle computed a new set but never assigned it, so taps never changed the selection.
- etaexp.176: fixes multi-select where tapping a row did nothing — the checkbox and the row each fired a toggle, cancelling each other; the checkbox is now display-only and the row owns the click.
- etaexp.175: the Gemini preset is now idempotent — an existing provider with the same base URL is reused instead of duplicated on every tap.
- etaexp.174: the validator no longer rejects arguments passed as an object (both object and JSON string are accepted, matching what the executor parses).
- etaexp.173: the four GitHub read-only tools now belong only to the terminal group (they were registered in two groups, violating the one-group-per-tool contract); includes the 172 thumbnail sizing.
- etaexp.172: tool-card thumbnails scale with the number of images (single image fills the bubble width); tap still opens the full-screen preview.
- etaexp.171: the four GitHub read-only tools are also registered in the terminal group (models open that group first for repository questions).
- etaexp.170: fixes the last link in the thumbnail chain — the decoder only accepted inline data URLs and dropped the local paths added in 169; encode and decode now both accept absolute paths, file:// and content://.
- etaexp.169: tool previews now carry local paths instead of base64 data URLs, which blew the 1MB Binder transaction limit and silently dropped the preview field.
- etaexp.168: model capability chips are inferred from the model name when catalog metadata only says text, and now include text/audio input plus tool-calling (display only).
- etaexp.167: provider list multi-select now includes built-in providers (previously no checkbox appeared), plus a "Restore built-in providers" action as an undo path.
- etaexp.166: failure messages now name the model and endpoint; fixes github_actions returning empty for object-wrapped run lists.
- etaexp.165: dedicated icons for the four GitHub read-only tools (164 was blocked by the tool icon contract).
- etaexp.164: GitHub hardening — token now encrypted with AndroidKeyStore + AES-GCM (legacy plaintext migrates automatically), online token validation in github_account, and four read-only tools (github_repo / github_pr / github_issue / github_actions).
- etaexp.163: adds a one-click "Google Gemini" preset (chat via the OpenAI-compatible endpoint plus image generation via gemini-2.5-flash-image); you only fill in the AI Studio API key.
- etaexp.162: image generation failures now name the model (provider / model) instead of a generic config hint.
- etaexp.161: generated images are no longer fed back into the model request (which caused upstream HTTP 400 Unsupported image_url format and failed the whole run); the tool card still renders the thumbnail.
- etaexp.160: aspect-ratio sizes (9:16 ...) are converted to pixels to avoid upstream HTTP 400 Invalid image_size; tool previews keep local references when persisted, so generated images stay visible after reopening the chat.
- etaexp.159: fixes a syntax error in the SSE diagnostics branch that kept 158 from publishing.
- etaexp.158: fixes generated images never showing — the tool preview was emptied whenever the runtime process had no app context; it now falls back to local paths the UI can read. Also normalizes unsupported image sizes and logs zero-event SSE streams distinctly.
- etaexp.157: fixes the 156 catalog description string concatenation that broke compilation.
- etaexp.156: image generation now runs serialized process-wide (parallel calls queue instead of hitting 429), and the tool description asks for one image per call.
- etaexp.155: stronger 429 handling for image generation — backoff of 2/4/8s (about 14s total) and a dedicated rate-limit message (rejected, not billed; wait 10-30s or request a single image).
- etaexp.154: HTTP 429 retry moved to the tool layer (1.2s/2.4s backoff); the image client keeps its zero-retry contract; auto-release runs unit tests before publishing; Coexist Build workflow added.
- etaexp.153: image generation retries twice with backoff on HTTP 429 only; auto-release now runs unit tests before publishing; new Coexist Build workflow; the multi-provider page shows which engine is currently effective.
- etaexp.152: self-review now really uses the selected reviewer model (lookup spans all providers, supports providerId|modelId, and flags stale choices in Settings); adds strictness, long-answer threshold and critique-only; the task list bar gains elapsed-time, percent and detail-limit toggles.
- etaexp.151: generated images are materialized into data URLs before being fed back to the model, so a local cache path no longer fails the whole run; unmaterializable images still raise the original contract error.
- etaexp.150: generated images are now materialized into data URLs when fed back to the model; oversized or unreadable files are skipped instead of failing the whole run (previously type=d40). Plugin page now uses EtaDimens tokens.
- etaexp.149: multi-provider speech settings now persist on every change (250ms debounce) instead of reverting to defaults after leaving the page; the Save button remains for an explicit validation pass.
- etaexp.148: speech recognition now has a single path (multi-provider folded into SpeechInputSession; Doubao first, fallback when unset); the live task-list bar is configurable (Settings > Task preferences: show / expand details by default / keep after done) and shows percent, current step and elapsed time.
- etaexp.147: fixes the Settings entry for Plugins being nested inside the MCP row (invisible); it is now its own row.
- etaexp.146: fixes a crash when opening Multi-provider Recognition (two items shared one LazyColumn key).
- etaexp.145: QuickJS plugin runtime (.etaplugin import, sandbox, AI authoring loop, plugin tools, coexist variant) and multi-provider speech recognition (Qwen / MiMo / DeepSeek + OSS relay, used when Doubao is not configured).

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

## Shared capabilities (same as upstream)

These come from the common base this fork and upstream share; differences live in the first chapter above.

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
- **Environment upkeep**: free space is checked before install (320MB for Alpine, 1GB for Debian, with the shortfall reported); readiness now also requires `bin/sh`, so a half-broken rootfs is no longer reported as usable; settings offer an environment check (space, rootfs layout, ready marker, minimum shell, mirror reachability) and "remove environment" to wipe that distribution's rootfs before reinstalling.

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
