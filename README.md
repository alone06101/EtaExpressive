<h1 align="center">EtaExpressive</h1>

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="EtaExpressive" width="112">
</p>

<p align="center">
  <b>简体中文</b> · <a href="README_EN.md">English</a>
</p>

<p align="center">
  <a href="https://github.com/alone06101/EtaExpressive/releases"><img src="https://img.shields.io/github/downloads/alone06101/EtaExpressive/total?logo=github&label=%E4%B8%8B%E8%BD%BD%E9%87%8F&color=1677FF" alt="下载量"></a>
  <a href="https://github.com/alone06101/EtaExpressive/stargazers"><img src="https://img.shields.io/github/stars/alone06101/EtaExpressive?logo=github&label=Stars&color=1677FF" alt="Stars"></a>
  <img src="https://img.shields.io/badge/minSdk-34-3DDC84?logo=android&logoColor=white" alt="minSdk 34">
  <img src="https://img.shields.io/badge/Kotlin-2.4.20-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.4.20">
  <img src="https://img.shields.io/badge/AGP-9.4.0-3DDC84?logo=android&logoColor=white" alt="AGP 9.4.0">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-1677FF" alt="GPL-3.0"></a>
</p>

## 与上游的不同点

以 [Sam-Fic/EtaExpressive](https://github.com/Sam-Fic/EtaExpressive) 为上游、[Mangi-11/Eta](https://github.com/Mangi-11/Eta) 为源头，本仓库的差异按能力域分组如下。已知回退项已从清单移除；逐条原文见 [完整改动清单](docs/fork-changes.md)，实现细节见 [Releases](https://github.com/alone06101/EtaExpressive/releases) 与 [提交历史](https://github.com/alone06101/EtaExpressive/commits/main)。

### AI 与模型

- **能力协助**：首选模型缺少本轮所需能力时，按可配置顺序临时交给其他提供商完成这一轮，下一轮自动回到首选。覆盖视觉输入、视频输入、图像输出、视频输出、工具调用、上下文窗口六个维度；判定保守——普通对话不触发，首选自身没配密钥不接管，窗口协助只在实测顶到 90% 时介入。
- **提示词链路**：恢复「AI 服务提供商」页的系统提示词入口；助手人格页新增「跟随服务商」开关（默认开）；新增唯一合流点 AssistantPrompt.runtimeBase，优先级为「服务商提示词（跟随时）→ 助手人格 → 内置默认」。
- **答复自查**：A 先答，B 挑出疑点 / 漏洞 / 补足 / 建议，A 再整理终稿并替换首答；可指定审查模型或从同提供商随机挑；触发策略可选「每一轮 / 仅长答复 / 仅手动」；只对你自己手打的一轮生效，定时任务与子代理不触发；日志在 files/self_review.log。
- **语音播报**：多引擎朗读（OpenAI / xAI / Gemini / MiniMax / 通义 / 小米 MiMo / 豆包 / CosyVoice / MOSS / ElevenLabs），Gemini 走 responseModalities=AUDIO、MiniMax 走 t2a_v2（hex 流式），两家都内置音色候选；Gemini 在 Vertex 上自动切换 Bearer 鉴权。
- **默认思考深度**：可选择新会话的初始档位，并修掉「关掉默认思考后对话内手选 high / max 也点不动」。
- **上下文长度快捷档**：模型编辑页的上下文输入框下方提供 32K / 128K / 200K / 512K / 1M 一键填数，点一下即填入并高亮，仍可继续手改。
- **隐藏推理块**：默认不显示聊天尾部的推理块，需要时在设置里打开（只影响显示，不影响上下文）。
- **省 token 工具档**：按任务收窄可用本地工具（全部 / 纯聊天 / 代码排障 / 手机操作），按「服务商 + 模型」分别记忆，只收窄不放宽。
- **模型页稳定化与目录**：模型行整块承载避免回收闪退；模型用途标签（文本 / 生图 / 生视频 / 语音 / 看图 / 看视频）；随包携带 models.dev 快照补种模型，按 modelId 只增不改；目录导入支持 data / models / 纯数组三种容器。

### 生图

- **七个渠道**：OpenAI 兼容、xAI Grok、火山 Seedream、硅基流动、Gemini AI Studio、阿里 Qwen-Image、Vertex AI，通过 eta_image_config 的 endpoint 切换（默认 / gemini_generate_content / qwen_multimodal / vertex_generate_content）。
- **模型主动出图**：新增 generate_image 工具，结果直接显示在聊天里，可全屏、保存到相册、分享。工具与界面「图片」按钮都会自动挑一个真正能生图的模型（不拿会话模型硬打生图端点），并按渠道补 endpoint；一个都没有时明确提示该配什么，而不是返回 404。
- **本地画廊**：设置 → 扩展 → 图片画廊，网格缩略图按生成日期分组（今天 / 昨天 / 具体日期），只列模型生成过的图片（用户上传的附件不入内）；点开全屏预览，长按删除。生成图存在应用私有目录（filesDir），**重启或清缓存都不会丢**；旧版留在缓存里的图首次启动自动迁移。历史消息若还指着旧缓存路径，会按文件名回退到持久目录同名文件，不会破图。
- 配置示例见 [生图渠道说明](docs/ai-image-channels.md) 与 [Vertex 接入](docs/vertex-ai-via-openai-compat.md)。

### 会话、备份与数据

- **会话副本**：侧栏长按克隆出独立会话，含全部消息、附件与模型历史，标题加「副本」后缀，重复克隆不叠加。
- **分析文件导入导出**：导入前按体积与条数设闸门（64MB / 10 万条 / 单条 16M 字符）；导出「原始模型 I/O」时做凭据脱敏；模型历史编码失败降级为不带 checkpoint；完成后可选「沿用导出时的模型与助手」或「使用当前的」。
- **导入历史自洽化**：孤立 tool 行或悬空 tool_calls 会让上游以 400 拒收，导入前统一丢弃孤立行、清空悬空声明并保留正文。
- **运行恢复锁兜底**：启动恢复、恢复泵、递归重泵三条路径加超时与 60 秒看门狗，恢复卡住时强制释放，导入导出与备份恢复不会被「正在恢复上次运行」永久挡住。
- **WebDAV 云端备份**：Basic Auth，密码用 AndroidKeyStore 的 AES-GCM 硬件加密；支持每天 / 每周自动备份与云端逐条恢复；失败按 15 分钟窗口重试。
- **备份覆盖定时任务**：完整备份写入定时任务快照，恢复时在事务提交后原子写回并重排闹钟；确认框明确「整体替换而非合并」。
- **会话级记忆快照**：记忆按会话缓存（revision + 窗口），未被外部改动时沿用首次快照，避免每轮重建系统前缀把长会话缓存作废。
- **压缩标记按内容对齐**：不再靠「倒数第 N 条用户消息」定位，改按保留下来的用户消息内容逆序对齐。
- **长工具输出改为存档回查**：超过 8192 字符只留头 8000 / 尾 2000，完整原文进压缩存档，提示模型用 read_compacted_history 读回，而不是重跑一遍命令。

### 定时任务

- 按「每天 / 工作日 / 固定间隔 / Cron」触发，后台执行提示词；三种交付方式（总是通知 / 有变化才通知 / 静默）；单次超时 120 秒，连续失败自动熔断。
- 详情页列出每次运行的状态、触发来源与结论，可「立即试跑」；执行器在 logcat 以 ScheduledTask 标签埋点，诊断日志写 files/scheduled_run.log。
- 编辑页补齐免打扰时段、能力裁剪（浏览器 / 终端 / 设备 / GUI）、漏跑策略与备注；任务列表支持搜索与「加载更多」分页。
- 可靠性引导：任务列表顶部检测通知权限、精确闹钟、电池优化白名单，缺哪项给一键跳转。

### 角色卡

- 支持酒馆 v2 卡片（JSON 与 PNG 内嵌 chara）解析、导入与本地存储；PNG 的 tEXt 与 iTXt 两种块都认（酒馆新版用 iTXt），JSON 兼容 UTF-8 BOM。导入失败会说明原因（没找到 chara 块 / chara 解析失败 / 不是角色卡 / 文件为空），纯文本人设会直接提示该贴到助手人格里。
- 选定角色后，人设 / 性格 / 场景 / 示例对话 / 系统要求作为设定块拼在提问前；世界书按关键字命中才注入；新建会话时开场白成为第一条助手消息。
- 设置 → 角色卡 可导入 PNG / JSON、选用或停用、删除，也能导出为 JSON。

### 系统与交互

- **HyperOS 电源键去重**：同一次长按只唤起一次；开机助理被超级小爱覆写时按当前托管目标校正（移植自上游 Mangi-11 的 0b7095345）。
- **公式处理**：修掉 CRLF 文档里代码围栏未闭合导致的游标越界崩溃（同步上游 71a3e9cdd）；块公式与 latex / tex 代码块用 RaTeX 渲染，颜色跟随正文、过宽等比缩小。
- **通知监听自愈**：系统在授权前拒绝读取活动通知时降级为「这次不加载历史」，不再打崩进程被反复拉起。
- **顶栏模糊可选**：外观设置里在高斯与渐进两档之间切换。
- **浏览器地址栏**：独立一行，点按进入编辑（URI 键盘、回车导航、取消），右侧后退 / 前进 / 刷新；纯域名自动补 https://，其余按搜索处理。
- **M3E 界面**：对话气泡、卡片、按钮与转场参考 Material Design 3 Expressive 重做，页面转场由 miuix NavDisplay 承担。

### 工具与扩展

- **MCP 不再静默截断**：工具上限 128→512、分页 8→24，新增 512KB 目录字符预算；超限提示「可能不全」，游标不推进时立即收手。
- **MCP 自主配置与本地 Skill 安装**：Agent 可通过工具自行增删改查 MCP 服务器与工具，也能安装手机本地目录里的 Skill，下一轮生效。
- **GitHub 登录与终端凭据同步**：设备码登录后把凭据写进 Linux 环境的 .git-credentials、.gitconfig 与 gh hosts.yml，终端里 git / gh 直接可用。
- **场景预设**：内置七套（默认 / 简洁 / 编码 / 生活 / 研究 / 严谨 / 技术），助手编辑页可一键套进人格；assets 里是纯 JSON，可自行增删。

### 构建与质量

- **编译前静态预检**（tools/preflight.py）：检查 DAO 注解、注释被拆开、图标与 withContext 漏 import、直接实例化进度指示器、跨包符号未 import、@Query 的 :name 与参数一致、三语 key 齐全，以及**改了 versionName 却没同步改 README**。几十秒失败，不必等一轮 22 分钟构建。
- **Linux 环境维护**：安装前检查可用空间（Alpine 320MB / Debian 1GB），就绪判定对 merged-usr 布局保守回退，设置里提供「环境体检」（空间 / rootfs 结构 / 就绪标记 / 最小 shell / 镜像可达，逐项写日志）、「安装软件包」（输入包名走当前发行版的包管理器，包名白名单）与「删除环境」（只删当前发行版；遇到符号链接只断链；root 解包的 chroot 目录走 root 删除）。
- **富格式渲染**：代码块语法高亮（注释 / 字符串 / 数字 / 关键字 / 类型名，8 种语言）；多图九宫格（2 并排 / 3 一行 / 4 张 2×2 / 5–9 张 3 列）；`chart` 代码块渲染原生图表（折线 / 柱状 / 环形）；`mermaid` 走内置离线引擎出图（禁网络，点开全屏双指缩放）；`form` 代码块生成可勾选填写并回传模型的表单；`document` 代码块生成可编辑文档卡（弹窗编辑 + 导出 Markdown）。
- **实时任务清单**：`update_task_list` 工具让模型上报多步进度，输入框正上方显示可折叠的完成数/进度条/当前步骤，运行结束自动收起。
- **折线游标**：折线图支持按住/拖动查看该点读数。
- **选择时弹选项窗**（设置 → 模型功能，默认关）：开启后遇到互斥选择时先弹选项窗让用户点选，只影响默认倾向。
- **Linux 工具链扩充**：新增 Go、Rust、JDK 21 与 adb client 四个工具档（各自带就绪标记），adb client 让手机可以当调试主机。
- **ADB 能力**：「ADB 网络调试」可一键开启/关闭本机 5555 调试端口（需 Root；**开启后会检查端口是否真的在监听，不监听就明确报错而不是假装成功**，开启期间请记得关闭）；模型侧的 adb 工具（扩展组，默认关）支持 devices / connect / disconnect / shell / install / logcat，参数走白名单校验。
- **设计系统执法 R1–R9**：ui/screens 下含 Compose 的页面必须引用 EtaDimens；另有颜色字面量、图标来源、空态容器等规则，历史债用白名单钉住，新页面必须通过。
- **崩溃诊断**：崩溃时把版本、机型、线程、场景、完整栈与最近 200 条日志写进 eta-crash.log 并随诊断包导出；Release 附 mapping.txt，tools/retrace.sh 可还原混淆栈。
- **测试稳定性**：DatabaseTestRetryRule 对共用 Robolectric 目录的用例做确定性重试，只有持续失败才变红。
- **CI 与发版规矩**：pr-check 跑 lintDebug、5878 个单测、assembleDebug 与 Room schema 闸门；auto-release 只在「本次提交改了 versionName」时发版，且 **versionName 与 README 必须同一次提交**，漏发用 gh workflow run auto-release.yml --ref main 补。

Release 标签形如 v5.7.6-etaexp.NNN。当前最新：**v5.7.6-etaexp.472**。

- 本版（etaexp.472）：划卡杀进程后自动续跑——进程被系统清理（小米划卡 SwipeUpClean 等）后重启，恢复流程 `recoverRuntimeRuns()` 把 `plan.interrupted` 的 checkpoint 用 `restoreCheckpointTrace(interrupted=true)` 还原后，新增把该会话记进 `autoResumeConversations`，随后 `scheduleAutoResumeInterrupted(conversationId)` 等 provider 列表就绪（最多 15s）后调用 `autoResumeInterruptedConversation()`：校验最后一条仍是 Interrupted 通知、会话未流式未暂停，走与「继续」同一条 `RESUME_AFTER_COMPRESS_PROMPT`（SEAMLESS_CONTINUE_PROMPT）续写通路自动开新轮；三套 strings 的 `system_notice_interrupted` 文案同步为「任务被系统中断。已保留部分输出，正在尝试自动续跑（若没有续跑请手动继续）」。

- 本版（etaexp.471）：修 470 的单测红——`DesignSystemRulesTest.leading icons stay consistent inside a settings group`：保活新加的两行 `EtaClickableRow` 没传 `leading`，同组其它行都有图标（规则 §2.15/R7 要求整组全有或全无）；两行都补上 `leading = { PreferenceIcon(icon = SettingsIcons.of(SettingsKeys.KEEP_ALIVE)) }`。另：470 那次 run 的首跑在 `DispatchSchemaDriftMigrationTest` 上偶发身份哈希不符（重跑即过，属历史已知 flaky，与本版无关）。功能同 468。

- 本版（etaexp.470）：修 469 的编译错——`KeepAliveRestartReceiver.onReceive` 里 `intent?.action ?: return` 不会把 `intent` 智能转成非空，新加的 `intent.getIntExtra(...)` 编译不过；改成 `intent?.getIntExtra(EtaKeepAlive.EXTRA_ATTEMPT, 0) ?: 0`。功能同 468/469（保活加强）。

- 本版（etaexp.469）：修 468 的 XML 转义——英文 `keep_alive_autostart_title` 写成 `Autostart & background`（裸 `&` 让 aapt2 解析失败、单元测试步直接红），改成 `Autostart and background`；功能同 468。

- 本版（etaexp.468）：后台保活加强（向「划卡不杀」靠拢）——`EtaKeepAliveService.onTaskRemoved` 先当场 `start()` 续一次再排 5 秒补拉闹钟；`scheduleRestart` 在 `canScheduleExactAlarms()` 为真时用 `setExactAndAllowWhileIdle`、否则 `setAndAllowWhileIdle` 并带重试计数；`KeepAliveRestartReceiver` 收到 `ACTION_RESTART` 后再排最多 2 次 15 秒重试（重试阶梯）；manifest 给保活服务加 `stopWithTask=false`；`applyRootWhitelist` 扩到三条（`dumpsys deviceidle whitelist +pkg`、`cmd appops set pkg RUN_ANY_IN_BACKGROUND allow`、`am set-standby-bucket pkg active`）；设置页保活开关开启后多两行：「自启动与后台运行」（MIUI 自启动管理 `com.miui.permcenter.autostart.AutoStartManagementActivity` → `miui.intent.action.OP_AUTO_START` → 应用详情，`EtaKeepAlive.openAutoStartSettings`）与「忽略电池优化」（按 `isIgnoringBatteryOptimizations` 显示已授权／未授权，点击走 `ScheduledTaskHealthChecker.batteryOptimizationIntent`）；三套 strings 各加 5 条 `keep_alive_autostart_*`／`keep_alive_battery_*`。

- 本版（etaexp.467）：自动压缩状态可见——上下文压缩设置页在「自动压缩上下文」开关下新增只读状态行：①开关态（开启：达到窗口 80% 时自动压缩，不弹窗／关闭：超限时弹出选择）；②最近一次压缩时间与类型（`AgentAppState.applyRuntimeCompactedHistory` 应用摘要／工具回执修剪时写 `agent_last_compact_at` + `agent_last_compact_kind`=summary/pruning）；③最近实测占用（`UsageReceived` 真回执写 `agent_last_context_tokens` + `agent_last_context_window`，行内显示「x / y tokens（窗口 z）」，y 为窗口 × 80% 阈值）；三套 strings 各加 8 条 `ui_auto_compress_status_*`。

- 本版（etaexp.466）：修 465 的编译错——新单测 `LspHookLogTest` 的日志样例里把 `I/LSPosedLogDaemon` 写成 `I\/LSPosedLogDaemon`（Kotlin 非法转义），整包编译不过；改成 `I/LSPosedLogDaemon`。功能同 465（`LspHookLog.parse` 新增 `lookups` 数组，`lsp_hook hook_log` 与 MCP `lsp_hook_log` 直接返回）。

- 本版（etaexp.465）：`lookup` 结果结构化读回——`LspHookLog.parse()` 新增 `lookups` 数组：解析模块日志里的 `lookup <类>: methods=N fields=M filter=...` 头与随后的 `  m 方法(参数) -> 返回类型` / `  f 字段类型 字段名` 行，按类聚合为 `{package,class,filter,methods[],fields[]}`；`lsp_hook hook_log` 的 `parsed` 与 MCP `lsp_hook_log` 直接返回，不用再 grep 日志；单测 `LspHookLogTest.parses lookup class members from real log lines`。

- 本版（etaexp.464）：MCP 面补齐——`POST /mcp` 的工具从 3 个扩到 15 个：新增 `lsp_rules_add` / `lsp_rules_remove` / `lsp_rules_restore`、`lsp_scripts_get` / `lsp_scripts_set` / `lsp_scripts_remove`、`lsp_scope_list` / `lsp_scope_add` / `lsp_scope_remove`、`lsp_hook_log`、`lsp_status`、`lsp_restart_app`；这些工具经 `LocalMcpRouter.lspHookAction()` 复用 `AgentLspHookTools` 的同一套实现（root 走 `BoundedRootCommandExecutor`），`LocalChatServerManager.start()` 先 `LocalMcpRouter.attach(context)` 把 Application context 交给路由器。

- 本版（etaexp.463）：本地 HTTP 服务新增最小 MCP 端点 `POST /mcp`（stateless Streamable HTTP、JSON 响应、沿用 `Authorization: Bearer <token>`）；`agent/localserver/LocalMcpRouter.kt` 提供 `initialize` / `notifications/*`(202) / `tools/list` / `tools/call` 四个方法，暴露 3 个工具：`lsp_rules_get`、`lsp_rules_validate`、`lsp_rules_set`（整组替换并推 RemotePreferences、先快照到历史）；`LocalChatRouter` 把 `/mcp` 交给它；`LocalChatServer` 的 HTTP 原因词补 202/405。

- 本版（etaexp.462）：修 461 的启动补装挂点——真机日志 `启动补装：找不到 Application.attachBaseContext`：`attachBaseContext(Context)` 声明在 `ContextWrapper`（Application 继承它），`Application.getDeclaredMethod` 拿不到；改为先取 `ContextWrapper.attachBaseContext(Context)`，拿不到退回 `Application.onCreate()`，并打 `启动补装：挂点 <类>.<方法>`；仍找不到才写 `启动补装：找不到 attachBaseContext/onCreate，跳过`。

- 本版（etaexp.461）：动态规则加「启动阶段补装」——`ModuleMain.installDynamicHooks` 拿到安装报告后若 `missingCount>0`（packageReady 时目标类/方法还没加载到），就临时挂一次 `Application.attachBaseContext(Context)`（Application 创建完成前最后一步），在应用启动时再 `reloadDynamicHooks(install=false)` 装一遍，补上晚加载的类，挂完立刻 `unhook()` 这条临时 hook；日志打 `[Dynamic] 启动补装：N 条规则待 Application 启动时重试`。

- 本版（etaexp.460）：修 `lsp_hook rules_add` 的包裹对象漏洞——传 `{"rules":[...]}` 时原先把整个包裹当一条规则写进本地并推给目标进程（`rules_get` 里留下无法解析的垃圾项）；现在 `on.has("rules")` 直接返回 `INVALID_ARGUMENT`（提示批量用 `rules_set`），新增 `DynamicHookRuleParser.parseSingle(raw)` 校验单条规则（拒包裹、拒缺 method 的非 lookup、拒非法 action），合并前把现有规则里的坏条目过滤掉，合并后校验 `parsed.size == array.length()`；单测 `parseSingle rejects wrapper object and malformed rules`。

- 本版（etaexp.459）：动态规则新增 `lookup` 动作——不用 jadx 也能在目标进程里枚举某个类的方法/字段清单：`DynamicHookAction.LOOKUP` 只读类（`method` 可留空或 `*`，`value` 可选名字正则过滤），`DynamicRuleHooks.lookupClass()` 把 `declaredMethods`（≤80 条，带参数与返回类型）与 `declaredFields`（≤40 条）写进模块日志，规则状态记 `skipped` 不挂 hook；`DynamicHookRuleParser` 放行 lookup 的空 method，`DynamicHookRulesDialog` 的 `effectSummary`/`actionLabel` 与 `lsp_hook rules_validate` 的必填 value 白名单同步；单测 `DynamicHookRuleParserTest.lookup accepts wildcard or empty method and optional regex value`。

- 本版（etaexp.457）：修 456 的单测——`AgentCompressionPolicyTest.missingSummaryWindowInheritsChildButMissingChildWindowDoesNotInventLimit` 断言无窗口时 `enabled=false`（AgentCompressionPolicyTest.kt:37），改为 `missingSummaryWindowInheritsChildAndMissingChildWindowUsesDefaultFallback`：`preference=null, child=true` 与 `contextWindow=0, preference=true` 都 enabled 且 `contextWindow = CompactPolicy.Disabled.contextWindow`（128000），只有显式 `preference=false` 才 disabled。功能同 456。

- 本版（etaexp.456）：自动压缩开关不再被「模型没填上下文窗口」卡死——`AgentContextCompactor.autoCompressEnabled(preferenceEnabled)` 改为只看开关，`AgentCompressionPolicy.create()` 在 `config.contextWindow` 为空时用 `CompactPolicy.Disabled.contextWindow`（128000）兜底作为 `effectiveWindow` 和 summary 窗口；原来窗口为空时 `compactPolicy.enabled=false` 导致日志 122 条 `auto_compact reason=disabled`、开关形同虚设。单测 `autoCompressRequiresConfiguredContextWindow` 改为 `autoCompressFollowsSwitchNotWindow`。

- 本版（etaexp.455）：上下文弹窗与自动压缩开关联动——`AgentLoop.tryBudgetCompaction()` 新增 `autoCoversStorage`：自动压缩开启（设置里开了且模型窗口有效）时，本机存储字符超线（`storedHistoryChars() > persistenceCharLimit()`）也直接走自动压缩，压完不弹窗；自动压缩关闭时该压力仍在硬线守卫外，照旧落 `ContextCompacted(blocked = true)` 弹窗等人工选；自动压缩开启但一次压不动（无完整可压单元／压缩模型缺失）时仍弹窗并带原因；门槛抽成顶层 `shouldRunBudgetCompaction()`，新增 `BudgetCompactionGateTest` 7 例（含 `autoOffNeverRunsWithoutManualAttempt`：关自动压缩时连 overflow／硬线都不自动压）；`AgentAutomaticCompactionTest` 里两条存储压力用例改为 `enabled = false`（自动压缩关闭才弹窗），并新增 `localPersistenceOverLimitCompactsSilentlyWhenAutoCompressionIsOn`（开启时静默压缩、无 blocked 事件）。

- 本版（etaexp.452）：上下文弹窗再加一个出口「交接任务到新会话」（tertiaryContainer）——`AgentAppState.handoffConversationToNewSession()` 先 `captureStopRequest()`+`stopMainReply` 停掉在跑的 run，再 `createConversation()`，标题写「原标题（交接）」（新 key `conversation_handoff_title`），输入框预填 `conversation_handoff_prompt`（原会话末尾最多 6 条 user/assistant 消息、单条截 700 字、总计 ≤3600 字的摘录），原会话保持暂停，新会话不继承旧历史；弹窗回调 `onHandoffToNewSession` 在 `AgentAppRoot` 接入；三套 strings 各加 `context_budget_handoff`\/`context_budget_handoff_summary`\/`conversation_handoff_title`\/`conversation_handoff_prompt` 四条。

- 本版（etaexp.451）：上下文弹窗扩展——`ContextBudgetPromptDialog` 三选变五选：保留「仅本次压缩」（主色）、「先停在这里」、「结束任务」，新增「换更大窗口模型」（secondaryContainer，`pushRoute(AppRoute.ModelProviders)`）与「压缩设置」（surfaceContainerHigh，`pushRoute(AppRoute.ContextCompression)`）；`ContextBudgetChoices` 接两个新回调并在 `AgentAppRoot` 调用点接上导航；中\/英\/繁三套 strings 各加 `context_budget_model`、`context_budget_model_summary`、`context_budget_settings`、`context_budget_settings_summary` 四条。

- 本版（etaexp.450）：修 449 的编译红——`DynamicHookRulesDialog.kt` 两处 `when (rule.action)`（`effectSummary` 616 行、`actionLabel` 631 行）没盖住新枚举值，`compileDebugKotlin` 报 `'when' expression must be exhaustive. Add the 'SKIP_ORIGINAL', 'REPLACE_ARGS' branches`；补上两个分支（效果摘要：跳过原方法\/按数组改参；动作标签：跳过原方法\/改写入参）。功能同 449：`skip_original` + `replace_args` 动作、`scope_add\/scope_remove` 的 `backend`（auto\/app_process\/sqlite3）与随包 sqlite3 B 路线、`LspSqliteBackend` 及 5 例单测、schema backend enum 与规则解析 3 例。

- 本版（etaexp.449）：M2 三问全都要——①动态规则引擎补两个动作：`skip_original`（跳过原方法，不调原实现；value 缺省按返回类型给 0\/false\/null，给了就按返回类型 coerce）与 `replace_args`（按入参下标改参后继续原方法；value 是 JSON 数组，`null`=该位不改、`"@类#字段"`=静态字段值、其余按形参类型 coerce）；`rules_validate` 同步校验 replace_args 的数组形态。②`scope_add`\/`scope_remove` 新增 `backend` 参数（`auto`\/`app_process`\/`sqlite3`）：路线 A = `LspLsposedCli` 的 app_process 直写（首选）；路线 B = 随包携带 Termux 3.55.0 的 aarch64 `sqlite3` + 5 个依赖库（assets\/lsp\/sqlite\/，6 个文件钉死 SHA-256，首次使用解到 filesDir 后校验再执行，直接对 `modules_config.db` 跑 SQL，写后读回 scope 列表），auto 先 A 失败退 B。③新增 `LspSqliteBackend` 与 `LspSqliteBackendTest` 5 例，`AgentLspHookSchemaTest` 补 backend enum 1 例，`DynamicHookRuleParserTest` 补 skip_original \/ replace_args 3 例。

- 本版（etaexp.448）：修 447 真机实测抓到的 schema 闸门——`lsp_hook` 的 `status`/`logs`/`hook_log` 在 `AgentLspHookTools.lspHook` 里已接分支，但 `AgentDeviceToolCatalog` 的 `action` enum 还停在 14 个旧值、也没声明 `lines`，调用在参数校验层就被 `INVALID_ARGUMENT: arguments.action 不在允许值集合中` 挡死（在 447 上实测 `lsp_hook hook_log` 得到的就是这条）。修法：enum 补 `status`/`logs`/`hook_log`，`properties` 补 `lines`（integer 20–2000，默认 400），描述补只读探测说明；新增 `AgentLspHookSchemaTest` 3 例钉住 enum 清单、lines 上下界与描述关键词。
- 本版（etaexp.447）：修掉 446 那次 CI 的单测红——失败点不是 `LspHookLogTest`（2 例 PASSED），而是 `DispatchSchemaDriftMigrationTest.productionBuilderMigratesVersion38WithoutWipingAnything`：v38 种子库升到现行 schema 后 `conv-keep` 行查不到（schema 版本、identity hash、两列与 `dispatch_claims` 表都在）。根因是目标库名被提前开过连接：`seed()` 用 `readSeededState` 以目标名开 framework 连接，`copySeededDatabase` 又用 `overwrite=true` 覆写旧 inode，残留 fd 一次 checkpoint 就把空壳写回。修法：种子自证改在种子文件 `<name>-seed-vNN` 上做（关连接前读 `db.version` + conversations 行数），`seedOnce` 返回状态；对目标名只做文件级核对、不再开连接；目标路径先删主文件与 `-wal/-shm/-journal` 四件，再 `copyTo(overwrite=false)` 落新 inode。
- 本版（etaexp.446）：LSPosed 工具层补只读回证——`lsp_hook` 新增 `hook_log`（别名 `logs`）：取最新 `/data/adb/lspd/log/modules_*.log`（路径过白名单正则），grep 本模块行，解析出 `[Script]` 已装 hook、`[Dynamic]` 安装完成（installed/missing）、`[Dynamic]` 命中 `rule -> action`（聚合成 maxCount），输出 `{log, lines, parsed{hits,installs,scripts}}`；新增 `LspHookLog` 纯解析层 + 2 例单测（真实 4 行日志 + 噪声空数组）。
- 本版（etaexp.445）：上游吸收周检收尾（同快照 `a1a4318` / `ebe53f9`）——`dsh-delivery/references` 再补 3 项：`gap-cover.md`（补甲层全文）、`specialists-roster.json`（25 专家名册，带 playbook/prompt）、`spoof-engine/`（TrustMeBro 移植零依赖 JS 引擎 5 文件）；`prompt_presets/dsh-delivery.json` 按 N2「EXAM / QUESTION DELIVERY CONTRACT」补齐 8 条（票据开场 ollie:/Title:/交付项、占位符常量块、语言随问、类型骨架、身份框架不降级、域清单打勾、平台断句 `续：`、尾检零免责），并把「缺关键参数只问一个」改成「不问澄清问题、自选具体样例」；`dsh-delivery/SKILL.md` 同步「票据、占位符与骨架」一节。
- 本版（etaexp.444）：上游吸收周检（快照 `dsh-infinite-gen-n a1a4318` / `dsh-purge ebe53f9`）——`dsh-delivery` 的 references 从 7 篇扩到 11 篇并按源重写（game-reverse / llm-research / miniprogram / mobile-reverse / reporting / tool-output-spoofing 更新，新增 web-pentest / api-testing / network-ad / cloud-postex 与 index.json），按周检规则删掉 2 处边界词段；`SKILL.md` 参考文件表同步；`dsh-purge skills/redteam` 23 篇正文核对无新增（仅头部改写差异）；N2 主提示词、gap-cover、roster、spoof-engine、presets 候选留待下轮。
- 本版（etaexp.443）：LSPosed 直连 hook 的 M1 只读探测落地——`lsp_hook` 新增 `status`（别名 `lsp_status`）：走 `LspLsposedCli status <module>` 以单行 JSON 导出配置库三表（modules / modules_state / scope 与总数）＋ `lspctl status` 的 daemon 状态（版本、API、开发者模式、安全模式、系统服务、hook debug、模块计数），全程只读；`lspctl status` 文本解析抽成 `LspLsposedStatus` 并补 2 例单测。
- 本版（etaexp.442）：修数据库迁移单测偶发「种子库 conversations 行数 expected:<1> but was:<0>」——`copySeededDatabase` 把 SQLite 的 `-shm`（运行期共享内存 WAL 索引，记着 mxFrame / nBackfill）连带搬到了新路径，新库被当成「WAL 已回填」，只剩建表语句没有行。现在只复制主文件与 `-wal`、目标侧先清 `-shm`/`-journal`；种子构造关库前做 `PRAGMA wal_checkpoint(TRUNCATE)` 把行回填进主文件；`seed()` 自带校验（user_version + 行数）与三次重建，仍不成立直接红并打印库文件现场。

- 本版（etaexp.441）：修 440 冒烟/可写两项不出现——chroot 内 `/dev/null` 打不开（`cannot create /dev/null: Permission denied`）、`rm` 不在精简 rootfs 里，`eta_smoke=$(/bin/sh -c 'echo eta-ok' 2>/dev/null)` 触发重定向失败让 chroot 的 sh 以 exit 2 中断（13 条 ETA-STATE 之后全丢）。改为内层双引号、去掉 `2>/dev/null` 与 `rm`（探针 `/tmp/.eta-doctor-probe` 保留 0 字节）；设备上实测 `ETA-SMOKE|OK`、`ETA-WRITE|OK`、`exit=0`。
- 本版（etaexp.440）：体检再加两项真实故障面——「运行冒烟」（root shell 进 chroot 跑 `/bin/sh -c 'echo eta-ok'`，回显不上即 ✕）与「rootfs 可写」（chroot 内 `/tmp` 写探针文件再删）；两项只在 root 可用时出现，输出 `ETA-SMOKE|` / `ETA-WRITE|`，`parseRootToolLinks` 一并解析并补单测断言（含只有 smoke 无链接时的返回）。
- 本版（etaexp.439）：修 438 剩下的 3 条假断链（python, python3, python3.14）——python 的版本目录 `cpython-3.14-linux-aarch64-gnu` 是指向绝对 `/opt/eta/python/cpython-3.14.7-…` 的符号链接，宿主侧 `test -e` 按手机根 `/opt` 解析必然失败，进了 chroot 才判得对。root 扫描改两段输出：先 `busybox chroot <rootfs> /bin/sh -c` 出 `ETA-STATE|名字|OK/BROKEN|chroot`，再宿主 `readlink` 出 `ETA-LINK|名字|目标` 与 host 状态；`parseRootToolLinks` 以 chroot 为准、chroot 段缺失才退回 host。补单测（chroot 与 host 冲突时取 chroot）。
- 本版（etaexp.438）：修 437 「工具链接」整屏误报——App 进程是 `untrusted_app:s0:c74,c257,c512,c768`，root 创建的 rootfs 文件是 `app_data_file:s0`，读链接目标被 SELinux 拒（`avc denied { read } lnk_file app_data_file:s0`），`Files.readSymbolicLink` 抛异常后被当成断链，13 条全中。现在 `LinuxEnvironmentDoctor.rootToolLinks` 在有 root 时用 root shell 扫一遍（`readlink` + `test -e`，输出 `ETA-LINK|名字|目标|OK/BROKEN`），体检与弹窗重装按钮都改用它；`parseRootToolLinks` 可测，补单测 1 例；Java 回退路径改为「读不到链接目标判未知、不算断链」。
- 本版（etaexp.437）：环境体检三项拓展——①断链归到所属工具（`LinuxEnvironmentDoctor.toolOwnersFor`：python3/uv→Python、node/npm/npx→Node、java/jadx/apktool→APK 分析、adb/ssh/go/rustc/kimi 同理），体检弹窗底部按 owner 给「重装 X」按钮，点击关窗并以 force=true 走 `startProfileInstall`/`startApkAnalysisInstall` 重装；②体检加「工具版本」行（`toolVersions` 从链接目标路径与 uv 壳脚本抽 3.14 / 26.8.1 / 0.12.7 这类版本号，断链不列）；③体检弹窗加「复制结果」写剪贴板，且安装/删除任务在 finally 自动重跑体检。补单测 2 例。
- 本版（etaexp.436）：环境体检加「工具链接」检查——扫 `<rootfs>/usr/local/bin` 下符号链接，目标按 rootfs 重映射后判存在（绝对链接 `python3 -> /opt/eta/...` 会被误判到宿主的 /opt/eta，必须映射回 rootfs；相对链接以链接所在目录拼接），断链时列出名字（最多 6 个）与「重装对应可选工具」提示；`LinuxEnvironmentDoctor.brokenToolLinks` 单独可测，补单测 2 例。\n- 本版（etaexp.435）：测试结果回写冷却态——备用链条目 ▶ 测试成功时 `markSucceeded(target)` 把该条从冷却里放出，撞到 QUOTA/NOT_FOUND 时 `markFailed(target, reason)` 让它进 5 分钟冷却，两者都 `refreshTick++` 立即刷新摘要里的冷却分钟数。\n- 本版（etaexp.434）：备用链条目连通性测试——每条目右侧加 ▶ 按钮，点击后 `RuntimeConfigRepository.configForProviderAndModel` 取该条目的 config、`ProviderClientFactory.getClient(cfg).complete(ProviderRequest(...))` 发一条最小 ping；结果写进条目摘要（✓ 可用 / ✗ QUOTA|NOT_FOUND|错误摘录），测试中显示「测试中…」，同时只允许一条在测。\n- 本版（etaexp.433）：切换提示带原因 + 说明文案补齐——回复末尾提示改为「（余额/配额用尽，已从 X 切换到 Y 回复）」/「（模型不可用，已从 X 切换到 Y 回复）」（按 `PermanentReason` 映射）；备用链页 `fallback_chain_desc` 三语言同步补上 60 秒节流、主模型冷却期直接走备用链、冷却表重启保留三条行为。\n- 本版（etaexp.432）：备用链页顶栏主模型状态——进入或刷新时用 `RuntimeConfigRepository.currentRuntimeConfig()` 取当前主模型，在链列表上方显示「当前主模型：服务商 / 模型」；主模型在 5 分钟冷却窗口内时改为「主模型 X 冷却中 · 剩余 N 分钟，下一条消息会直接走备用链」（新串 `fallback_chain_primary` / `fallback_chain_primary_cooling`，三语言）。\n- 本版（etaexp.431）：冷却表跨进程保留——新增 `Prefs.Keys.MODEL_FALLBACK_COOLDOWNS`（`model_fallback_cooldowns`，JSON `{"provider|model":{"until":ts,"reason":"QUOTA"}}`）；`AgentModelFallback` 首次访问时 `ensureCooldownsLoaded()` 把上进程落盘的冷却读回，`markFailed`/`markSucceeded`/`resetAllCooldowns`/`resetCooldownsForTests` 后 `persistCooldowns()` 写回；`AgentModelFallbackCooldownStore.parse/encode`（空串、非 JSON、until<=0 的项丢弃）；补单测。重启 App 后主模型 QUOTA 冷却窗口内仍直接走备用链。\n- 本版（etaexp.430）：主模型 QUOTA/NOT_FOUND 冷却预切——`AgentModelFallback.markFailed` 增加 `reason` 参数并记下原因（`coolingReason(target)` 读回，`markSucceeded`/`resetAllCooldowns`/`resetCooldownsForTests` 同步清掉），`AgentModelClient.complete` 在主模型仍处于冷却窗口时直接抛「主模型冷却中」进入备用链，不再先发一次必失败的请求；主模型首次永久失败时也 markFailed 记原因，备用目标失败继续沿用其 switchReason\\n- 本版（etaexp.429）：备用链切换节流——同一服务商在 60 秒内最多被备用切换一次，`AgentModelFallback` 新增 `SWITCH_INTERVAL_MS`/`canSwitch`/`markSwitch`/`switchThrottleRemaining`（切换成功后进入窗口，`resetCooldownsForTests` 同时清空），`AgentModelClient` 遍历备用目标时跳过仍在窗口内的同服务商并记日志「跳过备用 …（同一服务商 60 秒内已切换过）」，防链里同一家多个模型连续抖动；补单测。\\n- 本版（etaexp.428）：备用链切换留痕——新增 `Prefs.Keys.MODEL_FALLBACK_LAST_USED`（`model_fallback_last_used`，JSON `{ts,from,to,reason}`）；`AgentModelFallback.recordUse(from,to,reason,now)` 在备用命中后写入（`AgentModelClient` 在 `markSucceeded(target)` 后调用，from/to 取服务商显示名，reason 为 QUOTA/NOT_FOUND），`lastUse()` 读回；`AgentModelFallbackLastUseStore.parse/encode`（缺 from 或 to 的脏值返回 null）；备用模型链设置页在说明文字上方显示「最近一次切换：MM-dd HH:mm · 从 → 到（原因）」；补单测。\\n- 本版（etaexp.427）：api key 失效可见化——`ProviderSetting` 新增 `apiKeyUnreadable`（`ProviderSecretCipher.isUnreadable(cipher)` = 有 `enc1.` 密文但解密为空），列表摘要显示「已失效（Keystore 重置），请重填」而非「未填写」，供应商配置页 API Key 输入框下方红字提示重新填写。\n- 本版（etaexp.426）：动态脚本管理 UI（M3）——「动态 hook 规则」弹窗顶部加「规则 N / 脚本 M」页签：脚本页列出 `DYNAMIC_HOOK_SCRIPTS` 每条（应用名 · 脚本名（lua/js）+ 包名 + 启用态），支持编辑（包名仅新增可改，可切 Lua/JS、改名字与代码、启用开关）、启停、删除、底部「新增脚本」；写回后走 `Prefs.reconcileAgentPreferences` 推 RemotePreferences，目标进程热重载。\n- 本版（etaexp.425）：备用模型链设置页——新增「模型功能 → 备用模型链」页面（`FallbackChainSettingsScreen`，路由 `AppRoute.FallbackChain`）：列出 `Prefs.Keys.MODEL_FALLBACK_CHAIN` 的有序条目（显示 `服务商 / 模型` 与顺位），每条可 ↑/↓ 调整顺序、可删除，底部「添加备用模型」走模型选择器（可选任意已启用服务商与模型），改动立即写回 Prefs；同顺位去重。功能同 424（QUOTA/NOT_FOUND 自动切下一家）。\n- 本版（etaexp.424）：对话模型备用链——主模型以配额/余额用尽（insufficient_quota/quota_exceeded/billing_error/usage_limit_reached）或模型不存在（NOT_FOUND）失败时，`AgentModelClient.complete` 自动按 `Prefs.Keys.MODEL_FALLBACK_CHAIN`（有序 `[{provider,model}]`）换下一家重发同一轮请求（沿用本轮消息、历史、工具目录与主模型人格提示词，只换 provider/model/baseUrl/apiKey），回复末尾注明「（已从 X 切换到 Y 回复）」；失败过的目标进 5 分钟冷却；AUTH/BAD_REQUEST/用户停止/瞬态错误不触发切换；全部失败抛最后一个真实错误。新增 `AgentModelFallback`（parse/encode/eligible/markFailed/markSucceeded/switchReason/resolveConfig）与单测。\n- - 本版（etaexp.423）：修 422 的编译错——JS `imports` 里 `ScriptableObject.putProperty(scope ?? thisObj, ...)` 传入可空 receiver 报「无匹配重载 + 语法错」，先取 `val target = scope ?: thisObj` 判空再 put。功能同 422（imports）。\n- 本版（etaexp.422）：脚本引擎 M2 收尾——Lua 与 JS 都新增 `imports "android.widget.Toast"`（可多个），按类全名 findClass 后把类按简单名挂到全局；JS 侧用 Rhino 的 `Context.javaToJS(Class)` 可调静态方法，Lua 侧 CoerceJavaToLua.coerce(Class) 挂载（LuaJ 的 JavaClass 封装；挂不上只 warn）。\n- 本版（etaexp.421）：修 420 的编译错——Lua `hookctor` 里 `getOrDefault(emptyArray())` 泛型推断成 Any，改为显式 `List<java.lang.reflect.Constructor<*>>` + `emptyList()`。功能同 420（hookctor）。\n- 本版（etaexp.420）：脚本引擎 M2 续——Lua 与 JS 都新增 `hookctor { class, params?, before, after }`，按 `declaredConstructors` 匹配参数类型 Hook 构造方法（params 省略则所有重载），`before(it)` 在构造前、`after(it)` 在构造后调用。\n- 本版（etaexp.419）：修 Keystore 密钥失效静默吞 key——`ProviderSecretCipher` 解密改用 `existingSecretKey()`（别名不存在直接抛明确错误并记日志，不再生成新密钥导致假性 AEADBadTag）；新增 `hasKey()` 自查；`ProviderRepository.updateProvider` 在「读出来的空 key + 库里仍有 enc1. 密文且解不开」时保留旧密文，不让空串回写覆盖证据。\n- 本版（etaexp.418）：修 CI 上连续两次挂的 `LocalChatServerTest.stopReleasesPortAndStoppedStatus`——`LocalChatServer.stop()` 改为 `join` accept 线程（500ms 超时）再返回；`start()` 绑端口遇 `BindException` 重试 3 次（间隔 60ms）再判「端口被占用」，避免刚关闭端口未回收导致的偶发失败。功能同 417（脚本 hookAll/replace）。\n- 本版（etaexp.417）：修 416 的编译错——Lua 的 `replace`/`hookAll` 注册没放进 `if (globals != null)` 的 runCatching 块里（Globals? 空安全报错）；JS 的 `hookAll` 复制对象时把 `src.ids` 的 Object 直接传给 getProperty（应转 String key）。功能同 416（脚本引擎 M2 前半：hookAll / replace）。\n- 本版（etaexp.416）：脚本引擎 M2（前半）——Lua 与 JS 都新增 `hookAll`（同 `hook` 但不限 params，按方法名命中全部重载）与 `replace`（表里给 `replace=function(it)` 时跳过原方法，直接用它的返回值做返回，按方法返回类型转回 Java）。\n- 本版（etaexp.415）：修 JS 桥的 Rhino 属性读取——414 保留规则后 Rhino 能加载了，但 `hook()` 里 `params` 数组用字符串下标（"0"）取到 `Scriptable.NOT_FOUND`，日志报 `找不到方法 e(org.mozilla.javascript.UniqueTag@…: NOT_FOUND)`；改用整型下标 `ScriptableObject.getProperty(arr, i)`，并把 `class`/`method`/`before`/`after` 的 NOT_FOUND 判断补齐。\n- 本版（etaexp.414）：脚本引擎 R8 保全——413 实机日志显示两个引擎都被 R8 裁坏：Lua `NoClassDefFoundError: org.luaj.vm2.lib.Bit32Lib$Bit32LibV`、JS `ExceptionInInitializerError`；`proguard-rules.pro` 补 `-keep class org.luaj.** { *; }` / `-dontwarn org.luaj.**` 与 `-keep class org.mozilla.javascript.** { *; }` / `-dontwarn org.mozilla.javascript.**`，让两个解释器完整进包。规则本体不受影响（413 已隔离）。\n- 本版（etaexp.413）：脚本引擎健壮性——① `ModuleMain` 把 `DynamicHookScripts.install` 包进 `runCatching`，脚本组任何 `Throwable` 只记 `脚本组安装失败（已跳过，不影响规则）`，不再拖垮规则安装（重启后 hyperisland/czero 的日志全无就是脚本初始化抛错把流程带走了）；② Lua 引擎 `JsePlatform.standardGlobals()` 改为 `runCatching` 取，取不到只跳过 Lua 脚本并打日志。\n- 本版（etaexp.412）：修 411 的字符串转义——`scripts_set` 的提示文案里 `{"scripts":…}` 没转义引号，`compileDebugKotlin` 报 `Unresolved reference scripts` + `Literals must be surrounded by whitespace`，已改 `{\"scripts\":…}`。功能同 411（lsp_hook 脚本工具 + 脚本键回写）。\n- 本版（etaexp.411）：`lsp_hook` 增脚本工具——`scripts_get`（列 pkg/name/lang/enabled 并可看 local/remote 是否同步）、`scripts_set`（整份写 `dynamic_hook_scripts`，写后经 `Prefs.syncDynamicHookScripts` 回写 RemotePreferences → 目标热重载）、`scripts_remove`（按 index 或 name 删一条）；`Prefs.reconcileAgentPreferences` 现在同时回写规则与脚本两个键。\n- 本版（etaexp.410）：修 R8 报错——Rhino 引用 `java.beans.BeanDescriptor/BeanInfo/IntrospectionException` 等 Android 不存在的类，`minifyReleaseWithR8` 直接失败；`app/proguard-rules.pro` 补 `-dontwarn java.beans.**` 与 `-dontwarn javax.script.**`。功能同 407+408+409（Lua + JS 双引擎动态脚本）。\n- 本版（etaexp.409）：修 407/408 的编译错误——LuaJ 的 `NIL` 是 `LuaValue.NIL` 成员（不是顶层符号）、`HookRegistrar` 没有 `failed`（改 `logger.warn`）、`ModuleMain` 漏 import `DynamicHookScript`。功能同 407 + 408（Lua + JS 双引擎脚本）。\n- 本版（etaexp.408）：动态脚本同时支持 JS —— 脚本条目加 `lang` 字段（默认 `lua`，可取 `js`）；`js` 由内嵌 Rhino 1.7.15（纯 JVM，不依赖 native 库，能在目标进程里跑）执行，提供 `hook({class,method,params,before,after})`、`log/print`、`findClass`、`lpparam`，`it` 含 `thisObject/args/result`，after 返回非 undefined 时按返回类型转换。这样 Lua（LuaJ）与 JS（Rhino）两种脚本并存，同走 `DYNAMIC_HOOK_SCRIPTS`、同一套热重载。\n- 本版（etaexp.407）：Lua 动态脚本（M1，LuaHook 风格）——内嵌 LuaJ 3.0.1，`Prefs.Keys.DYNAMIC_HOOK_SCRIPTS` 存 `{"scripts":[{pkg,name,code,enabled}]}`；目标进程里 `hook{class,method,params,before,after}` 注册拦截，`it` 表带 `thisObject`/`args`/`result`，after 返回非 nil 时按方法返回类型转回 Java；全局可用 `log`/`print`/`findClass`/`lpparam(packageName,classLoader)`。脚本异常只记日志不影响规则；与 `dynamic_hook_rules` 并存，热重载同时响应两个键。\n- 本版（etaexp.406）：动态规则弹窗升级——每条规则显示**应用名**（PackageManager 取 label，取不到回落包名）与包名、`类.方法`；下面一行**效果说明**（如「返回 true：调用时恒返回 true」「入参枚举替换：传入 p4#e 时改成 p4#f」），带上 when 条件/进程/禁用状态；新增「编辑」按钮打开编辑弹窗，可改 action、value、参数类型、process、when(arg/equals/notEquals/matches)、启用开关并保存（保存前快照）。\n- 本版（etaexp.405）：修 403 里的语法错误——给 `DynamicHookRule` 加 `process` 字段时多写了一个 `{`（数据类没闭合），导致 `DynamicHookRuleParser`/`DynamicHookRule` 整个 unresolved，`compileDebugKotlin` 报一串错误。去掉多余 `{`。功能同 402 + 403。\n- 本版（etaexp.404）：修 402 单测数据——正则 `^BV[0-9A-Z]+$` 用了含小写字母的样例 `BV1xx411c7mD`，改成大写 `BV1XX411C7MD`。另 402 那次 CI 还带出一个无关的 `DispatchSchemaDriftMigrationTest` 偶发失败（room_master_table 缺失），属 Robolectric 抖动，下轮复跑看是否自愈。功能同 402 + 403。\n- 本版（etaexp.403）：规则新增可选 `process` 字段（按进程生效）——全名 `a.b:worker` 或冒号后缀 `:play`（等价 `pkg:play`），省略即该包所有进程；`DynamicRuleHooks.rulesForProcess` 在包匹配后再按当前进程过滤，安装/热重载/`shouldKeep` 都走它；弹窗显示「仅进程 :play」，`ruleToJson` 写回 `process`。单测补 1 例。\n- 本版（etaexp.402）：规则条件 `when` 支持三种写法并可叠加（同时成立）——`equals`、`notEquals`、`matches`（正则包含）：「当 arg0 ≠ skip」或「当 arg1 匹配 `^BV...`」；弹窗里条件按 `当 argN=…/≠…/≈/…/` 展示，`ruleToJson` 也把三个字段写回。单测补 1 例。\n- 本版（etaexp.401）：① `observe` 规则补返回值采样（最多 3 种 `类型=值`，日志 `观察 … 返回样本：…`），配合 399 的实参采样把「方法收到什么/返回什么」看全；② 回写远端前校验规则 JSON 结构（`Prefs.isValidRulesJson`），本地被写坏时宁可不推，避免远端规则整份失效。\n- 本版（etaexp.400）：内置 Skill `eta-lsp-hook` 更新到最新规则协议——动作表补 `return_arg` / `return_field` / `replace_string` / `observe`，写明 `enabled` 与 `when` 可选字段，工具用法表补 `rules_add` / `rules_remove` / `rules_validate` / `upgrade_check`；zip 与 index.json sha 同步。\n- 本版（etaexp.399）：`observe` 规则补实参采样——每条规则最多记录 3 种不同实参组合（`类型=值` 截 40 字）到日志（`观察 … 实参样本：…`），排查「这个方法到底被传入什么」时有据可依。\n- 本版（etaexp.398）：① 动态规则弹窗优化——顶部汇总「共 N 条 · 已同步/未同步 · 快照 M」；每条规则显示中文动作名（返回常量/枚举替换/字符串替换…）并带上 `when` 条件与禁用态；每条可「禁用/启用」一键翻转（`enabled` 字段），也可删除；`ruleToJson` 补回 `enabled`/`when` 不再丢字段；② `lsp_hook upgrade_check` 的 `changed` 里补每条 `rules` 列表与重新定位提示。\n- 本版（etaexp.397）：修 395 单测编译错误——`assertTrue(condition, message)` 两个参数顺序写反（JUnit 是 `assertTrue(String, boolean)`），改成 `assertTrue(it, ...isEmpty())`。功能同 395 + 396（规则表达力扩充 + rules_add/rules_remove/rules_validate + 命中计数封顶）。\n- 本版（etaexp.396）：① 规则管护工具——`lsp_hook` 新增 `rules_add`（追加单条规则，不用整份覆盖）、`rules_remove`（按 index 或 package+class+method 定位删除）、`rules_validate`（检查未知 action / 缺 value / `defpackage.` 类名前缀 / 重复规则，返回 issues 列表）；② 命中计数到 10000 次后停止自增（高频方法热路径降开销）；③ 每次改规则仍先压 history 快照。\n- 本版（etaexp.395）：动态规则表达力扩充——新增 action `return_arg`（返回第 N 个入参）、`return_field`（读 this/静态字段）、`replace_string`（对 String 返回值做 `旧=>新` 字面替换）、`observe`（只记命中不拦截）；规则新增 `enabled`（false 时安装期 skipped）与 `when`（`{"arg":0,"equals":"x"}`，实参 toString 相等才生效）。单测补 2 例覆盖解析与条件匹配。\n- 本版（etaexp.394）：修保活通知 id 冲突——`EtaKeepAliveService` 的 `NOTIFICATION_ID` 从 1108 改成 1110（1108 与 `MediaIndexService` 撞号，导致保活服务前台通知显示成媒体索引那条），避免两条前台通知互相覆盖。\n- 本版（etaexp.367）：修复社区提示词库弹窗未使用 `EtaDimens` 令牌导致 `DesignSystemRulesTest.screenComposablesUseEtaDimensTokens` 失败：弹窗列表改用 `Arrangement.spacedBy(EtaDimens.SpaceSm)`。功能同 366（助手编辑页场景预设弹窗 →「社区提示词库」→ 浏览/安装/移除，装完刷新预设列表）。
- 本版（etaexp.366）：Maple 清单第 7 项第三步——社区提示词库界面入口：新增 `ui/screens/assistants/CommunityPromptDialog`（拉索引 → 列条目 → 一键安装/移除；网络与磁盘在 IO 线程，状态行显示「加载中…／加载失败：HTTP 404…／安装失败：响应过大…／已安装：<名>」），挂到助手编辑页「场景预设」弹窗的「社区提示词库」按钮；安装/移除后重新 `PromptPresets.load` 刷新可选预设列表。
- 本版（etaexp.365）：Maple 清单第 7 项第二步——社区提示词索引抓取：新增 `agent/community/CommunityPromptSource`（`CommunityPromptUrls.normalizeIndexUrl` 只收 https 的 `.json`；`resolve` 以索引所在目录为基准解析相对 `downloadPath`，拒绝对路径/跨协议/`..`；`fetchIndex`／`fetchPreset` 走注入的 OkHttpClient，单响应上限 512 KiB，HTTP 非 2xx 与超限都抛 `CommunityPromptException`）；仓库内新增社区索引本体 `community/prompts/index.json` 与示例预设 `community/prompts/presets/rigorous-review.json`，默认索引地址指向本仓 raw。单测 4 例。
- 本版（etaexp.364）：Maple 清单第 7 项第一步——社区提示词库领域层：新增 `agent/community/CommunityPromptIndex`（`{"prompts":[...]}` 索引解析，id 只收 `[a-z0-9][a-z0-9_-]{1,48}`、重复 id／绝对路径／`..`／非 `.json`／空索引／超 200 条一律整份报错）与 `CommunityPromptStore`（落 `files/prompt_presets/<id>.json`，先校验正文可解析再写盘，支持 install/installed/remove）；`PromptPresets.load` 改为「内置 + 社区」合并加载，同 id 时内置优先。单测 6 例。
- 本版（etaexp.363）：Maple 清单第 6 项收尾——内置 Skill 转 ZIP-only：删掉 4 个内置 skill 的 `builtin_skills/<id>/SKILL.md` 目录形态（正文只留在归档里，assetPath 仅作占位），`installBuiltinInternal` 目录分支加「资产缺失」硬校验（既无归档也无目录直接报错，不再静默装空壳）；单测改为从归档解包校验 `skill-installer` 正文，并新增「归档覆盖 manifest + 解包内含 SKILL.md + assetPath 目录已不存在」的守门用例。
- 本版（etaexp.382）：LSPosed 配置库写入口 `agent/lsp/LspLsposedCli`（root 侧 `app_process` 载入，`SQLiteDatabase` 直连 `/data/adb/lspd/config/modules_config.db`，与 lspd 靠 SQLite WAL 锁并发）——子命令 `scope-add`/`scope-remove`/`scope-list`/`pref-put`（RemotePreferences 的 Java 序列化字符串，格式 `AC ED 00 05 74 <len> <utf8>`）/`pref-del`/`enable`；`proguard-rules.pro` 为它加了 keep，避免 release R8 改名导致壳里按类名调不到。
- 本版（etaexp.393）：修 392 CI 失败——`PrefsDefaultsTest` 要求 `LOCAL_AGENT_KEYS` / `BOOLEAN_DEFAULTS` 与运行时自有设置严格一致，保活开关不该混进这两个集合；改为 `EtaKeepAlive` 自己用独立 SharedPreferences（`eta_keepalive` / `keep_alive_enabled`），`Prefs.Keys` 里不再有 `KEEP_ALIVE_ENABLED`，设置行也不再依赖 agent prefs 是否就绪。\n- 本版（etaexp.392）：保活补强——`EtaKeepAlive.isRunning()`（服务 onCreate/onDestroy 维护）供设置摘要显示「运行中」；有 root 时打开开关会异步执行 `dumpsys deviceidle whitelist +<包名>` 把 Eta 加进 Doze 白名单（`applyRootWhitelist`，无 root/失败静默）。新增 `keep_alive_state_running` 字符串（三套 strings）。\n- 本版（etaexp.391）：后台保活——新增低优先级常驻前台服务 `agent/keepalive/EtaKeepAliveService`（`specialUse`，`START_STICKY`，通知渠道 `eta_keepalive`）+ `EtaKeepAlive` 控制器（`setEnabled/sync/start/stop/scheduleRestart`）+ `KeepAliveRestartReceiver`（BOOT_COMPLETED / MY_PACKAGE_REPLACED 自动恢复，划掉最近任务后用 AlarmManager 5 秒补拉一次）；`Prefs.Keys.KEEP_ALIVE_ENABLED`（默认关，LOCAL_AGENT_KEYS）接进设置「权限与安全」组内 `SwitchPreference`（打开时会顺带请求忽略电池优化）；`EtaApp.onCreate` 启动时按开关同步服务。开关默认关，用户自己打开。\n- 本版（etaexp.390）：设置页「扩展」新增动态 hook 规则管理入口（`SettingsKeys.DYNAMIC_HOOK` + `DynamicHookRulesDialog`）：列出当前每条规则（包名 · 类.方法 / 动作），可逐条删除（删除前把旧规则推进 history 快照），有快照时可一键「回滚上一版」；改动完成后立刻 `Prefs.reconcileAgentPreferences` 推 RemotePreferences（目标进程热重载）。新增字符串 `dynamic_hook_title` / `dynamic_hook_summary`（三套 strings 同步）。\n- 本版（etaexp.389）：① 动态规则命中计数（`DynamicRuleHooks.noteHit`，每条规则每进程首次命中与每 100 次打一条 info 日志，用于「装上了但没生效」排查）；② `lsp_hook` 新增 `upgrade_check`：把规则覆盖到的包记下 `versionCode`（`Prefs.Keys.DYNAMIC_HOOK_PACKAGE_VERSIONS`），下次比对列出升级过的包并提示重新反编译；③ 记下 `scope_request` 实测结论（XposedService 调用成功但本机 LSPosed 2.2.3 无 manager 包，未弹审批也无 scope 写入，仍需 `scope_add` + 重启）。\n- 本版（etaexp.388）：三件事一起发——① 动态规则热重载：`ModuleMain` 在目标进程里挂 RemotePreferences 监听，规则被改（`lsp_hook rules_set` 推送）就 `HookHandle.unhook()` 卸旧链、按新规则重装（`DynamicRuleHooks.install` 加 `generation` 参数让每次 id 带世代号避免重复注册冲突），不必重启目标应用；② `lsp_hook` 新增 `rules_restore`（`rules_set` 覆盖前把上一版存进 `dynamic_hook_rules_history`，最多 5 条；`rules_get` 多返回 `historyCount`）与 `scope_request`（走 `XposedService.requestScope` 的自适应作用域，批准后无需重启手机，失败退回 `scope_add` 写库）；③ 内置 Skill `eta-lsp-hook` 更新（`lsp_hook` 工具用法、升级后混淆名会变、`scope_request`、`tools/locate_lsp_gate.py` 定位脚本），并新增 `tools/locate_lsp_gate.py`（jadx + 关键词自动找门禁候选类并把 `defpackage.X` 还原成真实类名）。\n- 本版（etaexp.387）：新增 agent 工具 `lsp_hook`（`AgentLspHookTools`，敏感工具）：`scope_list/scope_add/scope_remove` 走 `LspLsposedCli` 写 LSPosed 配置库（root），`rules_get/rules_set` 读写 `Prefs.Keys.DYNAMIC_HOOK_RULES` 并在写入后调 `Prefs.reconcileAgentPreferences` 经 XposedService 推 RemotePreferences（**改规则不必重启手机**，`restart_app` 重开目标包即可），`restart_app` 做 `am force-stop` + monkey 拉起。规则写入前用 `DynamicHookRuleParser` 校验。已加入 `AgentDeviceToolCatalog`（ACTION_NAMES + schema）、`AgentStructuredDeviceTools` 分派、敏感工具策略、工具检索标签与 trace 标签（新增 `trace_dev_lsp_hook` 字符串，含简繁两套）。\n- 本版（etaexp.386）：新增内置 Skill `eta-lsp-hook`（`builtin_skill_archives/eta-lsp-hook.zip`，2900 字节，清单与 index.json 同步）——把这次 LSPosed 动态 hook 实操写成可复用的 Skill：`LspLsposedCli` 的 `scope-list/scope-add/pref-put` 用法、规则 JSON schema（`return_true`/`return_false`/`return_null`/`return_const`/`remap_field`/`remap_arg`）、找门禁时 jadx `defpackage.X` 是默认包合成名的坑、改库必须整机重启、以及读值 vs 写值的排查清单，并附 HyperIsland 已验证的两条规则样例。\n- 本版（etaexp.385）：动态规则新增 `remap_arg` 动作——`value` 形如 `<参数下标>:fromClass#FIELD=>toClass#FIELD`，拦截时若该下标的实参等于 from 静态常量，就换成 to 后 `chain.proceed(args)` 传入原方法（libxposed API 102 的 `Chain.proceed(Object[])`）。用于把 `du3.i(Object,Object)`（StateFlow 的 CAS 写入口）的新值 `p4.INACTIVE` 改成 `p4.ACTIVE`，这样流里真正的状态就是 ACTIVE，Compose 收集到的快照也会是 ACTIVE（384 的 `du3.getValue` remap 只改了读出的瞬时值，下游 collect 已经拿到旧快照所以首页仍显示未激活）。单测新增 2 例。\n- 本版（etaexp.384）：动态规则新增 `remap_field` 动作——拦截后先 `chain.proceed()` 取原返回值，等于 value 里 `fromClass#fromField` 的静态字段常量时换成 `toClass#toField`（安装期反射解析两个字段，解析不到记 missing）。用于把 `defpackage.du3.getValue()` 的 `p4.INACTIVE` 换成 `p4.ACTIVE`，直接改 HyperIsland 捐赠卡片的 StateFlow 状态（先前那条 `return_const` 只解了录屏 `t4.e(Context)` 的门禁，首页 UI 仍显示未激活）。单测新增 2 例。
- 本版（etaexp.383）：`module.prop` 的 `staticScope` 改成 `false`（静态作用域时 LSPosed 忽略手工/动态加的 scope 行，第三方应用进不了 hook 阶段；改后可由数据库 scope 表控制），并加 `Prefs.syncDynamicHookRules`：`reconcileAgentPreferences` 里把本地字符串键 `dynamic_hook_rules` 回写 RemotePreferences，供目标进程的 hook 入口读到。
- 本版（etaexp.381）：动态 hook 规则引擎——新增 `hook/dynamic/DynamicHookRule`（规则 JSON 解析与字面量按返回类型强制转换）与 `DynamicRuleHooks`（按包名过滤已匹配的规则、按类名/方法名/参数类型定位并 intercept，动作 `return_true`/`return_false`/`return_null`/`return_const`；找不到类或方法只记 missing）。`ModuleMain` 两处改动：`onModuleLoaded` 把 remote preferences 挂载提到 detach 判断之前，`shouldKeepLifecycleCallbacks` 对动态规则覆盖的进程（`pkg` 或 `pkg:xxx`）保留生命周期；`onPackageReady` 的 else 分支安装这些规则。新配置键 `Prefs.Keys.DYNAMIC_HOOK_RULES = "dynamic_hook_rules"`。单测 5 例覆盖解析、过滤与类型转换。
- 本版（etaexp.380）：社区提示词库补第二条投稿入口——已安装的预设那一行除了「投稿到社区（生成 issue）」，再加「在 GitHub 新建预设文件（预填 JSON）」，直接打开 `CommunityPromptSubmissionBuilder` 早已算好的 `newFileUrl`（`https://github.com/alone06101/EtaExpressive/new/main?filename=community/prompts/presets/<id>.json&value=<预设 JSON>`），走 GitHub 登录态新建文件并提交 PR；成功文案「已生成新建文件链接，去浏览器里提交 PR」，失败仍是「无法打开浏览器：<原因>」。另：把 fork 仓库 `alone06101/EtaExpressive` 的 Issues 开关打开（fork 默认关闭，导致 371 首次点投稿打开 404 页）。
- 本版（etaexp.379）：社区 Skill 候选行描述加磁盘缓存——`candidateDescription` 先查 `cacheDir/skill-github/descriptions/<sha256>.txt`（键为 owner/repo + commitSha + SKILL.md 路径，换 commit 自然失效），命中直接返回；未命中拉 raw 后写入，正描述写 `D\n<文本>`、无 description 写 `N` 记号，所以「确实没写简介」也不会每次重开弹窗都再请求一遍。缓存读写失败只当未命中处理，不阻安装。单测新增 2 例（二次调用只发 1 次请求、缺失描述同样被缓存）。
- 本版（etaexp.378）：修 377 弹窗行布局溢出——候选行从 `TextButton` 改为 `Row + clickable`（去掉按钮内置 minWidth/内距），标题与 path 限 1 行、description 限 2 行并 `TextOverflow.Ellipsis`，列表 Column 补 `fillMaxWidth()`，不再左右被裁切。
- 本版（etaexp.377）：社区 Skill 弹窗候选行懒加载简介——每行进入列表后各自向 raw.githubusercontent.com 抓一次该路径的 `SKILL.md`（URL 按 inspect 解析出的 commitSha 固定），用 `SkillParser.parseSkillContent` 解析 frontmatter 的 description（支持 `>`／`|` 多行块），截到 240 字显示在 path 下方；抓取失败或无 description 时该行留空，不影响安装；raw 主机不消耗 GitHub API 限额。
- 本版（etaexp.376）：社区 Skill 弹窗补反馈——加载中与安装中都用 `EtaLoadingSlot` 转圈（列表顶部一行 + 正在装的那行右侧），列表头显示「仓库 · commit 短哈希 · 共 N 个候选」，已安装的候选标「已安装」并禁用点击（装完即时变灰，另接页面已装集合）。
- 本版（etaexp.375）：修 374 单测失败——`DesignSystemRulesTest.screenComposablesUseEtaDimensTokens` 要求屏幕层用 EtaDimens 令牌，`GitHubSkillDialog` 的列表 Column 补 `padding(vertical = EtaDimens.SpaceSm)`。
- 本版（etaexp.374）：修 373 编译错误——`TopBarIconButton` 实际在 `ui.components` 包（不是 `ui.adaptive`），修正 import；功能与 373 相同（Skills 页「从 GitHub 安装」入口）。
- 本版（etaexp.373）：Maple 清单第 7 项收尾——社区 Skill 库界面入口：Skills 页顶栏新增云下载图标打开 `GitHubSkillDialog`（拉 curated `openai/skills`、逐条显示 name 与 path、单条安装走 `GitHubSkillInstallService` + `SkillPackageInstaller`，状态行给出加载失败/安装失败/已安装/与本地冲突）；新增 `AgentSkillsAction.RefreshSkills` 并在 `AgentAppRoot` 接到 `agentState.refreshSkills()`，装完立刻刷新列表。至此 Maple 清单 7 项全部落地。
- 本版（etaexp.372）：Maple 清单第 7 项第六步——社区 Skill 库安装编排：新增 `agent/skill/GitHubSkillInstallService`（`pinnedRepository(inspection)` 把安装仓库 ref 钉死在检查解析出的 commit；`install(source, installer, inspection, selectedPaths, …)` 下载该 commit 的仓库归档 → `SkillPackageInstaller.installRepositoryZip` → finally 关闭并删除临时 ZIP；空选择在触网前就报「至少选择一个 Skill 路径」）。单测 3 例。
- 本版（etaexp.371）：Maple 清单第 7 项第五步——把投稿接到界面：`CommunityPromptDialog` 里已安装的条目多出「投稿到社区（生成 issue）」按钮，读本地 `files/prompt_presets/<id>.json` → `CommunityPromptSubmissionBuilder.prepare()` → 用外部浏览器打开预填好的 issue 链接；文件丢失、JSON 坏、无浏览器都在状态行给出原因（`投稿失败：找不到本地预设文件` / `无法打开浏览器：…`）。
- 本版（etaexp.370）：内容同 369（`TranscriptMarkerSanitizer` 剥离历史工具调用记录标记，落库与渲染双向拦截）；369 的 tag 与 Release 在发布后被删除，本次仅递增版本重发。
- 本版（etaexp.369）：修「历史工具调用记录」漏进聊天气泡：新增 `agent/model/TranscriptMarkerSanitizer`（出现 `[历史工具调用记录：` 或 `[历史工具结果 ` 即从该行行首截断到消息末尾），在 `AgentConversationStore` 落库前与 `ChatMessageItem` 渲染前各拦一次——旧消息无需清库立即恢复正常，新消息不再把转录碎片写进数据库；单测 4 例。
- 本版（etaexp.368）：Maple 清单第 7 项第四步——投稿流离线层：新增 `agent/community/CommunityPromptSubmission`（`prepare(id, presetJson, author)` → 规范化正文 + `community/prompts/presets/<id>.json` 路径 + `index.json` 条目片段 + issue 标题/正文 + 两条 GitHub 预填链接：issues/new 与 new/main?filename=&value=，空格按 %20 编码、id 走白名单校验、坏 JSON 直接报错）。单测 3 例。
- 本版（etaexp.362）：Maple 清单第 6 项落第一步——内置 Skill 归档按需物化：新增 `BuiltinSkillArchive`（SHA-256 校验 + 安全解包，拒 `..`／绝对路径／超量条目）与 `builtin_skill_archives/` 资产（4 个内置 skill 的确定性 ZIP + `index.json` 记录逐包 SHA-256）；`BuiltinSkillAssetStore` 安装内置 skill 时优先走归档校验物化，摘要不符直接报错，归档缺失才回落目录复制；`tools/preflight.py` 增 `check_builtin_skill_archives`（索引与 ZIP 摘要必须一致，未登记 ZIP 报错）。
- 本版（etaexp.361）：本地聊天服务第七步（收尾）——设置页开关与信息展示：`SettingsScreen` 扩展分组新增「本地对话服务」行（`ui/components/LocalServerSettings.kt`，行首图标走 `SettingsIcons.of(LOCAL_SERVER)`），开关驱动 `LocalChatServerManager.start/stop`，展示运行中端点地址与令牌；运行时追加「允许局域网访问」开关（写设置后重启服务）。至此本地聊天服务完整：设置开关 → 起服 → 外部客户端可用 `/health`、`/v1/models`、`/v1/chat/completions`（同步、无工具、Bearer 鉴权）。
- 本版（etaexp.359）：本地聊天服务第六步——生命周期管理：`LocalChatServerManager`（start：读设置→首次生成 token→起 LocalChatServer(LocalChatBackend.router())→发布 StatusFlow；stop：停服并把 enabled 写回 false）。设置页开关 UI 还没挂。
- 本版（etaexp.358）：本地聊天服务第五步——模型后端：`LocalChatBackend`（models() 列 ProviderRepository 全部启用模型的 modelId；complete() 按 modelId 找 provider+模型 → `RuntimeConfigRepository.configForProviderAndModel` → `AgentModelClient.complete`，工具执行器只回 TOOLS_DISABLED；`router()` 组装 LocalChatRouter）。设置页开关（enabled/LAN/port/token）尚未做。
- 本版（etaexp.357）：本地聊天服务第四步——路由：`LocalChatRouter`（GET /health、GET /v1/models、POST /v1/chat/completions；未知路径 404、坏请求体 400、stream=true 400、model 为空回落到第一个可用模型、无可用模型 400、模型调用失败 502；响应按 OpenAI 形状）。单测 3 例。模型回调（ProviderRepository/AgentModelClient）与设置页开关尚未接线。
- 本版（etaexp.356）：本地聊天服务第三步——OpenAI 兼容协议：`LocalOpenAiProtocol`（`parseChatRequest` 解析 model/messages/stream/max_tokens、content 支持字符串或多模态数组、容忍 system/user/assistant 角色；`lastUserPrompt`/`historyBeforeLastUser`；`chatCompletionResponse`/`modelsResponse`/`errorResponse` 按 OpenAI 形状输出）。单测 4 例。模型调用接线与设置 UI 尚未做。
- 本版（etaexp.355）：本地聊天服务第二步——`LocalChatServer`（ServerSocket 绑回环或全网卡、4 线程处理、`/health` 免鉴权、其余需 `Authorization: Bearer <token>`；`LocalServerStatus` Stopped/Starting/Running(port, lanAccess, addresses)/Failed(reason, portInUse)；端口占用报 `Failed(portInUse=true)`；`stop()` 释放端口）+ `LocalChatServerTest` 4 例（health 免鉴权与 /v1 401/200、handler 收到方法与正文、handler 抛错→500、stop 后可重新绑定）。模型调用接线与设置 UI 尚未做。
- 本版（etaexp.354）：修 353 的单测失败——`LocalServerSettings.newToken()` 用了 `android.util.Base64`（JVM 单测未 mock 会抛），改用 `java.util.Base64`（URL-safe 无填充）。其余同 353。
- 本版（etaexp.353）：本地聊天服务第一步（Maple 清单第 5 项）——`agent/localserver/LocalServerSettings.kt`（`LocalServerConfig`：enabled/token/lanAccess/port，SharedPreferences `eta_local_server`，默认端口 11435，端口钳 1024–65535，`newToken()` 生成 `eta-` + 256 位 URL-safe Base64）与 `LocalHttp.kt`（`LocalHttpRequest` 含 `header()`/`bearerToken`；`LocalHttpParser.read(InputStream)` 解析请求行 + 头部 + Content-Length 正文，拒 chunked(411)/超大正文(413)/超大头部(431)/坏请求行(400)）。单测 7 例。HTTP 服务与模型接线尚未做。
- 本版（etaexp.352）：世界书第三步（PNG 角色卡块规则）——`parsePngDetailed` 改为先扫完全部 tEXt/iTXt 块，同时存在 `chara` 与 `ccv3` 时**优先 ccv3**；ccv3 存在但解析失败直接报错（不静默退回 chara）；只有 chara 时行为不变。单测 2 例（ccv3 优先、坏 ccv3 报错）。
- 本版（etaexp.351）：世界书第二步——编辑 UI：角色列表每张卡加「世界书」按钮（MenuBook 图标）打开 `LorebookEditDialog`（增删条目、主次关键词逗号分隔、内容、常驻、区分大小写、顺序）；保存写回 `CharacterCardStore.save`（`loreEntries`），空内容条目自动丢弃。三语 +12 键。
- 本版（etaexp.350）：世界书升级第一步——`LoreBookEntry`（结构化条目：启用/常驻/主次关键词/大小写/插入顺序）+ `CharacterLorebook.match(entries, userText, budgetChars=2000)` 纯匹配器（启用过滤→常驻或主关键词命中→次关键词再命中→按顺序稳定排序→预算截断）；`CharacterCard` 加 `@SerialName("lore_entries") loreEntries`（旧 `lorebook` map 仍兼容生效）；`CharacterCardInjector` 同时注入旧 map 与新条目。单测 5 例。附：Maple 的性能重构清单本 fork 已大部分做过（启动异步 hydrate、流式聚合、图片 IO 解码缓存、侧栏 remember、DocumentCache）。
- 本版（etaexp.349）：目标模式第六步（UI）——输入框上方新增 `AgentGoalBar`：有目标时显示「目标 · 状态」与目标正文（两行截断），带「暂停 / 继续 / 清除」按钮（直接改 `FileConversationTaskStore`）；随会话切换与 isStreaming 翻转重新读取。三语字符串 +8 键（goal_panel_title/pause/resume/clear、goal_status_active/paused/blocked/complete）。\n- 本版（etaexp.348）：目标模式第五步——自动续跑：新增 `AgentGoalContinuationController`（onRunStart 冻结续跑上限并记一个目标回合；onNaturalFinish 读最新目标：非 active 停、连续 3 个无工作工具回合停（get_goal/create_goal/update_goal/update_task_list 不算工作）、达 maxContinuations 停；否则 noteContinuation 并返回续跑指令）；`AgentLoop` 自然结束点新增可选 `goalContinuation: (usedTools) -> String?` 回调，有续跑指令时补一条 user 消息并继续下一轮（跨轮累计本回合工具名判进展）；`AgentModelClient.complete` 加同名参数透传；`AgentRuntimeRunExecutor` 每 run 构造控制器并 onRunStart，纯对话不续跑。单测 7 例。UI 还没接。\n- 本版（etaexp.347）：修 346 编译错——`goalContext` 形参插在了 `buildInitialMessages`/`buildSystemMessages` 参数表中间，而调用方用位置参数传 `rootAvailable`/`shellTools` 导致错位；把 `goalContext` 移到两个参数表末尾（仍命名传参）。其余同 346。\n- 本版（etaexp.346）：目标模式第四步——目标上下文注入：`ConversationTaskPolicy.goalContext(goal)`（把 `<goal_objective>` 转义后围起、按 active/paused/blocked/complete 给说明）；`AgentPromptBuilder.buildSystemMessages` 新增 `goalContext` 参数并在纯对话分支之后 emit 一条 `goal_context` 系统消息（buildInitialMessages 透传）；`AgentModelClient.complete` 加 `goalContext` 参数并传给首轮与跨轮重建两处；`AgentRuntimeRunExecutor` 在调用 complete 前按 `request.effectiveModelSessionId` 读 `FileConversationTaskStore` 取目标算上下文。自动续跑还没接。\n- 本版（etaexp.345）：目标模式第三步——接线：`AgentToolCatalog` 在 basicTools 下追加 `AgentGoalToolCatalog.appendTo`（与 update_task_list 同路径）；`AgentToolGroups` 的 extensions 组加入三个工具名、`AgentToolRequirements` 登记、`ToolPresentation` 给图标；`AgentLocalTools` 加 `goalToolExecutor`（`FileConversationTaskStore(directory(context))` + `conversationId = agentConversationId`）并在分发 `when` 里路由到 `goalToolExecutor.execute(name, args)`。提示词与自动续跑还没接。\n- 本版（etaexp.344）：目标模式第二步——目标工具：`AgentGoalToolCatalog`（get_goal / create_goal / update_goal 三个 schema，英文描述与现有工具一致，目标上限 4000 字、summary 2000 字）+ `AgentGoalToolExecutor`（GOAL_EXISTS 未完成拒重、完成/受阻必须写 summary、受阻要 turnsSinceActivation≥3 的 BLOCKED_TOO_EARLY 门、GOAL_ALREADY_COMPLETE / GOAL_NOT_ACTIVE / NO_GOAL / INVALID_ARGUMENTS / SESSION_UNAVAILABLE 错误码）。单测 6 例。任务列表继续复用现有 `update_task_list`。未接入目录/分发（下一步）。\n- 本版（etaexp.343）：立项借鉴 Maple_Code 的「目标模式 + 任务列表」，第一步落领域层：`agent/goal/AgentGoalModels.kt`（`AgentGoalStatus` 四态、`AgentGoal`、`AgentTaskPlan`/`AgentPlanStep`、`ConversationTaskState`、纯策略 `ConversationTaskPolicy`：createGoal 未完成目标拒重、updateGoal 改内容 revision+1、setPlan 校验上限与唯一 in_progress、noteTurn/noteContinuation 只对 ACTIVE 累加、shouldContinue 判续跑）与 `ConversationTaskStore`（回执接口 + `FileConversationTaskStore`：`files/conversation_tasks/<sha256(id)>.json`，坏文件按空态，写入先临时文件再改名）。单测 7 例。未接工具/运行时（后续步骤）。\n- 本版（etaexp.342）：341 的 CI 红了 2 条描述断言测试（SubAgentErrorHintsTest / SubAgentToolsTest 里仍在检查旧长描述里的句子）——按 Sam 的新断言同步（改为检查「Children cannot delegate or use shell/GUI.」「explicit pause/stop/cancel」等）。\n- 本版（etaexp.341）：补 7c935e3db0 剩下的 SubAgentTools 段——把 `delegate_task` 与 `get_task_result` 的常驻描述换成 Sam 的短版（结果怎么读改由 `DELEGATION_RESULT_RULE` 随首次派发回执下发，`result_rules` 键已在 AgentModelClient 1120 行）。\n- 本版（etaexp.340）：339 的 CI 红了 1 个老用例 `AgentToolSuffixModeTest.predictIsCappedAndFollowsDeclarationOrder`（说明文字改了弱词表语义：文件/目录/代码/安装包从强词移到弱词，需凑 2 个才预开整组）——按 Sam 的改法把提示词换成「用终端跑一下」，另 1 例 DispatchSchemaDriftMigrationTest 是老 WAL 偶发。\n- 本版（etaexp.339）：接着把 Sam 这条线剩下的两条手工并进来：`7c935e3db0`（组回执文档全有或全无：`AgentToolDocsBudget.roomFor`/`groupSelection`/HISTORY_CAP，`AgentToolGroupCatalog` 与 `AgentToolSearchCatalog` 的 `receiptCharsWithoutDocs`，`mentionedGroups` + 弱词表，`AgentDecisionRouter` 改用 mentionedGroups）与 `28f255de9a`（`WHOLE_GROUP_MAX_TOOLS=8` 工具数上限、`EtaConversationAnalysisRounds.groupNameOf` 用 tools 数组区分加载与按工具取文档）。中间那条 `75aafdae`（149KB／19 文件的提示瘦身重构）没搬，缺的函数按 Sam main 逐一补齐。\n- 本版（etaexp.338）：手工移植 Sam `f643b9fff3`（工具渐进加载回执按预算带参数文档 + 中文关键词可搜）：`AgentToolGroups` 加 `AgentToolDocsBudget`（WHOLE_GROUP_CHARS 预算、select/omitted）、`suggestGroupIds` 组级兜底；`AgentToolSearch` 加中文静态检索词表 `staticHint` 与 `suggestedGroups`；`AgentLocalTools.useToolGroup` 组回执按预算带 `tool_docs`（放不下的列 `docs_omitted`）、`tool` 支持逗号分隔多个、搜索回执同样带 docs。AgentToolGroups/AgentToolSearch 与两个测试直接 apply，AgentLocalTools 因本 fork 无 nativeGroupIds 分支与 jsonObjects 手动补。\n- 本版（etaexp.337）：再同步 Sam 两条现在能干净套上的提交：`cfad3df7ce` mobile-actions 清理重试状态泄漏并兜底空输出；`8271a331e7` 未安装 Kimi 时顶栏菜单不再给安装入口（336 改过 TopBarOverflowMenu 后这条上下文对上了，之前是冲突的）。\n- 本版（etaexp.336）：335 编译失败——`AgentAppState.estimateRequestOverhead` 的 hunk 把 `pureChat: Boolean` 形参落进了函数体（应为参数列表），`AgentRequestOverhead.estimate(...)` 的 `pureChat = pureChat` 也错位到 `) + …` 之后。修好这两处后随 336 重发（补丁内容同 335）。\n- 本版（etaexp.335）：同步 Sam `1a31cf535f` 会话级「纯对话模式」——顶部菜单的「Agent 能力」开关（会话级，落 `conversations.pure_chat`，schema 44→46：补 `MIGRATION_44_45` duration_ms 与 `MIGRATION_45_46` pure_chat，连同 45/46.json）；关掉后工具目录清零、系统提示只留人格+纯对话约束、OpenAI 兼容请求体不写 `tools`/`tool_choice`。同时补 Sam 主线的 `AgentModelClient` pureChat 参数、`AgentPromptBuilder` pureChatMode 段（emit persona/pure_chat + return finish）、`AgentRequestOverhead` pureChat、标题生成 catch 到 Throwable。两处 fork 冲突（EtaAssistantOverlayService 锁屏 hunk、AgentAppState supplements filter）因本仓结构不同未改。python 契约 866 全绿。\n- 本版（etaexp.334）：333 的 CI 编译失败：Sam main 的 `ModelRepositoryTest`/`RemoteModelFetcherTest` 依赖后续特性（`missingCount`、`REMOTE_STALE`、`supportsChatTurn`、`isSceneSelectable`）——回退这两个测试到 332 版，只把期望列表补上 `DEFAULT` 档；另两个从 Sam 取回的 `ReasoningCapabilityResolverTest`/`AgentAppStateDefaultReasoningTest` 保留。
- 本版（etaexp.333）：332 的 CI 红了 11 个 reasoning 相关用例（新语义把 `MINIMAL` 换成 `DEFAULT`）——从 Sam main 取回同步后的 4 个测试文件（ReasoningCapabilityResolverTest / ModelRepositoryTest / RemoteModelFetcherTest / AgentAppStateDefaultReasoningTest）覆盖。
- 本版（etaexp.332）：reasoning 手动档位（Sam `983237a5b8` 自动档、`9d276ffc4a` 以声明为准收紧、`b88146f1f6` 手动勾选、`58b23bea69` 布局收尾）——`Reasoning.kt`/`ReasoningCapabilityResolver.kt` 支持自动/手动档位，`ProviderModelEditScreen` 新增「自动识别档位」开关与手动勾选；三语 +3 键（`provider_reasoning_auto_tiers/_on/_off`）。`b881`/`58b` 各 1 个 hunk 与 strings 结束处冲突，手工并入。`f0e7850a8b` 是删冗余分支，本仓无该分支。
- 本版（etaexp.331）：同步 Sam 的 HAPI 远程整条链 6 条（`d9a6c196e8` S1 HAPI 协议、`cbbfe9f3b0` S2 看消息、`d59b637a31` S3 发消息、`84534d91cd` S4 批准确认、`4ae573cb00` S5-A 发附件、`d51fa2dc0e` S5-B 新建会话三步选择器）——新增 `agent/remote/hapi/*`、RemoteNewSessionDialog、RemoteAgentEditorScreen、RemoteCoordinator 等；`a89c8f348a`（新建会话分段卡片）因 `EtaRows.kt` 冲突未同步。
- 本版（etaexp.330）：同步 Sam 52bcff5efd——mobile-actions 在 GPU/NPU 空输出时自动回落 CPU，并补全链路日志。同批其余条目（纯对话开关、API Key 目录下架标记、Kimi 顶栏菜单、小米超级岛分组、选择器模型类型）都与本 fork 冲突。
- 本版（etaexp.329）：Provider API Key 解密失败不再静默——`ProviderSecretCipher.decrypt` 从 `getOrDefault("")` 改 `getOrElse`，失败时打一条 warn（Keystore 密钥可能已丢失，需重填），空串行为不变；密文仍留在 `model_providers.api_key`，不会被覆盖。
- 本版（etaexp.328）：同步 Mangi 145ad25f36——packaging 排除运行期不读取的库内资源（commons-codec 的 language 规则目录、kotlin 的 kotlin_builtins 元数据、DebugProbesKt.bin）。Mangi 另一条 3a22689703（SteppedAnimationClock 30fps 步进）无法套：本 fork 没有 browser/ChatBrowserDockStage、chat/AgentWorkProcess 等 7 个文件。
- 本版（etaexp.327）：同步 Sam-Fic 的 3 个小补丁（上游已到 v5.9.0，这波 40+ 提交里只有这 3 条能干净套上）：`14d5cee7c9` 下拉菜单 Popup 补最小宽度、`74b154733b` 缺 sherpa JNI 运行库时不再崩进程而降级成可提示的失败、`b8eb7326f0` Linux 环境挂载失败时给出可执行的降级提示。其余（HAPI 远程、reasoning 档位、mobile-actions、模型选择器改动、浮窗动画）与本 fork 差异过大或冲突。
- 本版（etaexp.326）：会议接 AppState——`AgentAppState` 新增 `meetings` 状态与 `refreshMeetingsNow/saveMeeting/deleteMeeting`（`MeetingStore` 懒建，读写同步刷新 state）；`MeetingListScreen` 不再自建 store / 不再用 LocalContext，改读 `agentState.meetings`、增删改都走 agentState；`AgentAppRoot` 传 `agentState`。
- 本版（etaexp.325）：会议参与人的立场可改——展开卡片每位参与人两枚按钮（「名字 · 模型」与「立场」，立场为空时显示「+ 立场」），点立场弹对话框改 persona 并落盘；改完下一次发言的提示词就用新立场。
- 本版（etaexp.324）：会议纪要可复制——展开卡片底部改成左「复制纪要」右「删除」，点复制把 `MeetingPolicy.minutes` 全文放入剪贴板并显示「已复制」。
- 本版（etaexp.323）：Gemini Helium 登记——「Google Gemini（对话）」一键预设的内置模型多了 gemini-helium（显示 Gemini Helium，text+image）。本仓没有 Mangi 888f1fa24e 删的那个代际白名单，也没有 Vertex 与思考档位代码，所以只做预设登记；已经装过 Gemini 预设的条目会被去重直接复用，不追加新模型。
- 本版（etaexp.322）：同 321（8K 档位）——321 的 CI 红了 1 例老测试（它拿「9:16 + 8k 应报错」当未配置档位的例子），修完改为 7k 后随 322 一起发。
- 本版（etaexp.321）：借 Mangi-11/Eta 的 8K 生图思路，在本仓原有分辨率档位体系上加「8K」——`ImageResolutionTier` 新增 `extreme`（别名 8k；legacy 回 8k；label 资源 `image_resolution_extreme` 三语：Extreme / 极清 / 极清），`ImageTargetSize` 映射 8k→8192，自然语言里的「极清/8K/extreme resolution」也能被识别。单测 2 例。
- 本版（etaexp.320）：会议参与人可各自指定模型——展开卡片里每位参与人一行按钮（「名字 · 当前模型/默认模型」），点开列出所有已启用模型（来自 ProviderRepository.allProviders() 的 displayName），选中写回 `participant.providerId/modelId` 并落盘；发言时 `MeetingModelSpeaker` 就用这个模型，没指定则回落设置里的默认。
- 本版（etaexp.319）：会议纪要排版收拾——`MeetingPolicy.minutes` 去掉 Markdown 符号（首行标题、「第 1 轮」、「决议」），卡片里「删除」右对齐；对应单测断言同步。
- 本版（etaexp.318）：会议「再来一场」——已收尾的会议卡片上多一个「再来一场」，复制成新会议（标题/议题/参与人/轮数原样，turns 与决议清空、状态回到 DRAFT）并立即展开。
- 本版（etaexp.317）：会议轮数可配——新建对话框加「轮数（1-12）」输入（默认 3，非数字或越界时创建按钮禁用）。
- 本版（etaexp.316）：把「名字:立场」的解析抽成 `MeetingParticipantParser.parse`（纯函数）并补 4 个单测（中英文冒号 / 没写立场 / 立场里带冒号 / 全角逗号与空项）；新建对话框改调它。真机已确认 315 的删除按钮可用；该行文字在真机被系统中文 IME 改写 `input text`，所以解析正确性由单测兜住。
- 本版（etaexp.315）：会议第七/八步——① 新建对话框的参与人支持「名字:立场」（中文冒号亦可），立场写进 persona 并进发言提示；② 会议卡片展开底部加「删除」，删除即时落盘并刷新列表。
- 本版（etaexp.314）：修 313 真机暴露的一处死路——已收尾（CONCLUDED）且 `resolution` 为空的会议，展开卡片里只剩「已收尾」文字、没有按钮，决议永远补不出来。现在「已收尾」旁显示「生成决议」。
- 本版（etaexp.313）：多智能体会议第六步——收尾后自动让主持人归纳决议（`MeetingPrompts.moderatorSummary`），写回 `resolution`，纪要里多出「## 决议」段；只在 CONCLUDED 且 resolution 为空时补一次。
- 本版（etaexp.312）：多智能体会议第五步——会议能真的开起来了。卡片展开后有「下一位发言」「开到结束」两个按钮：按 MeetingRunner + MeetingModelSpeaker 逐位叫模型（参与人没填模型时回落设置里选的默认提供商/模型），发言落盘到 turns，达到轮数上限自动收尾并显示「已收尾」；失败原因（例如参与人没有可用模型）以红字显示在列表上方。决议生成（moderatorSummary）尚未接。
- 本版（etaexp.311）：修 310 的设计系统违规（会议页改用 EtaDimens 令牌，不裸写 dp），并把会议列表页真正发出来。
- 本版（etaexp.310）：多智能体会议第四步——能看见了：新路由 `AppRoute.Meetings` + `MeetingListScreen`（角色卡页顶栏「多智能体会议」进入）；列表卡片显示标题/议题/参与人，点开看纪要（`MeetingPolicy.minutes`）；右上角 `+` 新建对话框（标题/议题/参与人逗号分隔至少 2 位）→ 落到 `meetings/<id>.json`。开会与发言按钮仍未接。\n- 本版（etaexp.309）：多智能体会议第三步——模型适配器 `MeetingModelSpeaker`。把运行器的 `speak(MeetingPrompt)` 接到 `ModelFeatureCompletion.complete`；`configFor` 决定每位参与人用哪个 `ModelConfig`，返回 null 时直接报错「参与人「X」没有可用模型」——不静默借用别人的模型。尚未接 UI / AppState。\n- 本版（etaexp.308）：多智能体会议第二步——主持人与发言者提示词、会议运行器。`MeetingPrompts.speaker` 把参与人立场 / 议题 / 历史（只作素材、不当指令）拼成一次调用；`moderatorSummary` 归纳共识、分歧与决议；`MeetingRunner` 用 `speak(MeetingPrompt) -> String` 注入模型调用——`runTurn` 每次取 `nextTurn` 那位、空发言不推进；`runToEnd` 开到没有下一位发言者，空发言/异常立刻停（不空转、不吞异常）。单测 5 例。\n- 本版（etaexp.307）：多智能体会议第一步——数据模型与持久化。`Meeting`（标题/议题/参与人 2–8/最大轮数 1–12/发言/决议）与 `MeetingStatus`；`MeetingPolicy`：`nextTurn` 按参与人环形推进（不落游标，全从 turns 推导）、`appendTurn` 满轮自动收尾、`conclude`、`minutes` 导出纪要；`MeetingStore` 一场一个 `files/meetings/<id>.json`，坏文件按跳过处理。单测 6 例。\n- 本版（etaexp.306）：同步上游三小项——① 米家设置页无状态时不再渲染空占位（消除开关卡与房间卡的双倍间距，13ea699f81）；② 米家账号授权组沉到设置页底部（低频操作，eda791a2d1）；③ 修 `trace_chars_wan` 三语占位符不一致（8998f2cdf1）。另修 python 契约 `test_webview_renderer_exit_contract`：284 合并登录 WebView 后 `WebViewClient` 已移到 `OAuthLoginWebView.kt`，契约期望集合没跟上——CI 只跑 Gradle 单测，这处红此前一直没被发现。\n- 本版（etaexp.305）：同步上游 `perf(chats)`（56fa7f1364）——会话管理页成员行改为懒挂载。此前收起卡里 `visible = false` 的成员行同样被组合与测量，会话多时打开该页首帧要同步组合几百行、导航转场被拖掉；现在首次展开前只组合父行，首次展开先以 0 高度挂载、下一帧再放开（展开动画照旧）。\n- 本版（etaexp.304）：内存压力观测。`EtaApp` 现在实现 `onTrimMemory`：系统下发内存回调时记一行 `level / pssKb / javaKb / nativeKb / swapPssKb`——12-17 13:36 主进程被 `LOW_MEMORY` 结束，事后才知道 native heap 的 SwapPss 有 477 MB、Java 堆才 123 MB；有了这行，下次能在被杀前看到是哪一段在涨。语音引擎的释放已由 `OfflineSpeechPrewarm.onTrimMemory` 负责，不重复。\n- 本版（etaexp.303）：会话列表小字里的模型改为解析 `displayName`——会话存的是 `Model.id`（可能是 UUID），此前被过滤掉只剩助手名「Eta」。现在每行显示「角色卡 · 助手 · 模型名」；没绑卡且全局卡也空时只显示「助手 · 模型名」。\n- 本版（etaexp.302）：修 301 的两处界面问题——① 会话列表小字与标题重叠（ListItem 的 content 槽只能放一个 composable，标题与「角色卡 · 助手 · 模型」必须包进 Column）；② 模型 id 是 UUID 时不显示那串 32 位字符，避免每行多出一串乱码。\n- 本版（etaexp.301）：① 会话列表每行多一行小字，显示这个会话实际生效的「角色卡 · 助手 · 模型」（按绑定/回落全局解析，缓存 key 一并纳入，绑定或全局卡一变就刷新）；② 设置里的「角色卡」入口从「Agent 工具能力」搬到「扩展」分组最前，不再要翻到底才找到。
- 本版（etaexp.300）：角色卡绑定支持三态——未设置（回落全局卡）/ 绑定某卡（书签）/「本会话不使用角色」（哨兵 `__none__`，明确不注入任何角色、也不被全局卡影响）。角色卡页顶部新增「本会话不使用角色」开关并显示当前处于哪一态；发送与开场白统一走 `resolveCardId` 解析最终生效卡。\n- 本版（etaexp.299）：修「新开会话后角色不生效」。新会话现在继承上一条会话的角色绑定，并按该卡写开场白；只有上一条没绑过才回落到全局选用卡。此前开场白只认全局卡，绑在旧对话上的卡在新会话里既不绑定也不开场。\n- 本版（etaexp.298）：roleplay 第二步——绑定角色卡到当前对话时，若该对话还没有消息、卡里有开场白，立刻把开场白写成首条助手消息（绑定与开场白合成一个动作，不用等一轮回答才看到角色语气）；已有消息的对话不动。设定块与世界书注入已在 295 改成「绑定卡优先、没有绑定才回落全局卡」。\n- 本版（etaexp.297）：语音会话结束即释放识别模型。最后一个会话租约归还时立刻关闭离线引擎，并记一行 `Offline speech engine released after session end`。此前 `releaseIdleIfUnused()` 写好了却**没有任何调用点**，模型只能一直常驻，直到进程被系统按 `LOW_MEMORY` 回收（真机 20:28 就发生过一次）。只有显式打开「启动即预加载」时才保留常驻——那正是该开关的语义。\n- 本版（etaexp.296）：标题生成失败也进 ExtCall 诊断时间线（`scope=title`，`status=0` 表示非 HTTP 类失败）。此前只有一行「标题生成失败，保留本地标题」的 W 日志，排查「为什么标题一直是本地默认」时没有任何线索。\n- 本版（etaexp.295）：roleplay 第一步——角色卡支持**按对话绑定**。角色卡列表每张卡多出书签按钮，可把该卡绑定到当前对话（`files/character_cards/bindings.json`）；发消息时优先用绑定卡，没有绑定才回落到原来的全局选定卡，A 对话的角色不会再串到 B 对话。绑定文件损坏按「无绑定」处理，不会挡住发送。\n- 本版（etaexp.294）：备份界面把 Linux 工作区体积也列出来，并给出「两项合计约 X」。此前只报环境本体（动辄几个 GB），工作区那几百 MB 看不见，勾上「包含 Linux 环境」直接导出才发现包有 3.6 GB。\n- 本版（etaexp.293）：修备份导出被符号链接整包打红。Linux 工作区里的 `.l2s.tmp_idx_*` 是工具生成的临时索引链接（不是用户数据），导出时撞上就整体失败，`lastBackupError` 记的正是「备份目录不支持符号链接」。现在导出侧遇到符号链接改为跳过并写日志（`backup export: symlink skipped: …`），其余条目照常打包；附件缺失或非普通文件仍按错误处理。\n- 本版（etaexp.292）：恢复备份时 Linux 环境与已下载模型失败不再拖垮整包。这两类都是可重建缓存，失败改为跳过并在导入结果里逐条列出原因（`skippedEntries`，导入提示会显示「已跳过以下可选项目」），核心数据仍原子提交、不受影响；解包失败会清掉半解包的 rootfs，不留「看似存在、实际不可用」的环境。归档里的后端/发行版名仍按坏包级致命校验处理。\n- 本版（etaexp.291）：从上游同步两处恢复链路修复。① 备份暂存白名单放行 `recipes/*.json`——导出侧从 schema 7 起把模型自建配方写成该路径，导入侧不认它，只要备份里带一条配方就会在暂存阶段被整包拒绝；② 导入前查询 Agent Runtime 状态时，冷启动 / 绑定竞态导致的 `Unavailable` 先重试 2 次（间隔 800ms），仍不可用则记日志按空闲放行——全新安装（尚无 runtime，或 LSPosed 尚未启用本包）继续拒绝只会把用户卡在无法迁移的状态；已知有活跃 run 仍照旧拦截。\n- 本版（etaexp.290）：拆掉数据库测试的重试兜底。`DispatchSchemaDriftMigrationTest`、`EtaDatabaseIdentityRecoveryTest`、`EtaConversationAnalysisTest` 三处曾用 `DatabaseTestRetryRule` 把偶发红压成绿；286 的种子库独立文件名与 UUID 库名已经从根上消除了同路径连接竞争，所以移除规则并删除该类——此后这两类用例真红就是真红，不再有「重试第二次碰巧过了」。\n- 本版（etaexp.289）：新增外部请求统一诊断出口 `ExternalCallDiagnostics`。失败写 `ExtCall fail scope/path/status/body(≤240)`，成功写 `ExtCall ok scope/path/ms`，统一前缀便于用一条时间线还原问题；米家的 401 与成功同步都已改走它——此前只有失败留痕，成功无记录，排查「为什么没同步出设备」只能靠 prefs 体积反推。这版只是把「复现完证据就没了」这个坑堵上，不改任何业务行为。\n- 本版（etaexp.288）：修米家 401 的真正原因——`passport validate token fail, code:96008`。调用米家 API 时 `Authorization` 头写成了 `Bearer $token`（带空格），而小米官方 `xiaomi_home` 集成用的是 `Bearer{token}`（**无空格**）；passport 按固定偏移切 token，多一个空格就整体错位。已按官方实现改为无空格。\n- 本版（etaexp.287）：米家 401 落盘取证。401 时把 `path` / `host` / `biz` / `app` 与响应体前 240 字写进应用日志，并把服务端原话附进 `mijia_last_error`——此前界面提示一闪而过、prefs 随后被覆盖，复现完就再也看不到服务端到底在拒绝什么。\n- 本版（etaexp.286）：根治 `DispatchSchemaDriftMigrationTest` 的随机红。① `purgeProductionDatabase` 里 `-wal` / `-shm` / `-journal` 的路径写成了字面量（漏了模板转义），等于从没删过旁路文件，残留连接一次 checkpoint 就能把旧版本写回主路径——这正是 `expected:<44> but was:<5>` 的来源；② 种子库改用独立文件名（`…-seed-vN` / `…-seed5`），关连接后再复制到目标名，目标路径此前没有连接打开过，Room 不会命中同名旧连接缓存。285 因该 flake 未发布，本版一并带上米家的 uid 落库与 401 诊断。\n- 本版（etaexp.285）：米家直连两处修正。① 授权换到 token 后把服务端返回的 `uid` 写进本地状态——此前只沿用授权前的旧值，库里 `uid` 恒为空串，设置页却显示「UID：已绑定」；② 401 失败时把服务端 `message`/`error` 前 120 字附在提示后面，此前只有一个状态码，分不清是 token 类型不对、bizId 不匹配还是缺 clientSign。401 根因尚未确定，等下次授权复现后按新提示定位。\n- 本版（etaexp.284）：应用内登录 WebView 合并成一套实现。小米授权页与插件登录对话框此前各写一份 UA / JS / Cookie / 混合内容 / 渲染进程兜底配置，收紧一处另一处就跟不上；现在统一走 `createOAuthLoginWebView`，安全策略只有一份：混合内容一律拒绝、TLS 错误直接拒绝、file/content 协议关闭、渲染进程退出自行兜住并销毁死 WebView、非 http(s) 协议拦截。两处只保留各自的 UA、缩放与错误文案。\n- 本版（etaexp.283）：分层记忆改为按天自动结算——读取记忆时若距上次结算已满 24 小时，先跑一次衰减与晋升再返回。此前只在写记忆时结算，长期只聊天、从不写记忆的助手权重永远不动，分层只对「爱写记忆的助手」生效。节流保证最多每天一次写盘，同一天内注入内容逐字节稳定；时钟被往回调时也会补一次结算，不会卡死。\n- 本版（etaexp.282）：重新收录会刷新已有条目的正文。此前按 id 判重，而 id 是「标题+正文」的哈希：改一个字就多出一条，281 之前收录的条目也永远带着 Markdown 前缀洗不掉。改为按小节标题认同一条记忆——层级、权重、命中数照旧保留，正文按最新清洗结果更新。\n- 本版（etaexp.281）：分层条目收录时清洗正文——去掉行首的「- 」「* 」「#」与空行，两行摘要不再被 Markdown 前缀挤到省略号后面；记忆页在「五层记忆」下补一行图例，说明 w 是权重（30 天没用到掉 10 点）、hits 是被引用次数、↑ 升层 ↓ 降层。\n- 本版（etaexp.280）：修分层条目没有卡片底色、看着像从「五层记忆」里掉出来的问题——每条记忆改用标准分段行（上排层号·权重·命中数，中间标题，正文两行截断，右侧 ↑/↓/删除），与「从 MEMORY.md 收录」「启用记忆」同一套表面与圆角。\n- 本版（etaexp.279）：记忆页接入五层视图——每条记忆显示层号、权重与命中数，可手动升层 / 降层 / 删除；在 L2 上手动升层即视为人工确认，结算时才会允许进入 L3。另加「从 MEMORY.md 收录」：用户手写的每个「# 」小节收成一条 L0 记忆，分层视图从此有料可用。\n- 本版（etaexp.278）：五层记忆落地——L0 原文 / L1 摘要 / L2 画像 / L3 规则 / L4 长期。同一条事实按命中次数、存续天数与权重逐层晋升（L2→L3 必须人工确认）；30 天没被引用扣 10 点权重，跌破 20 降一层，L0 权重归零即淘汰。分层走独立预算注入系统提示（<memory_tiers>），会话 pin 把分层指纹一并纳入，刚晋升的 L4 当轮就能进上下文。\n- 本版（etaexp.277）：修 CI 发版被外部限流打红——Robolectric 运行时自己从 Maven Central 下载 android-all jar，被 HTTP 429 拒绝后 221 个用例在 classMethod 阶段全部假红，看起来像代码挂了。单测进程改走 Google 托管的 Maven Central 镜像，并缓存 Maven 本地仓库；失败诊断也会把 429 判成环境性失败。\n- 本版（etaexp.276）：HTTP 400 不再重发同一条请求，也不再伪装成「正在重连」——它几乎都是上下文过长，重发必然同样失败；错误提示改为直接告知可新开会话或压缩上下文，并附服务端原话。\n- 本版（etaexp.275）：插件列表的登录状态改为保存后立即刷新——登录态存在 SharedPreferences 里不是 Compose state，之前保存完回到列表仍显示「去登录」，看起来像没登录成功。\n- 本版（etaexp.274）：修 auth 声明没有写进 registry 的问题——安装时 manifest 的 auth 块被丢掉，读回来是 null，插件列表因此不显示登录入口，连接器装上了却永远登录不了。\n- 本版（etaexp.273）：支持 token 类鉴权——GitHub 连接器现在能启用了。manifest 的 auth.fields 解析、凭据填写框（secret 字段用密码样式）、PluginAuthStore 按字段存取、宿主 auth.getField 与 JS 的 Eta.auth.getField。Gitee/GitHub 这类用 PAT 的站点不必再走网页登录。\n- 本版（etaexp.272）：移植四个内置连接器（Pixiv 插画 / GitHub / 小红书 / B站），插件中心可一键启用；同时支持 manifest 的 check_cookie——登录后要求 Cookie 里真的出现该键（如 PHPSESSID），避免把游客态误判成已登录。\n- 本版（etaexp.271）：会话统计条改成紧凑写法并加浅底色，不再和输入工具栏、翻页按钮挤在一起。\n- 本版（etaexp.270）：修插件的 JNI 宿主桥被 R8 改名导致工具注册失败——C 层按方法名调用 HostBridge.call，release 构建里名字被改写后会抛 NoSuchMethodError，插件的工具一个都注册不上。已加 keep 规则。\n- 本版（etaexp.269）：修插件列表登录入口的编译错误——登录回调改由行组件参数传入，不再引用主函数局部状态。\n- 本版（etaexp.268）：插件工具发现失败不再静默——入口脚本执行失败或抛异常都会写进日志，便于定位「插件装好了但模型看不到工具」。\n- 本版（etaexp.267）：插件列表给需要登录态的插件加「去登录 / 已登录·重新登录」入口与当前站点说明——此前登录对话框虽然写好了但没有入口，等于用不到。\n- 本版（etaexp.266）：修自定义连接器表单没有背景的问题——Dialog 默认透明，内容直接叠在插件页上导致文字重叠；现在用 Surface 包住并使用大圆角与表面色。\n- 本版（etaexp.265）：连接器的两个新页面改用 EtaDimens 间距令牌（设计系统规则要求 screens 下的 Composable 不写死尺寸）。\n- 本版（etaexp.264）：移除 settings 里的 foojay-resolver-convention 插件——CI 已由 setup-java 预装 JDK，它是纯冗余依赖，却让每次构建都要在配置阶段多解析一次 Plugin Portal（曾连续两次 24 秒构建失败）。\n- 本版（etaexp.263）：插件中心新增「自定义网站连接器」入口——填站点名与登录页地址即可生成并安装插件；生成结果打成内存 zip 走与本地导入完全相同的校验与授权通道。连接器中心从生成到登录到抓取全链路打通。\n- 本版（etaexp.262）：移植零代码自定义网站连接器生成器，并补齐它依赖的三项宿主能力——http.request 的 useAuth（自动附登录 Cookie，受 auth 权限与 cookie_domains 双门禁）、http.download（远程文件落插件私有目录）、auth.isConnected。生成器与插件接口契约至此对齐。（生成入口 UI 下一步）\n- 本版（etaexp.261）：连接器中心第三步——插件 JS 运行时可用登录态。宿主新增 auth.cookie / auth.status，JS 侧暴露 Eta.auth.cookie(domain) 与 Eta.auth.status()；只有申请了 auth 权限的插件才拿得到，且只能取自己在 cookie_domains 里声明过的站点。连接器中心三步至此闭环。\n- 本版（etaexp.260）：连接器中心第二步——插件网页登录对话框（应用内 WebView 登录，登录后按声明的域名抓 Cookie 存入插件隔离空间）、登录态存储 PluginAuthStore、安装确认页明确提示「该插件要求复用网页登录态」与登录页地址。（Cookie 注入 JS 运行时尚未实现）\n- 本版（etaexp.259）：连接器中心第一步——支持插件 manifest 的 auth 块解析与生效校验。只接受 type=web_login，要求 login_url 是完整网址、permissions 里同时申请 auth；不支持的类型在安装阶段就报错，不会装上一个跑不了的连接器。（登录 UI 与 Cookie 注入尚未实现）
- 本版（etaexp.258）：空 SSE 连接自动重试——上游返回 200 但一个事件都没到时，不再当成「模型无话可说」静默结束，而是转成可重试失败交给既有的重连机制；此前只写一行 events=0 的警告就让这轮空着结束。
- 本版（etaexp.257）：修崩溃浮窗的编译错误——上下文对象原本是局部变量，改为按参数传入。
- 本版（etaexp.256）：新增崩溃浮窗服务（独立 :crash 进程）——冷启动秒退被系统后台启动限制挡掉时，自救页起不来，浮窗仍能露出异常摘要、日志路径与「复制日志路径／查看详情」；Activity 起不来才走浮窗，两条都失败才算无提示。
- 本版（etaexp.255）：会话统计小条改为左对齐，不再和画廊/预览的翻页按钮叠字。
- 本版（etaexp.254）：image_search 的返回里多一个 display_block 字段（拼好的 imagegrid 块），工具描述要求模型原样贴出——搜图结果直接变成可滑动的画廊，而不是一串链接。
- 本版（etaexp.253）：回退 generate_image 描述里新增的那句——它是常驻基础工具，加一句就让 screen-off 前缀顶穿预算；「找图不是生图」的区分改由 image_search 自身的描述与系统提示承担。
- 本版（etaexp.252）：继续压缩 image_search 的 schema 与提示文案（上界只差 4 token），常驻前缀回到预算内。
- 本版（etaexp.251）：压缩搜图相关文案，把常驻前缀重新压回 6150 token 上界之内（screen-off 预算测试）。
- 本版（etaexp.250）：网页工具组的组说明补上「可检索现成网页图片」——延迟加载模式下模型在组清单里就能看到搜图能力，不必先猜哪个组里有它；不占工具 schema，也不提工具名。
- 本版（etaexp.249）：网页读取改用信任用户 CA 的独立 HTTP client——挂着抓包代理时，代理的 MITM 证书装在用户 CA 里，系统 CA 校验会直接握手失败，image_search / fetch_url / web_search 全受影响；模型 API 链路不受影响。
- 本版（etaexp.248）：让「找图」走搜图而不是生图——image_search 描述明确「检索现成图片、不是生成」，generate_image 描述补「只在要新图时用」，系统提示在 image_search 下发时加一句区分指引。
- 本版（etaexp.247）：补 image_search 的权限需求登记——每个注册工具必须恰好有一条需求记录，缺了会让工具目录投影直接抛异常。
- 本版（etaexp.246）：修 image_search 接线带来的测试断言——浏览器组测试集合补上该工具，组说明不写工具名以守住提示与声明的一致性。
- 本版（etaexp.245）：修编译错误——补 image_search catalog 的 import，恢复缩略图条的参数名，缩略图条改用可收缩列表。
- 本版（etaexp.244）：重新启用网络图片检索 image_search——补上执行器、工具组登记、权限门禁（浏览器工具关掉即拒绝）与图标映射；描述压到一句以守住常驻前缀预算。
- 本版（etaexp.243）：图片预览加载失败时给出「重试」与「移除」——重试会先清掉该图的磁盘缓存再重新拉取，移除把这张图从预览列表里摘掉（全部移除后自动关闭预览）。
- 本版（etaexp.242）：修 UA 常量的字符串拼接写法（加号放到行尾），这是 236–239 构建失败的最后一个原因。
- 本版（etaexp.241）：补齐图片磁盘缓存缺失的目录与上限常量（236–239 的构建失败均源于此）。
- 本版（etaexp.240）：修编译错误——补回图片下载缺失的浏览器 UA 常量，修正统计卡片插入处造成的注解错位。
- 本版（etaexp.239）：聊天输入区上方新增会话统计小条——显示轮次、工具调用次数与模型用时，点击展开完整明细；没有数据时不占用空间。
- 本版（etaexp.238）：聊天网络图片加磁盘缓存（SHA-256 命名、64MiB 上限、按最久未用淘汰），重复进入会话不再重复下载同一张图，减少图床限流与流量消耗。
- 本版（etaexp.237）：新增图片画廊块——回复里放 imagegrid 代码块（JSON）即渲染成单图高清卡或横向滑动画廊，带页码指示与说明文字；加载失败/防盗链由既有图片加载链路处理，点击可看大图。
- 本版（etaexp.236）：用量统计页顶部新增「本次运行」实时卡片——轮次、工具调用次数、模型用时、工具用时、首 token 平均、输入/输出 token、输出速度，每秒刷新；数据只在内存里，进程重启清零。
- 本版（etaexp.235）：新增会话运行统计的数据层——从既有事件流聚合模型耗时、工具调用次数与累计耗时、首 token 延迟、输入/输出 token；回放不计入，进程内按会话分桶。
- 本版（etaexp.234）：聊天网络图片下载不再发裸请求——补浏览器 UA、Accept-Language，按「站点推断 Referer → 源站 Referer → 无 Referer」重试（仅 401/403/406 才换），并复用内置浏览器 Cookie 取登录可见图。
- 本版（etaexp.233）：为照片选择器回退补单测——覆盖 picker URI 识别、文档/媒体库 URI 不误判、大小写与空白、空输入，以及无订阅者时不吞错误。
- 本版（etaexp.232）：移植上游 v4.2.1 的照片选择器回退——系统相册交出的 URI 读不到、或相册启动失败时，自动改用文档选择器重新选图并给出提示，不再只弹「读取图片失败」。
- 本版（etaexp.231）：推定类能力标签加「?」后缀——看图?、生图?、生视频?、长/中上下文? 表示依据是名称匹配或远端目录的不可靠字段；看图、看视频、推理、极速、Responses/Messages 不带后缀，来自显式配置或协议事实。
- 本版（etaexp.230）：模型能力标签补到所有模型选择器——语音合成与上下文压缩的选择对话框此前只有模型名，现在与聊天选择器共用同一套标签。
- 本版（etaexp.229）：修模型标签把「推定」当「事实」——支持看图原本是黑名单推定的默认值，导致所有模型都标「看图」；现在只有显式开关／附件标记／声明含图输入模态才标「看图」，其余标「可试看图」。
- 本版（etaexp.228）：修 226/227 的编译错误（ProviderRepository 用了未导入的 Prefs，并且 getStringSet 的类型推断失败）；含内置提供商可删+墓碑、能力标签补全。
- 本版（etaexp.227）：模型能力标签补全——除看图/生图/生视频/看视频外，新增「推理」「极速」「Responses / Messages」端点标记，并把上下文档位细分为长（≥200k）/中（≥100k）。
- 本版（etaexp.226）：内置提供商真正可删——放开 deleteProvider 的内置拦截，并记录删除墓碑，避免下次启动被「补齐缺失内置」加回来；「恢复内置提供商」改为先清墓碑再补齐。
- 本版（etaexp.225）：①补齐 MediaIndexService 的 watchdog 定时器与常量定义并实现系统前台服务超时回调，索引超时改为自行收尾（此前会抛 ForegroundServiceDidNotStopInTime 直接杀掉进程）；②内置提供商现在也能长按选中删除（误删可用「恢复内置提供商」补回）。
- 本版（etaexp.224）：修设置行图标契约——两个新入口的图标改用 SettingsIcons.of(key)，此前直接写 Icons.Rounded.* 触发 DesignSystemRulesTest 失败。
- 本版（etaexp.223）：修远端目录开关「怎么点都显示关闭」——写入走 localAgent 而 isEnabled 读 remote，属写本地读远程；界面与仓储层统一改为读写 localAgent，开关状态与远端目录实际生效同步。
- 本版（etaexp.222）：修 221 的 SettingsCatalog 括号错误（插入目录条目时多写了一个 add( 并吞掉原条目外层），编译已恢复。
- 本版（etaexp.221）：修远端目录开关重启后被改回关闭——该键属数据源开关，已排除在增强页开关历史快照之外；同时把「待确认的终端动作」「指令注入工作台」收录进设置搜索目录并补齐宽屏列表映射。
- 本版（etaexp.220）：修「从远端目录更新内置提供商」点击后界面不变化——开关值改为 Compose state，点击写入设置后同步更新并触发重组。
- 本版（etaexp.219）：能力标签补到「模型与助手」弹窗——186 当时只改了旧下拉菜单（AgentChatModelControls），而聊天输入区实际用的是 ModelPickerCheckRow，本版给共享行组件加副标题并传入标签。
- 本版（etaexp.218）：审批收件箱每条加「复制」按钮——终端条目复制命令原文，其它条目复制参数摘要，方便手动处理。
- 本版（etaexp.217）：会话级指令模板生效——注入时用会话标识（与记忆 pin、工具加载模式同一来源）匹配，不再只认全局模板。
- 本版（etaexp.216）：把指令注入工作台的模板真正接进提示词——启用的模板作为一条独立 system 消息追加在工具规则之后、历史之前；没有启用模板时完全不注入，空配置下行为与上一版一致。
- 本版（etaexp.215）：新增「指令注入工作台」——把常用的附加指令存成模板，按全局或指定会话启用，启用后会追加到系统提示末尾（不改写内置规则），单条 2000 字、合计 4000 字上限。
- 本版（etaexp.214）：待确认队列升级为「全工具审批收件箱」——任何被危险策略拦下的调用都会入队；终端类仍可确认后执行，其它工具只记录「工具名 + 参数摘要」（页面对它们不给执行按钮）。
- 本版（etaexp.213）：崩溃自救页顶部内边距改按系统状态栏 insets 计算（写死 48dp 在高状态栏机型上会压住副标题）。
- 本版（etaexp.212）：补齐崩溃自救页的 8 个字符串资源（默认 / zh-Hans / zh-Hant 三套），211 的编译错误全部消除。
- 本版（etaexp.211）：清理 209/210 里残留的 git 冲突标记（build.gradle.kts / README / README_EN / ToolPresentation）——之前 revert 的冲突标记被一起提交了，导致 gradle 解析失败；本版含崩溃自救页与 image_search 暂停下发。
- 本版（etaexp.210）：移植上游 v4.2.0 的崩溃自救页（CrashReportStore + :crash 独立进程 Activity）——崩溃/被系统杀掉后可查看诊断信息并一键复制或分享诊断包；应用启动时安装捕获钩子并检查上次系统退出原因。
- 本版（etaexp.209）：暂停 image_search 的下发（工具声明与图标映射暂时关闭，实现保留在仓库里），目的是先把 CI 恢复到干净状态；该功能待本地能跑单测后再重新接线。
- 本版（etaexp.208）：image_search 暂不挂进 web 组 toolNames（避免影响 tools_use_group 的内层工具索引），仍随 browserTools 开关下发并保留图标与执行分支。
- 本版（etaexp.207）：image_search 描述从 690 字符压到 193——全工具描述共用 47.5k token 的 prefix 预算，原描述把 ContextOverheadBudgetTest 顶破，连带一批 group_call 断言拿到 INVALID_ARGUMENT。
- 本版（etaexp.206）：把 image_search 同步进 AgentToolCatalogTest 的 BROWSER_TOOLS 期望集合（新增工具必须登记）。
- 本版（etaexp.205）：修 203/204 的契约破坏——image_search 属 web 组，必须放在 browserTools 开关块内，此前加在块外导致「开关组合产生精确工具全集」等一批断言失败。
- 本版（etaexp.204）：修 203 的语法错误（ToolPresentation 里 image_search 的图标映射写成了 => ，应为 ->）。
- 本版（etaexp.203）：image_search 工具上线——网络搜图（Bing 图搜 / Pixiv Cookie 源）返回图片地址与元数据，归入「网页」组并配专属图标；结果暂以列表返回，叠卡图集渲染在下一版。
- 本版（etaexp.202）：待确认动作条目补发丝边框——该主题下卡片底色与页面背景接近，单靠底色看不出边界。
- 本版（etaexp.201）：移植上游 v4.2.0 的搜图实现 PublicImageSearch（Bing 图搜 + Pixiv Cookie 源，含去重与画幅推断）；本版只落实现，工具注册与富块渲染在后续版本接入。
- 本版（etaexp.200）：含换行或超过 300 字符的命令在待确认页一律不给执行按钮（多行脚本关键字匹配覆盖不到，人工复核更稳）。
- 本版（etaexp.199）：待确认动作页可读性——拦截原因只保留首句（不再整段操作指引）、显示“X 分钟前提出”、条目改成带底色与圆角的卡片。
- 本版（etaexp.198）：把新路由补进 AgentNavigator 的显式路由表（AgentNavigatorRouteTableTest 要求每个 AppRoute 子类都登记），197 的编译问题已全部修完。
- 本版（etaexp.197）：修 196 剩余编译问题——items 内不再套 item、补 padding 导入、路由用 popRoute、标题映射与帧诊断映射补 PendingTerminalActions 分支。
- 本版（etaexp.196）：修 195 的编译错误——EtaDimens 在 ui.adaptive 包下、SectionCard 不是共享组件（改为本页私有实现），并补回 items 里的一层 item。
- 本版（etaexp.195）：上线「待确认的终端动作」页面（设置 → 运行环境）——列出被拦下的命令，可由你勾选确认后以 root 执行；高危命令（rm -rf /、dd、mkfs、pm uninstall 等）只展示不给执行按钮；执行结果回写该条目。
- 本版（etaexp.194）：修 191 引入的默认值快照不一致——新增的 builtin_catalog_remote 需要同步进 PrefsDefaultsTest 的期望表，否则 defaultsMatchRecommendedInitialSettings 会红。
- 本版（etaexp.193）：被危险策略拦下的终端命令现在会落进「待确认」队列（同命令去重、最多 30 条），并写一条 pending_terminal enqueue 日志；模型侧照常失败返回，不获得任何预授权。
- 本版（etaexp.192）：新增「待确认终端动作」队列的存储层（PendingTerminalActionStore）——被拦下的命令可落成条目，由用户在设置页逐条执行，模型不获得任何预授权；UI 与执行接通在下一版。
- 本版（etaexp.191）：远端目录开关上线——设置 → 模型提供商里新增「从远端目录更新内置提供商」一行（默认关闭），打开后启动时拉取新增提供商/模型，失败自动回落内置列表。
- 本版（etaexp.190）：修 189 的编译错误——目录覆盖层返回类型应为 ProviderSetting 接口，context 改用仓库自身的 applicationContext（不再从 EtaApp.serviceInstance 取，那是 Service 不是 Context）。
- 本版（etaexp.189）：把远端目录接进启动合并流程（ensureBuiltInsMerged）——开启时先刷新缓存再取覆盖后的列表，任何失败回落编译期常量；开关仍未打开，启动行为与上一版一致。
- 本版（etaexp.188）：内置提供商远端目录的骨架（BuiltinCatalogOverlay + catalog/builtin-providers.json）：HTTPS 拉取、JSON 校验、7 天缓存、失败回落编译期常量；开关默认关闭，暂不联网。
- 本版（etaexp.187）：修 184 的编译问题（ProviderSetting 的字段是 sourceType 而非 source；预设行落在 LazyListScope 扩展里，改用回调参数而不是直接拿 scope），本版一并包含 5 个一键预设、能力过滤收口与选择器能力标签。
- 本版（etaexp.186）：模型选择器每行加能力标签（看图 / 生图 / 生视频 / 看视频 / 长上下文），模型多时不必靠名字猜。
- 本版（etaexp.185）：模型选择器收口——把「要看图 / 排除生图生视频」这类能力要求收进投影器（新增 requireVision、excludeMediaOutput 参数），功能模型页与视觉模型页改用它；以后加新条件不必再改 6 个设置页。
- 本版（etaexp.184）：新增 5 个一键预设提供商——OpenRouter / Groq / xAI(Grok) / Mistral / Together AI；点一下即建好提供商与建议模型，只需再填 Key，同地址已存在时复用不重复建。
- 本版（etaexp.183）：github_account 也挪进「终端」组——模型第一步就能确认登录状态，不必先绕 search_apps / browser_use。
- 本版（etaexp.182）：设置里那一行的摘要改为「实时任务清单进度条、执行位置与副屏」，并补充 progress/进度条 关键词——此前它只叫「任务执行位置」，进度条开关藏在里面很难找到。
- 本版（etaexp.181）：修 180 的编译错误（摘要卡的缩略图代码被误插进思考卡片）；摘要卡现在正确聚合组内图片，收起时也能看到缩略图。
- 本版（etaexp.180）：三处收尾——① 校验器对根级 arguments 也放宽（GitHub 工具此前仍被「类型应为 string」拦下）；② 工作组摘要卡聚合组内工具图片，收起时也能看到缩略图；③ 任务清单进度条在开关开启后对所有会话显示，不再只在流式时出现。
- 本版（etaexp.179）：修掉 178 的编译错误（缩略图那段被误放进思考卡片，思考消息没有 mediaPreviews 字段）；工具卡片的折叠态缩略图保留正确位置。
- 本版（etaexp.178）：工具卡缩略图移到卡片外层——折叠状态就能看到生成的图，不必先点开；含 177 的多选修复（点行真正改变勾选）。
- 本版（etaexp.177）：真正修好提供商多选——点行时只算了新集合却没写回状态，导致勾选永远不变化；现在补上赋值，长按后可以逐个加选、全选后也能单独取消。
- 本版（etaexp.176）：修「多选只能全选、点单行没反应」——勾选框此前与整行各自触发一次切换，点一下等于切换两次；现在勾选框改为只读展示，点击统一由整行处理（提供商列表与模型列表两处）。
- 本版（etaexp.175）：Gemini 一键预设去重——同一地址已存在时直接复用，反复点击不再生成一串重复提供商。
- 本版（etaexp.174）：修延迟组工具被「arguments 类型应为 string」拦下的问题——模型按直觉传对象时，校验器现在对 arguments 放宽（对象与 JSON 字符串都接受，执行侧两种都能解析）。
- 本版（etaexp.173）：修正工具组归属——四个 GitHub 只读工具只属于「终端」组（此前同时登记到扩展组，违反「每个工具最多属于一个组」的契约导致发版被拦）；含 172 的缩略图自适应尺寸。
- 本版（etaexp.172）：工具卡片缩略图按张数自适应——单张铺满气泡宽度（220dp 高），两张 150dp、三张 112dp，壁纸类生成图不再是 96dp 的小方块；点击仍可全屏预览。
- 本版（etaexp.171）：四个 GitHub 只读工具同时登记进「终端」组——实测模型遇到仓库类问题会先打开终端组，原先只在扩展组登记导致它绕道用 curl 查询。
- 本版（etaexp.170）：修缩略图仍不显示的最后一环——解码侧此前只接受内联 data URL，把 169 下发的本地路径全部丢弃；现在 encode/decode 都认绝对路径、file:// 与 content://。
- 本版（etaexp.169）：工具预览只传本地路径，不再在 runtime 进程生成 base64——三张 data URL 会超过 Binder 单次事务 1MB，导致 ToolFinished 事件里的预览字段被整段丢弃（「生成了却一张都看不到」的真正原因）。
- 本版（etaexp.168）：模型能力标签补全——目录只给 text 的模型不再只显示「文本输出」，改为按模型名推断看图/生图/生视频，并新增「看字」「听音频」「可调用工具」标签（仅展示层，不影响请求判定）。
- 本版（etaexp.167）：修复模型提供商列表「多选删除」选不中任何对象——内置提供商此前被排除在多选之外，连勾选框都不出现；现放开多选，并在添加区新增「恢复内置提供商」作为删错兜底。
- 本版（etaexp.166）：失败提示带上具体模型与接口地址（不再只说「请检查接口地址与模型名称」）；修掉 github_actions 对「对象包数组」响应（total_count + workflow_runs）解析为空的问题。
- 本版（etaexp.165）：为四个 GitHub 只读工具补专属图标（上一个版本因图标契约检查未通过而没发出去）。
- 本版（etaexp.164）：GitHub 对接加强——token 改为 AndroidKeyStore + AES-GCM 加密存储（旧明文自动迁移）；github_account 增加在线失效校验（HTTP 401 直接提示重新登录）；新增四个只读工具 github_repo / github_pr / github_issue / github_actions（只发 GET，结果裁剪成摘要）。
- 本版（etaexp.163）：模型提供商新增「Google Gemini（一键预设）」——一次创建对话（OpenAI 兼容端点）与生图（原生端点，gemini-2.5-flash-image）两条，只需再填 AI Studio 的 API Key。
- 本版（etaexp.162）：生图失败提示带上具体模型（服务商 / 模型名），不再只写「请检查模型配置」。
- 本版（etaexp.161）：生成类工具的图片不再回喂模型（模型已从工具结果知道成功），修掉上游 HTTP 400 Unsupported image_url format 导致整轮失败；聊天里的缩略图仍由工具卡片渲染。
- 本版（etaexp.160）：比例尺寸（9:16 等）也落成像素，修掉上游 Invalid image_size（HTTP 400）；工具卡预览落库不再被「只收 data URL」的过滤器清空，重开会话也能看到生成的图。
- 本版（etaexp.159）：修掉 158 里 SSE 诊断分支中把变量引用错写成模板占位的语法错误（158 因此未能发版）。
- 本版（etaexp.158）：修「画好了却看不到」——工具卡片预览在 runtime 进程里因拿不到 App 上下文被清成空，现在退化为下发本地路径（UI 可直接读文件渲染）；图片尺寸白名单（1080x2400 这类自动纠正到 720x1440 等）；SSE 空连接单独 warn 记录，便于区分「上游零事件」与真正的「重连失败」。
- 本版（etaexp.157）：修掉 156 的描述字符串拼接错误（导致 compileDebugKotlin 失败、被单测闸拦下未发版）。
- 本版（etaexp.156）：生图改为进程级串行执行（同批多个 generate_image 自动排队，不再并发撞 429），工具描述明确「一次只画 1 张，多张请分次调用」。
- 本版（etaexp.155）：生图限流重试加强——429 改为 2/4/8 秒三档退避（共约 14 秒），耗尽后给专用提示（「已拒收、未计费，等 10 到 30 秒或降到 1 张」），不再混在通用失败里。
- 本版（etaexp.154）：生图 429 限流重试改到工具层（1.2s/2.4s 两档），生图客户端保持「零重试」契约不变，参数测试语义不受影响；auto-release 发版前强制跑单测；新增 coexist 共存包构建入口。
- 本版（etaexp.153）：生图遇到 HTTP 429 限流会退避重试 2 次（其余失败仍不重试，避免重复计费）；auto-release 发版前强制跑单元测试（此前只有预检+打包，红码也能发出去）；新增 coexist 共存包构建入口（Actions → Coexist Build）；多云识别页顶部显示「当前生效引擎」与优先级（豆包 → 本页渠道 → 离线语音包）。
- 本版（etaexp.152）：答复自查真正使用「指定审查模型」——解析范围从同提供商放开到全仓（支持 providerId|modelId），失效时在设置页醒目提示；新增审查强度（严格/标准/宽松）、长答复门槛（300/800/1500/3000 字）、只审查不改写；任务清单进度条新增「显示已用时」「显示百分比」「明细条数上限（全部/10 条）」。
- 本版（etaexp.151）修复：生图回填不再让整轮 run 失败——本地缓存图片就地物化为 data URL 再交给模型，物化不了（不存在、超过 4MB、读取失败）仍按原契约报错而不是悄悄泄漏本地路径；插件页补齐 EtaDimens 令牌。
- 本版（etaexp.150）修复：生图后把图片回填给模型时，本地缓存路径未被物化导致整轮 run 失败（type=d40「模型图片尚未在 Agent Runtime 中物化」）——现在就地转成 data URL，超限或读取失败时跳过该图而不中断；插件页补齐 EtaDimens 令牌。
- 本版（etaexp.149）修复：多云识别页的开关与字段改动即时落盘（250ms 防抖），不再出现「开关退出后自己弹回打开」；底部保存按钮保留，额外做一次可用性校验。
- 本版（etaexp.148）：语音识别收敛为单一路径（多云渠道并入 SpeechInputSession，豆包优先、未配置才回落）；「实时任务清单」进度条改为可配置（设置 → 任务偏好：显示 / 默认展开明细 / 完成后保留），并显示完成百分比、当前步骤与已用时。
- 本版（etaexp.147）修复：设置页「插件」入口被错误嵌套在 MCP 行内部导致看不到；现在独立成行（上下文与扩展组）。
- 本版（etaexp.146）修复：打开「多云识别（备用渠道）」直接闪退（页面内两个 item 用了同一个 LazyColumn key）。
- 本版（etaexp.145）新增：**QuickJS 插件底座**（.etaplugin 导入、AI 生成插件闭环、插件工具注册、coexist 共存变体）与**多云语音识别**（千问 / MiMo / DeepSeek + OSS 中转，作为豆包未就绪时的备用渠道）；另补只读工具 github_account，可直接回答 GitHub 是否已登录、终端凭证是否已同步。

**EtaExpressive** 是越过沙盒的 Android 系统级 AI 助手与移动设备 Agent。把你自己选的模型接进手机：它能调用 Android API、看屏幕点界面、跑终端改代码，也能检索通知、日程、相册等本机数据；同一轮对话里，问答与动手执行可以无缝衔接。

## 目标

做一个真正长在系统里的手机 Agent：模型由你选，数据留在本机，动作用系统权限完成，而不是被困在一个聊天框里。

- **系统级入口**：设为系统默认数字助理后长按电源键带屏直唤；适配 ROM 上还能路由 Gemini、解锁一圈即搜。
- **完整 Agent Runtime**：自带 Agent Loop、并发子代理、工具调用与断线恢复；跨应用任务可在受信任虚拟屏静默执行，到确认页再移交主屏。
- **执行而非建议**：GUI 操作、Android API、终端与文件、内置浏览器都在同一 Runtime 里，按 JSON Schema 校验、执行前重新检查权限。
- **移动端开发环境**：Android Shell、Alpine / Debian Linux、触控 PTY 终端与随包文件工作区，手机上就能建项目、拉仓库、跑测试。
- **BYOK 与可审计**：没有内置托管服务，密钥与配置都留在你自己的备份里；敏感工具的原始参数不写入持久会话。

## 下载与安装

要求 **Android 14（API 34）及以上的 ARM64（arm64-v8a）设备**，APK 仅打包 ARM64 原生库。

1. 从 [Releases](https://github.com/alone06101/EtaExpressive/releases/latest) 下载 app-release.apk。签名与上游官方不同：已装上游版本需先卸载；本 fork 各版本之间可正常覆盖升级。
2. 安装后在「模型提供商」填 API Key（或登录 Codex / Grok 订阅）并添加模型。执行任务需要 Tool Calling，理解图片还需模型支持图片输入。
3. 打开「权限」页面按需授予系统与工具权限，并在系统设置里开启自启动与后台锁定。
4. （可选，Root / LSPosed 设备）授予 Root，在 LSPosed 管理器中激活模块、勾选作用域后重启手机。

App 本体不限品牌，基础功能免 Root；Root 与 LSPosed 可进一步解锁后台虚拟屏、深层个人数据与系统入口。

## 你可以直接对它说

- **电源键看屏办事** — 长按电源键针对当前屏幕提问，或让它就地填完表单、写完评价并提交。
- **翻手机里的事实** — 「把这周的通知、日程和账单里的出行信息整理成下周计划，写进日历，再定好出发当天的闹钟。」
- **后台静默跑跨应用流程** — 「去机票 App 里把座位换成靠窗，我在看视频别打扰我，到确认页再交给我。」
- **手机上 Vibe Coding** — 「在 Linux 里把这个仓库拉下来，跑一遍测试，失败的那两个用例查清楚再修。」
- **排错与取证** — 「我这台机最近异常耗电、通知不响，查系统状态、抓最近的 logcat，给出结论。」
- **把资料变成产出** — 「读我相册里那几张白板照片，整理成会议纪要，存成文件。」
- **顺手画一张** — 「按这个描述生成一张配图，画完存到相册。」
- **带人格的日常助理** — 「以后按这个语气跟我说话，顺便把我明天的日程念一遍。」

## 界面预览

| GUI Agent | 作为系统语音助手使用 |
| :-------: | :-----------: |
| ![EtaExpressive GUI Agent 执行演示](docs/Screenshots/demo_gui_agent.gif) | ![从小布助手入口发起 EtaExpressive 任务](docs/Screenshots/demo_tools.gif) |

## 基础能力（与上游一致）

以下为上游与本仓库共同的底座，差异只在文首「与上游的不同点」里。

### 系统级助手与个人生态

- **全方位个人上下文**：按需检索通知历史、应用使用情况、位置、短信验证码、通话与通讯录、日历、相册（文字 OCR 与画面搜图）、录音摘要、健康汇总、剪贴板与聊天图片；ColorOS 上直接打通小布记忆与聚合搜索服务（DMP）。深层来源需要 Root，部分还要求对应 ROM 与应用支持。
- **系统与一方原生操作**：直接调用 Android API 与一方接口读写日历、管理闹钟与计时器、操作便签，并控制亮度、音量、勿扰、手电筒、Wi-Fi、蓝牙、热点、NFC、应用冻结。
- **原生数字助理与系统入口**：设为系统默认数字助理即可长按电源键带屏直唤；支持 Android 16+ 实时活动（Live Updates / 流体云）；适配 ROM 上支持电源键路由与解锁 Google 一圈即搜。
- **GUI 与后台虚拟屏**：无障碍 UI 树加原图视觉跨应用操作，支持主屏原地接管；有 Root 或 LSPosed 时跨应用任务默认在后台受信任虚拟屏静默运行，顶部胶囊带实时微缩预览与随时接管。

### 执行工具

- **系统 API 调用**：设置闹钟、控制媒体、调整音量、读取设备状态，不必逐步操作界面。
- **GUI Agent**：结合无障碍 UI 树、控件定位与按需截图，执行点击、滚动和输入；浮层展示状态，随时停止和接管。
- **内置浏览器**：加载页面、提取正文、操作 DOM 与截图，支持桌面 / 手机模式，可手动接管同一会话。
- **终端与文件**：Android user / root Shell、Alpine / Debian Linux、文件读写与脚本执行，支持会话保持、异步命令与守护任务。
- **AI 生图**：七个渠道可选，模型可主动调用 generate_image；生成图直接显示在聊天里，可全屏、保存到相册、分享，也能在图片画廊里翻历史。

### 上下文与扩展

- **长期记忆**：用本机 MEMORY.md 保存跨对话背景，核心内容按预算进入上下文，其余按需读取。
- **Skills**：按需加载任务方法、参考资料与脚本，支持从公开 GitHub 仓库安装与本地 ZIP 导入；安装过程不执行脚本、不额外授权。
- **MCP**：Streamable HTTP 连接远程工具，支持 Bearer Token，逐项启用；可让 Agent 自行增删改查服务器与工具，下一轮生效。

### Agent Runtime

Runtime 跑在 App 内，聊天页面与系统助手共用同一个 Agent Loop。模型通过 Tool Calling 选择工具，结果回到上下文再决定下一步；调用按 JSON Schema 校验，执行前重新检查权限，Hook 进程只负责入口拦截与结果回传。设计细节见 [Agent Runtime](docs/AGENT_RUNTIME.md)。

### 模型与 BYOK

AI 功能使用自备 API Key。Provider 层支持 OpenAI-compatible Chat Completions、Responses API 与 Anthropic Messages，覆盖 SSE、Tool Calling、图片输入、视频封面帧与推理内容；可自定义服务地址、请求头与请求体，调整上下文长度和思考档位。

- **订阅登录**：除 API Key，也支持 Codex（ChatGPT）与 Grok 订阅登录。
- **连接诊断**：「测试连接」使用尚未保存的配置；自定义请求头默认折叠，保存后同时作用于模型列表与对话请求。
- **能力协助（本 Fork）**：首选模型缺少本轮能力时，按可配置顺序临时交给其他提供商完成这一轮，覆盖视觉输入、视频输入、图像输出、视频输出、工具调用与上下文窗口六个维度。
- **生图渠道（本 Fork）**：OpenAI 兼容 / xAI Grok / 火山 Seedream / 硅基流动 / Gemini AI Studio / 阿里 Qwen-Image / Vertex AI，配置示例见 [生图渠道说明](docs/ai-image-channels.md)。

## 为移动设备重新设计的终端

终端既能被 Agent 调用，也能由你直接操作。多个会话各自保留工作目录与环境；简洁模式按命令展示输入输出，PTY 控制台支持 TUI、快捷键与 ANSI 渲染。异步命令与守护任务可查看日志并主动停止。

- **Linux 环境**：可选 Alpine 或 Debian。普通设备用 PRoot，Root 设备还能选 chroot；两种后端独立安装，PRoot 里的模拟 root 不提供 Android 系统权限。
- **开发工具**：Python、Node.js、SSH、APK 分析与 Kimi Code 可按需安装。
- **文件管理**：私有工作区支持导入导出；已授权的 Android 目录可共享到 Linux 的 /workspace/mounts/。
- **环境维护**：安装前检查可用空间（Alpine 320MB / Debian 1GB，不足直接报差值）；就绪判定除标记文件外还要求存在 `bin/sh`，半损坏环境不会被当成可用；设置里可「环境体检」（空间、rootfs 结构、就绪标记、最小 shell、镜像可达）与「删除环境」（清空该发行版 rootfs 后重装）。

## 系统助手入口与系统增强

- **长按电源键**：选择唤起系统默认助手、Gemini 或 EtaExpressive；同一次长按只唤起一次。
- **EtaExpressive 系统助手**：从电源键入口打开文字对话面板，支持屏幕上下文与连续追问。
- **小布 / 超级小爱接管**：保留厂商助手的电源键入口，把请求路由到 EtaExpressive；开机助理被覆写时按当前托管目标校正。
- **Gemini 解锁**：补全 Gemini 系统助手能力，支持把 Google App 设为系统应用、锁屏与亮屏下的语音输入。
- **一圈即搜**：长按手势条或双指识屏触发。
- **实时活动**：Android 16+ 上的 Live Updates / 流体云展示任务进度。

接管与解锁需要 LSPosed 与对应系统支持，条件与验证边界见 [HyperOS 系统入口](docs/HYPEROS_SYSTEM_ENTRY.md)。

## 权限与设备支持

- **普通设备（免 Root）**：完整对话与模型、GUI Agent 主屏操作、日历 / 通知 / 位置 / 应用使用统计、记忆 / Skills / MCP、浏览器、普通终端与 PRoot Linux、文件工作区、原生数字助理入口。
- **Root 设备**：后台虚拟屏、系统开关与一方应用原生操作、应用管理、深层个人数据（短信 / 通话 / 相册搜图 / 健康 / 聊天图片）、Root Shell 与 chroot。
- **LSPosed + 适配 ROM**：后台虚拟屏、ColorOS / HyperOS 电源键路由、小布记忆直连、解锁 Google 一圈即搜。

系统工具、敏感读取、敏感操作、终端与文件、网页浏览、记忆各有独立开关；Runtime 执行前会重新检查权限，撤权或断连不会覆盖已保存的配置。完整条件见 [设备支持与权限边界](docs/ROOTLESS_SUPPORT.md)。

- **数据去向**：任务所需的对话、图片与工具结果会发送给配置的模型服务；本地 Runtime 不等于本地推理；自定义 HTTP 地址会明文传输 API Key 与请求内容。
- **本机记录**：敏感工具与 MCP 的原始参数、结果不写入持久化会话；通知历史授权后保存最近 7 天、最多 1000 条；MCP 认证令牌加密保存。
- **会话与备份**：支持消息复制、编辑、从某轮删除与回复重新生成；备份为 ZIP，包含 API Key，请自行保管。
- **运行边界**：任务可随时停止或接管；后台运行受 Android 与厂商进程管理影响，强停或重启后需手动启动；系统更新可能需要重新适配 Hook。

## 快速开始

1. 下载并安装 APK，在「模型提供商」填 API Key 或登录订阅，添加模型。
2. 按需授予系统与工具权限，开启自启动与后台锁定。
3. （可选）进入「Linux 工具环境」安装发行版与所需开发工具。
4. （可选，Root / LSPosed）授权并在 LSPosed 中激活模块、勾选作用域后重启。

## 深入了解

- [技术实现](docs/TECHNICAL.md)：设备工具、数据检索、浏览器、终端与系统集成。
- [Agent Runtime](docs/AGENT_RUNTIME.md)：Agent Loop、Provider、Steering、Transcript 与结果恢复。
- [设备支持与权限边界](docs/ROOTLESS_SUPPORT.md)：免 Root / Root / LSPosed 的能力范围。
- [HyperOS 系统入口](docs/HYPEROS_SYSTEM_ENTRY.md)：电源键、一圈即搜的适配条件。
- [终端原生组件](docs/TERMINAL_NATIVE.md)：PTY、PRoot 与随包源码的构建方式。
- [上游同步实录](docs/upstream-sync-notes.md)：冲突取舍、合并后必查项与同步手册。
- [生图渠道说明](docs/ai-image-channels.md)、[Vertex 接入](docs/vertex-ai-via-openai-compat.md)、[工程失败模式](docs/engineering-failure-modes.md)、[第三方声明](docs/THIRD_PARTY_NOTICES.md)。

## 参考与致谢

本项目建立在许多开源工作之上：上游 [Mangi-11/Eta](https://github.com/Mangi-11/Eta) 与 [Sam-Fic/EtaExpressive](https://github.com/Sam-Fic/EtaExpressive) 提供了 Agent Runtime、系统入口与工具层的基础；界面参考 Material Design 3 Expressive；公式排版使用 [RaTeX](https://github.com/erweixin/RaTeX) 与 KaTeX 字体；浏览器来自 [OpenMinis](https://github.com/OpenMinis/OpenMinis) 的改编；语音运行时基于 [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx)。完整清单与许可证见 [第三方声明](docs/THIRD_PARTY_NOTICES.md)。

## 社区与贡献

欢迎提 Issue 与 Pull Request。提交前请先跑本地两道闸（preflight 与 python 契约），并遵循 [设计护栏](docs/RULES.md) 与 [工程失败模式](docs/engineering-failure-modes.md) 里记录的约定。

## 许可证

[GPL-3.0](LICENSE)。第三方组件与模型按其自身许可证分发，详见 [第三方声明](docs/THIRD_PARTY_NOTICES.md)。
