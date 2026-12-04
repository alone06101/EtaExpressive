# EtaExpressive

<div align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="EtaExpressive" width="128" height="128">
</div>

**简体中文** | [English](README_EN.md)

<p><a href="https://github.com/alone06101/EtaExpressive/releases"><img src="https://img.shields.io/github/downloads/alone06101/EtaExpressive/total?logo=github&label=%E4%B8%8B%E8%BD%BD%E9%87%8F&color=1677FF" alt="GitHub Releases 累计下载量"></a> <a href="https://github.com/alone06101/EtaExpressive/stargazers"><img src="https://img.shields.io/github/stars/alone06101/EtaExpressive?logo=github&label=Stars&color=1677FF" alt="GitHub Stars"></a> <img src="https://img.shields.io/badge/minSdk-34-3DDC84?logo=android&logoColor=white" alt="minSdk 34"> <img src="https://img.shields.io/badge/Kotlin-2.4.20-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.4.20"> <img src="https://img.shields.io/badge/AGP-9.4.0-3DDC84?logo=android&logoColor=white" alt="AGP 9.4.0"> <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-1677FF" alt="GPL-3.0"></a></p>

**越过沙盒的 Android 系统级 AI 助手与移动设备 Agent。**

EtaExpressive 不只是一个聊天框。把你自己选的模型接进手机：它能调用 Android API、看屏幕点界面、跑终端改代码，也能检索通知、日程、相册等本机数据；同一轮对话里，问答与动手执行可以无缝衔接。

本项目源自 [Mangi-11/Eta](https://github.com/Mangi-11/Eta)，并继承 [Sam-Fic/EtaExpressive](https://github.com/Sam-Fic/EtaExpressive) 的 M3E 界面与体验改进。上游已经打好 Agent Runtime、系统入口与工具层的底子；本仓库继续在提示词链路、备份与恢复、会话导入、运行时工具与构建质量上迭代，改动清单见[本 Fork 的变化](#本-fork-的变化)。

- **系统级入口**：设为系统默认数字助理后长按电源键带屏直唤；适配 ROM 上还能路由 Gemini 与解锁一圈即搜。
- **个人上下文**：通知、短信验证码、通话、日历、相册（OCR 与画面搜图）、录音摘要、健康、剪贴板、聊天图片，以及 ColorOS 的小布记忆与聚合搜索。
- **完整 Agent Runtime**：自带 Agent Loop、并发子代理、工具调用与断线恢复；跨应用任务可在后台受信任虚拟屏静默执行，到收银台再移交主屏。
- **移动端开发环境**：Android Shell、Alpine / Debian Linux、触控 PTY 终端与随包文件工作区，手机上就能建项目、拉仓库、跑测试。

支持 **Android 14 及以上的 ARM64（arm64-v8a）设备**，APK 仅打包 ARM64 原生库。App 本体不限品牌，基础功能免 Root；Root 与 LSPosed 可进一步解锁后台虚拟屏、深层个人数据与系统入口。

[下载 APK](https://github.com/alone06101/EtaExpressive/releases/latest) · [你可以直接对它说](#你可以直接对它说) · [核心能力](#核心能力) · [权限与设备支持](#权限与设备支持) · [快速开始](#快速开始) · [本 Fork 的变化](#本-fork-的变化)

## 你可以直接对它说

- **电源键看屏办事** — *长按电源键针对当前屏幕提问，或让它就地填完表单、写完评价并提交。*
- **翻手机里的事实** — *“把这周的通知、日程和账单里的出行信息整理成下周计划，写进日历，再定好出发当天的闹钟。”*
- **后台静默跑跨应用流程** — *“去机票 App 里把座位换成靠窗，我在看视频别打扰我，到确认页再交给我。”*
- **手机上 Vibe Coding** — *“在 Linux 里把这个仓库拉下来，跑一遍测试，失败的那两个用例查清楚再修。”*
- **排错与取证** — *“我这台机最近异常耗电、通知不响，查系统状态、抓最近的 logcat，给出结论。”*
- **把资料变成产出** — *“读我相册里那几张白板照片，整理成会议纪要，存成文件。”*
- **带人格的日常助理** — *“以后按这个语气跟我说话，顺便把我明天的日程念一遍。”*

## 界面预览

| GUI Agent | 作为系统语音助手使用 |
| :-------: | :-----------: |
| ![EtaExpressive GUI Agent 执行演示](docs/Screenshots/demo_gui_agent.gif) | ![从小布助手入口发起 EtaExpressive 任务](docs/Screenshots/demo_tools.gif) |

更多界面：聊天、设备工具与设置

| 聊天首页 | 调用子代理 | 系统 API 调用 |
| :---: | :---: | :---: |
| ![聊天首页](docs/Screenshots/chat_home.jpg) | ![调用子代理](docs/Screenshots/call_subagents.jpg) | ![系统 API 调用](docs/Screenshots/chat_device_direct.jpg) |
| 使用 Decision 模型 | 自建工具能力 | Skills |
| :---: | :---: | :---: |
| ![设置](docs/Screenshots/decision_model.jpg) | ![工具能力](docs/Screenshots/tools.jpg) | ![Skills](docs/Screenshots/skills.jpg) |

## 核心能力

### 系统级助手与个人生态

- **全方位个人上下文**：按需检索通知历史、应用使用情况、位置、短信验证码、通话与通讯录、日历、相册（文字 OCR 与画面搜图）、录音摘要、健康汇总、剪贴板与聊天图片；ColorOS 上直接打通**小布记忆**与**聚合搜索服务（DMP）**，把一键闪记、收藏的图文与视频摘要、随口记、记忆合集、账单、行程、外卖快递与收藏地点开放给模型调用。深层来源需要 Root，部分还要求对应 ROM 与应用支持。
- **系统与一方原生操作**：直接调用 Android API 与一方接口读写日历、管理闹钟与计时器、操作便签，并控制亮度、音量、勿扰、手电筒、Wi-Fi、蓝牙、热点、NFC、应用冻结等能力，不必一步步点界面。
- **原生数字助理与系统入口**：设为系统默认数字助理即可长按电源键带屏直唤；支持 Android 16+ 实时活动（Live Updates / 流体云）；适配 ROM 上支持电源键路由（唤起 EtaExpressive 或 Gemini）与解锁 Google 一圈即搜（手势条长按、双指识屏）。
- **GUI 与后台虚拟屏**：无障碍 UI 树加原图视觉跨应用操作，支持主屏原地接管；有 Root 或 LSPosed 时，跨应用任务默认在后台受信任虚拟屏静默运行，顶部胶囊带实时微缩预览与随时接管。

### 执行工具

- **系统 API 调用**：通过 Android API 与系统 Intent 设置闹钟、控制媒体、调整音量、读取设备状态，无需逐步操作界面。
- **GUI Agent**：结合无障碍 UI 树、控件定位与按需截图，执行点击、滚动和输入；浮层展示执行状态，随时停止和接管。
- **内置浏览器**：WebView 加载页面、提取正文、操作 DOM 与截图，支持桌面 / 手机模式；你也能打开同一浏览器会话手动接管。
- **终端与文件**：Android user / root Shell、Alpine / Debian Linux、文件读写与脚本执行，支持会话保持、异步命令和守护任务。

同一项任务可以组合多种工具：先读网页资料再用脚本整理成文件；或从通知里找到订单线索，再打开应用确认状态。

### 上下文与扩展

- **长期记忆**：用本机 `MEMORY.md` 保存跨对话背景，核心内容按预算进入上下文，其余按需读取；支持编辑、清空与关闭。
- **Skills**：按需加载任务方法、参考资料与脚本，支持从公开 GitHub 仓库安装与本地 ZIP 导入；安装过程不执行脚本、不额外授权。Agent 也能通过 `skills_install_local` 直接安装手机本地目录里的 Skill。
- **MCP**：Streamable HTTP 连接远程工具，支持 Bearer Token，逐项启用；Agent 可通过 `eta_configure_mcp` 自行增删改查服务器与工具，下一轮生效。

### Agent Runtime

Runtime 跑在 App 内，聊天页面与系统助手共用同一个 Agent Loop。模型通过 Tool Calling 选择工具，结果回到上下文再决定下一步；调用按 JSON Schema 校验，执行前重新检查权限，Hook 进程只负责入口拦截与结果回传。

Runtime 同时管理流式事件、Steering（引导）、取消与增量 Transcript。追加指令在当前 Turn 完成后进入下一轮，会话与结果本机归档；中断后尝试恢复记录，不自动重放操作。设计细节见 [Agent Runtime](docs/AGENT_RUNTIME.md)。

### 模型与 BYOK

AI 功能使用自备 **API Key**。Provider 层支持 OpenAI-compatible Chat Completions、Responses API 与 Anthropic Messages，覆盖 SSE、Tool Calling、图片输入、视频封面帧与推理内容；可自定义服务地址、请求头与请求体，调整上下文长度和思考档位。视觉能力按模型 ID 判断，也能手动覆盖；文本模型默认不发送图片。没有内置托管服务，密钥与配置都留在你自己的备份里。

- **订阅登录**：除 API Key，也支持 Codex（ChatGPT）与 Grok 订阅登录。
- **连接诊断**：“测试连接”使用尚未保存的配置；自定义请求头默认折叠，保存后同时作用于模型列表与对话请求。接 OpenCode 官方端点时自动附加稳定的 `x-opencode-session`，默认客户端标识仍为 `Eta`。
- **能力协助（本 Fork）**：首选模型缺少本轮所需能力时，按可配置顺序临时交给其他提供商完成这一轮，下一轮自动回到首选。覆盖视觉输入、视频输入、图像输出、视频输出、工具调用与上下文窗口六个维度。
- **提示词链路（本 Fork）**：服务商系统提示词、助手人格与内置默认合成唯一基座 `AssistantPrompt.runtimeBase`，助手可「跟随服务商」；服务商留空时行为与上游一致。

## 为移动设备重新设计的终端

终端既能被 Agent 调用，也能由你直接操作。多个会话各自保留工作目录与环境；简洁模式按命令展示输入输出，PTY 控制台支持 TUI、快捷键与 ANSI 渲染。异步命令与守护任务可查看日志并主动停止。

- **Linux 环境**：可选 Alpine 或 Debian。普通设备用 PRoot，Root 设备还能选 chroot；两种后端独立安装，不自动迁移数据，PRoot 里的模拟 root 不提供 Android 系统权限。
- **开发工具**：Python、Node.js、SSH、APK 分析与 Kimi Code 可按需安装。
- **文件管理**：私有工作区支持导入导出；已授权的 Android 目录可共享到 Linux 的 `/workspace/mounts/`，也能在 App 内直接浏览 Linux 文件。

想在手机上持续编程，[Kimi Code](https://github.com/MoonshotAI/kimi-code) 的 **Kimi Web** 提供了更适合移动端的 Web UI，可在浏览器里连续对话、查看代码修改与执行结果。装好 Linux、Node.js 与 Kimi Code 后，从首页一键启动，或在终端执行 `kimi`。

## 系统助手入口与系统增强

- **长按电源键**：选择唤起系统默认助手、Gemini 或 EtaExpressive。
- **EtaExpressive 系统助手**：从电源键入口打开文字对话面板，支持屏幕上下文与连续追问。
- **小布 / 超级小爱接管**：保留厂商助手的电源键入口，把请求路由到 EtaExpressive，使用你自己配置的模型。
- **Gemini 解锁**：补全 Gemini 系统助手能力，支持把 Google App 设为系统应用、锁屏与亮屏下的语音输入，以及息屏热词唤醒补偿。
- **一圈即搜**：长按手势条或双指识屏触发。
- **实时活动**：Android 16+ 上的 Live Updates / 流体云展示任务进度。

接管与解锁需要 LSPosed 与对应系统支持，条件与验证边界见 [HyperOS 系统入口](docs/HYPEROS_SYSTEM_ENTRY.md) 与 [技术实现](docs/TECHNICAL.md)。

## 权限与设备支持

- **普通设备（免 Root）**：完整对话与模型、GUI Agent 主屏操作、日历 / 通知 / 位置 / 应用使用统计、记忆 / Skills / MCP、浏览器、普通终端与 PRoot Linux、文件工作区、原生数字助理入口。
- **Root 设备**：后台虚拟屏、系统开关与一方应用原生操作（闹钟、便签等）、应用管理、深层个人数据（短信 / 通话 / 相册搜图 / 健康 / 聊天图片）、Root Shell 与 chroot。
- **LSPosed + 适配 ROM**：后台虚拟屏、ColorOS / HyperOS 电源键路由、小布记忆直连、解锁 Google 一圈即搜。

系统工具、敏感读取、敏感操作、终端与文件、网页浏览、记忆各有独立开关。Runtime 执行前会重新检查权限，撤权或断连不会覆盖已保存的配置。完整条件与机型范围见 [设备支持与权限边界](docs/ROOTLESS_SUPPORT.md)。

- **数据去向**：任务所需的对话、图片与工具结果会发送给配置的模型服务；本地 Runtime 不等于本地推理。自定义 HTTP 地址会明文传输 API Key 与请求内容。
- **本机记录**：敏感工具与 MCP 的原始参数、结果不写入持久化会话，模型回复仍会保存；通知历史授权后保存最近 7 天、最多 1000 条，MCP 认证令牌加密保存。
- **会话与备份**：支持消息复制、编辑、从某轮删除与回复重新生成。备份为 ZIP，可覆盖对话、助手、技能、MCP、设置、聊天附件与可选的完整 Linux 环境；备份包含 API Key，请自行保管。
- **运行边界**：任务可随时停止或接管。后台运行受 Android 与厂商进程管理影响，强停或重启后需手动启动；系统与应用更新也可能需要重新适配 Hook。

## 本 Fork 的变化

- **Vertex AI 生图打通**：新增 vertex_generate_content 端点，七个渠道全部可用（OpenAI 兼容 / xAI Grok / 火山 Seedream / 硅基流动 / Gemini AI Studio / 阿里 Qwen-Image / Vertex AI），鉴权填 gcloud auth print-access-token 的输出。
- **修复通知监听崩溃**：系统在授权前（或权限刚被撤）拒绝读取活动通知时，AgentNotificationHistoryService 会抛 SecurityException 并把进程打崩、被系统反复拉起；现在降级为这次不加载历史，连接保留。

- **AI 生图与本地画廊**：六渠道（OpenAI 兼容 / xAI Grok / 火山 Seedream / 硅基流动 / Gemini AI Studio / 阿里 Qwen-Image）已接入；新增 generate_image 工具，模型可主动出图并直接显示在聊天里；设置 → 扩展 → 图片画廊可翻看历史生成图并全屏预览。
- **HyperOS 电源键去重**：同一次长按只唤起一次；开机助理被超级小爱覆写时按当前托管目标校正（移植自上游 Mangi-11 的 0b7095345）。
- **公式预处理修复**：CRLF 文档里代码围栏未闭合导致的游标越界崩溃（同步上游 71a3e9cdd）。
- **设计系统执法 R9**：ui/screens 下含 Compose 的页面必须引用 EtaDimens，白名单外新增即失败。

向上溯源：[alone06101/EtaExpressive](https://github.com/alone06101/EtaExpressive) → [Sam-Fic/EtaExpressive](https://github.com/Sam-Fic/EtaExpressive) → [Mangi-11/Eta](https://github.com/Mangi-11/Eta)。在继承 M3E 界面与既有改进的基础上，本仓库按主题整理出的改动如下；逐条实现细节见 [Releases](https://github.com/alone06101/EtaExpressive/releases)、[提交历史](https://github.com/alone06101/EtaExpressive/commits/main) 与 [工程失败模式](docs/engineering-failure-modes.md)。

**提示词链路**

- 恢复「AI 服务提供商」页的系统提示词入口与完整保存链路。上游 `c0dc9aac` 删掉了输入框，但 `ProviderSetting.systemPrompt` 与 `system_prompt` 列一直保留，结果是有值却看不见、改不了也清不掉；现在空串落库为 `null`，与「从未设置」等价。
- 助手人格页新增「跟随服务商」开关（默认开启）：服务商填了提示词就以它为基座、人格追加在后；关闭或留空完全沿用原行为。
- 新增唯一合流点 `AssistantPrompt.runtimeBase`，优先级为「服务商提示词（跟随时）→ 助手人格 → 内置默认」，接入运行时配置、外部入口归一化、派发工作会话回落与 `AssistantRepository.systemPrompt` 四处；老档案缺字段按默认值解码，无需数据库迁移。

**备份与恢复**

- **WebDAV 云端备份**：备份包上传到你自己的 WebDAV（Basic Auth），支持每天或每周自动备份、云端逐条恢复。密码用 AndroidKeyStore 的 AES-GCM 硬件加密，密钥不出 TEE；界面可临时切明文核对，落盘始终密文。云端恢复与本地导入共用同一套校验链（format、schema 版本、体积上限），上传下载走 cacheDir 临时文件并即时删除。
- 自动备份失败后按 15 分钟窗口重试，不等满一个周期；上传加互斥、临时文件用随机名，避免闹钟与「保存后立即备份」并发写坏同一个包。
- 密码加密不可用时明确提示，不静默沿用旧密文；云端列表解密失败会报错，不伪装成「云端没有备份」；网络判定只看 INTERNET 能力，需登录的公共 Wi-Fi 与企业网不再被误判离线；仅改周期或内容选项时只重排闹钟，不重复上传整包。

**会话与导入导出**

- **会话副本**：侧栏长按可克隆出包含全部消息、附件与模型历史的独立会话，标题加「副本」后缀，保留分类与模型绑定；重复克隆不会叠加后缀。实现复用「导出会话分析 → 导入为新会话」链路，消息 id、run id 重映射与附件引用都走已验证代码，副本继续对话不丢上下文。
- **分析文件导入导出**：导入前按体积与条数设闸门（64MB / 10 万条 / 单条 16M 字符），读取不再复制整份字节；导出「原始模型 I/O」时运行时事件也做凭据脱敏；导入的图片写入附件目录并换成文件引用；模型历史编码失败时降级为不带 checkpoint，而不是整次导入失败；导入时丢弃上一次运行的状态型通知；完成后弹窗选择「沿用导出时的模型与助手」还是「使用当前的」，并逐项做存在性校验。
- **导入历史自洽化**：导出文件里的孤立 tool 行或悬空 tool_calls 会让上游以 HTTP 400 拒收（界面显示「重连失败」），导入前统一丢弃孤立行、清空悬空声明并保留正文，两条导入入口都过这一步。
- **导入不再被运行恢复挡住**：运行恢复做的是刷新已有会话的外部运行状态，与写入新会话没有数据冲突，因此不再是导入前置条件；真正会冲突的（生成中、压缩中、子代理运行中、模型切换中、手动压缩挂起）仍然拦。
- **运行恢复锁兜底**：启动恢复、恢复泵、递归重泵三条路径都加了超时，并挂 60 秒看门狗，恢复内部卡住时强制释放，导入导出与备份恢复不会被「正在恢复上次运行」永久挡住。

**运行时与工具**

- **能力协助**：跨提供商补能力（见「模型与 BYOK」）。判定刻意保守：普通对话不触发；首选自身没配密钥不接管；工具能力只在模型明确标注不支持时接管；窗口协助只在实测顶到当前窗口 90% 时介入。语音合成不纳入，避免与朗读模型设置冲突。
- **运行中插话**：生成过程中发送的内容立即作为引导注入当前运行（轮次边界注入补充，流式正文中途打断但保留已写出的内容），不再静默排队到下一轮。
- **省 token 工具档**：按任务收窄可用本地工具（全部 / 纯聊天 / 代码排障 / 手机操作），按「服务商 + 模型」分别记忆，只收窄不放宽。
- **长工具输出改为存档回查**：超过 8192 字符的结果只保留头 8000 / 尾 2000，完整原文进压缩存档，提示改为给出 `context-checkpoint` 引用并用 `read_compacted_history` 读回，而不是让模型重跑一遍 shell / grep。
- **MCP 不再静默截断**：工具上限 128→512、分页 8→24，新增 512KB 目录字符预算；超限时提示「可能不全」，服务器游标不推进时立即收手。
- **悬空工具声明不再锁死长会话**：某轮工具被杀或中断时，assistant 的调用声明永远等不到结果，上游会把之后每次请求判成参数非法（界面显示「重连失败」），压缩切点也会从此消失，会话再也压不下去。发送前现在统一把这批声明退化为普通正文（保留内容、只去掉声明字段）：同一轮 assistant 被写两遍时，第一条声明会被摘掉，不再让上游每次都判 400；完整批次不动，严格校验仍 fail-closed。
- **压缩标记按内容对齐**：压缩标记不再靠「倒数第 N 条用户消息」定位，而是按保留下来的用户消息内容逆序对齐；历史消息的编辑与定位不会因为口径差一条而整体错位。
- **MCP 自主配置与本地 Skill 安装**：见「上下文与扩展」。
- **场景预设**：内置七套场景预设（默认 / 简洁 / 编码 / 生活 / 研究 / 严谨 / 技术），助手编辑页可一键把对应的追加指令套进人格；预设在 assets 里是纯 JSON，可自行增删。
- **浏览器地址栏**：标签栏上方独立一行，点按进入编辑（URI 键盘、回车导航、取消），右侧提供后退 / 前进 / 刷新（加载中为停止）；没有标签页时回车会自动新建标签，纯域名自动补 `https://`，其余输入按搜索处理。
- **定时任务**：设置 → 定时任务可以创建按「每天 / 工作日 / 固定间隔 / Cron」触发、在后台执行提示词的任务；支持「总是通知 / 有变化才通知 / 静默」三种交付方式、独立或专属会话、单次超时与连续失败自动熔断。到点由系统闹钟唤醒，重启、改时间、换时区后自动重排。
- **任务详情**：详情页列出每次运行的状态、触发来源与结论，右上角可「立即试跑」或进编辑；执行器在 logcat 以 ScheduledTask 标签埋点，便于定位「到点没执行」的问题。
- **手动试跑有反馈**：点「立即试跑」立刻提示「已开始执行」，任务行转圈、通知栏出现运行中通知与停止入口；运行时等待上限 120 秒，超过即记为失败并写明原因。
- **超时与停止**：单次执行等待最长 120 秒（另有 15 秒停止宽限），到点记为 `TIMEOUT` 并显式通知运行时停止；执行链诊断写在 `files/scheduled_run.log`，由设置项 `scheduled_run_diag` 控制开关。
- **并发与校验**：后台触发前按磁盘状态拦「刚跑过」的重叠任务；手动试跑失败不计入熔断次数；点结果通知可直接进任务详情；Cron 表达式解析不出下次触发时间时保存即提示。
- **修复**：任务结果通知点击进入详情（导航 effect 已放到 pushRoute 之后，此前因局部函数顺序解析失败）。
- **诊断**：消息修订定位失败时记录调用栈首层（release 包类名被混淆，此前按类名匹配只能得到 -1）；日志写在 files/revision_locate.log。
- **定时任务实测**：手动试跑 3.5 秒返回并写入结果；结果通知可直达任务详情。
- **修订定位诊断**：失败日志改为按入口打标签（edit / delete / branch / regenerate），编辑入口额外记录目标 id 命中次数、消息数、历史条数与 turn 数。
- **修订定位兜底**：严格文本对齐失败时，用该轮 run 的 turnId 在历史里回定位，修复大会话里「编辑/删除/分支提示无法定位」的问题。
- **定位诊断细化**：失败日志会写明 stage（target / user / locate）、该轮在历史中的命中数与 historyIndex。
- **修复「无法定位」**：历史前缀允许悬空工具声明（降级为正文）不再整段拒绝；新增「末尾序数对齐」兜底，压缩后也能定位到目标轮（本轮修掉上一版变量名编译错误）。
- **答复自查**：设置 → 模型功能 → 「答复自查」开关。开启后 A 先回答，B 对 A 的答复挑出疑点、漏洞与不足并给补足/改善点，A 再整理出最终答复并替换首答；B 未指定时从同提供商的启用模型里随机挑一个（内部 run 带 self_review 标记，不会递归）。
- **答复自查补全**：新增「审查模型」选择（随机或指定某个启用模型）；开关改为走 Prefs 统一入口（此前写入另一份偏好，表现为锁死关闭）。
- **修复**：字符串模板缺少右花括号导致设置页编译失败（上版构建未出包）。
- **修复**：补 SELF_REVIEW_MODEL 键与 Text 导入（上版设置页仍无法编译）。
- **修复开屏闪退**：字符串键被纳入「布尔默认值」遍历，类初始化时抛 NoSuchElementException；现在只迁移布尔键。
- **自审诊断**：答复自查的每一步（跳过原因 / 审查模型 / 两段结果）写入 files/self_review.log，便于确认是否真的生效。
- **诊断修正**：自审跳过日志改为输出真实长度与 transcript / user 计数（上版插值写法错误）。
- **自审提问兜底**：transcript 取不到 user 消息时改用该 run 实际发出的提问；诊断补充 transcript 的角色分布。
- **自审失败原因**：内部审查/整理 run 失败时记录 ok 与 error 文案，审查模型名也改为可读输出。
- **修复自审未执行**：内部审查 run 未带助手身份，运行时拒绝（助手不存在）；现在继承作者那一轮的助手。
- **自审只对主人手打的一轮生效**（定时任务/子代理不再触发）；开始审查与终稿落地各给一次提示。
- **定时任务编辑页补齐**：免打扰时段、能力裁剪（浏览器/终端/设备/GUI）、漏跑策略、备注。
- **定时任务详情页**：运行中可取消；备注（memo）点按编辑，保存后随下次执行带给模型。
- **备份包含定时任务**：完整备份写入定时任务快照，恢复时在事务提交后原子写回并重排闹钟。
- **运行时占用不再算失败**：会话忙/服务绑定失败等占用类错误记为「跳过（不计失败）」，不再消耗连续失败次数导致误熔断。
- **任务列表搜索**：按名称或提示词即时过滤。
- **导出诊断包**：设置 → 一键把运行日志（应用日志/定位诊断/自审/定时任务/崩溃快照）打成 zip，不含会话内容与密钥。
- **修复**：诊断包入口的 Context 提到 Composable 作用域（上版编译失败）。
- **修复 GitHub 同步终端失败**：旧实现写宿主根目录下的 .root（宿主根分区只读，必然失败），改为写各发行版 rootfs 里的 /root（git-credentials、gitconfig、gh hosts.yml）。
- **可靠性引导**：任务列表顶部检测通知权限 / 精确闹钟 / 电池优化白名单，缺哪项就给一键跳转。
- **角色卡（第一阶段）**：支持酒馆 v2 卡片（JSON 与 PNG 内嵌 chara）解析、导入与本地存储，字段含人设/场景/开场白/示例对话/系统提示词/世界书条目。
- **角色卡（第二阶段）**：选定角色后，人设/性格/场景/示例对话/系统要求会作为设定块拼在提问前；世界书按关键字命中才注入，避免整本设定挤占上下文。
- **角色卡列表页**：设置 → 角色卡，可导入 PNG/JSON 角色卡、点按选用或停用、删除。
- **修订定位回归测试**：新增「悬空 tool_calls 降级后孤儿 tool 结果被丢弃」用例，锁定「无法定位」那条修复不回退。
- **顶栏模糊样式可选**：外观设置里在高斯与渐进两档之间切换（渐进越往下越清晰）。
- **角色卡开场白**：选定角色后新建会话，开场白自动成为第一条助手消息。
- **角色卡导出**：列表卡片可导出为 JSON（external files 下的 character_cards/）。
- **自审重试**：内部审查/整理失败时退避 3 秒重试一次，偶发占用不再直接丢掉整段审查。
- **自审卡片三段对照**：同一张卡片里保留 ① A 原稿 ② B 的审查意见 ③ A 整理后的终稿；首行标注「答复自查」以区别于推理块。
- **修复卡片卡在「正在审查」**：审查期间切换会话时，终稿不回写但卡片会收尾并说明原因（此前会一直停在进行中）。
- **切走也不丢终稿**：审查期间切换会话会把终稿排队，回到该会话时用「乐观校验」写回（答复已改则保留主人的版本），避免一直停在「正在审查」。
- **修复内存泄漏**：自审失败/会话切走的分支没有清理 run 提问缓存，长期使用会越积越多。
- **恢复前提示**：恢复确认里明确「定时任务会整体替换现有清单（不是合并）」。
- **文案国际化**：答复自查卡片、角色卡页、定时任务权限引导与搜索框的文案改为三语资源（此前是硬编码中文）。
- **修复**：权限引导改用上游已有的 scheduled_health_* 资源键（上版引用了不存在的基础键导致编译失败）。
- **审查意见结构化**：B 按「疑点 / 漏洞 / 补足 / 建议」四段输出，卡片里同时标出审查者模型名，便于扫读与判断质量。
- **自查标记（模型层）**：答复被自查后记录审查者与原稿（`selfReviewedBy` / `selfReviewOriginal`，仅内存态），为下一步「角标 + 原稿切换」铺路。
- **修复**：审查者字段只在主路径写入（排队写回路径没有该变量，.103 因此编译失败）。
- **可中止自查**：继续提问时会立刻取消这条答复的二次整理（不再两套审查并行）。
- **修复自审卡片卡在「正在审查」**：中止时会同步收尾卡片；进入会话时也会把历史残留的进行中卡片标记为中断。
- **残留块彻底收尾**：每轮结束都会清理本会话里停在进行中的自审卡片，以及所属 run 已不在执行的推理块（此前只在切换会话时清理）。
- **自审触发策略**：设置里可选「每一轮 / 仅长答复（≥800 字）/ 仅手动」，按需控制额外两次调用的成本。
- **修复「正在推理」残留**：当前没有 run 在执行时，进行中的推理块一律收尾（此前只在 run id 不匹配时才收）。
- **修复**：改用会话状态里的 isStreaming / isCompressingContext 判定（上版引用了不存在的字段）。
- **可隐藏推理块**：设置 → 模型功能 → 「隐藏推理块」，聊天里不再显示思考过程（仅影响显示）。
- **角色卡单测**：覆盖 v2 JSON（data 嵌套）、PNG `chara` 块解析、世界书按关键字命中三条路径。
- **修复**：隐藏推理块的默认值落进 BOOLEAN_DEFAULTS、开关状态提到 Composable 作用域（上版两处编译错误）。
- **修复隐藏推理块锁死**：`hide_thinking_blocks` 未登记为本地键，写入本地却从远端读取 → 开关永远回弹；同时补上「界面不在生成中就把进行中的推理块按完成渲染」的兜底。
- **推理块默认不显示**：聊天尾部不再出现推理块；设置 → 模型功能 →「隐藏推理块」默认开启，需要看思考过程时可以关掉（只影响显示，不影响模型上下文）。
- **修复**：任务列表分页状态改用 mutableStateOf（上版缺 mutableIntStateOf 导入导致编译失败）。
- **版本命名简化**：从 .120 起发版名用 `5.7.0-etaexp.NNN`（原 `5.7.0-etaexpressive.NNN`），tag 同步为 `v5.7.0-etaexp.NNN`。
- **修复发版版本号**：.117/.118 的 versionName 没有跟着递增，导致发版一直复用 .116；本次补正为 .119。
- **任务列表分页**：默认显示 20 条，底部「加载更多」按需追加。
- **自审卡片只在完成时出现**：不再显示「B 正在审查…」的进行中卡片，完成后的三段对照卡照常给。
- **自查日志补全**：继续提问导致的中止现在也会记录（此前日志里出现「start 没有结局」的空洞）。
- **审查卡片不再落库**：卡片只作为当前会话的临时视图，避免每轮多存上万字。
- **两处排队加过期**：待写回终稿 30 分钟过期；同会话自审占位 5 分钟自动失效（异常路径不会永久跳过）。
- **修复**：补回自审占位字段（上版引用未定义字段导致编译失败）。
- **修复**：顶栏模糊选项移入外观内容函数并补回调（上版作用域外调用 update 编译失败）。
- **修复**：角色卡解析改用 decodeFromJsonElement（上版编译失败）。
- **修复**：详情页补 Alignment 导入（上版构建失败）。
- **修复**：过程提示的 Toast 移到协程内（上版在非 suspend 上下文调用 withContext 导致编译失败）。
- **模型页稳定化**：模型行不再作为独立列表项参与回收（整块用一个列表项承载），远端整表替换或「从 models.dev 补全」后重建列表状态（滚动回到顶部）；Compose 1.13-alpha 的 LazyLayout 不再拿旧 RectList 给已回收节点定位，下滑也不再闪退。
- **模型用途标签**：模型行按模态显示「文本 / 生图 / 生视频 / 语音 / 看图 / 看视频」，输出模态未声明时标「用途未声明」，目录声明不支持工具调用时补「不支持工具调用」，避免把用不了的模型当成可用。
- **模型目录导入硬化**：`data` / `models` / 纯数组三种容器都能解析；协议与当前连接不一致的模型不再静默丢弃，拉取结果会写明数量并提示切换端点模式；模型页新增「从 models.dev 补全」，按 modelId 只增不改。
- **models.dev 模型目录**：随包携带 models.dev 快照，内置服务商首次接入且官方清单为空时用它补种模型（上下文长度、模态、工具调用与推理标记），不覆盖你手工维护的列表。
- **GitHub 登录与终端凭据同步**：设备码登录后把凭据写进 Linux 环境（`~/.git-credentials`、`.gitconfig` 的 credential.helper 与 `gh hosts.yml`），终端里的 `git` / `gh` 直接可用；入口在「设置 → 上下文与扩展」，账号页可随时撤销。
- **会话级记忆快照固定**：记忆上下文按会话缓存（revision + 窗口），记忆没被外部改动时沿用首次注入的快照，避免每轮重建系统前缀把长会话的缓存全部作废。

**交互与渲染**

- **默认思考深度**：设置里可选新会话初始档位（OFF 由「默认开启思考」开关负责），并修掉「关掉默认思考后对话内手选 high / max 也点不动」。
- **公式真排版（RaTeX）**：块公式与标为 `latex` / `tex` 的代码块在下方多出一块公式预览，用 RaTeX（纯 Rust、KaTeX 兼容、非 WebView）渲染；颜色跟随正文，过宽等比缩小，流式中未闭合公式按原文显示。
- **Material Design 3 Expressive（M3E）**：对话气泡、卡片、按钮与转场参考 [Material Design 3 Expressive](https://m3.material.io) 重做，页面转场由 miuix NavDisplay 承担，组件本体仍是 M3。

**构建与质量**

- **崩溃诊断**：崩溃时把版本、机型、线程、场景、完整栈与最近 200 条日志写进 `eta-crash.log`，并随诊断日志一起导出；Release 附带 `mapping.txt`，用 `tools/retrace.sh` 可把混淆栈还原到源码位置。
- **编译前静态预检**：`tools/preflight.py` 在构建前检查 DAO 注解是否紧跟声明、注释是否被拆开、图标与 `withContext` 是否漏 import、业务文件是否直接实例化进度指示器、高频跨包符号是否已 import、`@Query` 的 `:name` 与函数参数是否一致、三语文案 key 是否齐全，以及**改了 `versionName` 却没同步改 README**；几十秒失败，而不是等一轮 8 分钟构建。失败模式见 [工程失败模式](docs/engineering-failure-modes.md)。
- **崩溃修复**：技能视图清理（`revokeRunSkills` / `pruneRunSkills`）不再用 `check()` 断言删除结果——目录被占用时那会直接抛异常结束进程（真机表现为打开会话随机闪退）；现在记录日志并跳过，安全边界由删除函数内部的越界检查保证。
- **测试稳定性**：`DispatchSchemaDriftMigrationTest` 与 `EtaDatabaseIdentityRecoveryTest` 共用 Robolectric 的应用私有目录，别的测试类留下的 SQLite 连接会把旧 checkpoint 写回同一路径；新增 `DatabaseTestRetryRule` 做确定性重试（最多 3 次、失败后退避并关闭单例），只有持续失败才真正变红。
- **构建链路**：修正 `build-debug` 下载的 Compose AAR 版本与 `ComposeSemanticsAarTransform.VERSION`、`libs.versions.toml` 对齐，修 `buildSrc` 版本断言与 traversal 补丁测试的过期期望，签名校验改为校验本仓库自己的证书指纹；发版工作流按 `versionName` 自动发包并在创建前查重，避免与 tag 路径撞车。

> 提示词行为：服务商提示词留空时，行为与上游完全一致。

## 快速开始

1. 从 [Releases](https://github.com/alone06101/EtaExpressive/releases/latest) 下载 APK，安装后在「模型提供商」填 API Key（或登录 Codex / Grok 订阅）并添加模型。执行任务需要 Tool Calling，理解图片还需模型支持图片输入。
2. 打开「权限」页面按需授予系统与工具权限，并在系统设置里为 EtaExpressive 开启自启动与后台锁定。
3. （可选）进入「Linux 工具环境」安装发行版、基础工具及所需开发工具。
4. （可选，Root / LSPosed 设备）授予 Root 权限，在 LSPosed 管理器中激活模块、勾选作用域后重启手机。

## 深入了解

- [技术实现](docs/TECHNICAL.md)：设备工具、数据检索、浏览器、终端与系统集成。
- [Agent Runtime](docs/AGENT_RUNTIME.md)：Agent Loop、Provider、Steering、Transcript 与结果恢复。
- [设备支持与权限边界](docs/ROOTLESS_SUPPORT.md)：免 Root / Root / LSPosed 的能力范围与后台说明。
- [HyperOS 系统入口](docs/HYPEROS_SYSTEM_ENTRY.md)：电源键、一圈即搜的适配条件与验证边界。
- [终端原生组件](docs/TERMINAL_NATIVE.md)：PTY、PRoot 与随包源码的构建方式。
- [工程失败模式](docs/engineering-failure-modes.md)：静态预检拦下的问题、成因与处理步骤。
- [决策模型路由](docs/decision-model-routing.md)、[语义检索](docs/media-semantic-search.md)、[第三方声明](docs/THIRD_PARTY_NOTICES.md)。

## 参考与致谢
- [Eta](https://github.com/Mangi-11/Eta)：本项目基于的上游项目。
- [y2485871697/Eta](https://github.com/y2485871697/Eta)：参考仓库，大量实用功能均来自此分支。
- [Number444/Eta](https://github.com/Number444/Eta)：参考分支，小米超级岛的实现来源：焦点通知 param_v2 官方协议、双通道岛展开机制（新 ID 首发才展开、8 秒自动撤销）与真机全链路测试文档。
- [liyunkkk/Eta](https://github.com/liyunkkk/Eta)：参考分支，灵动岛思维流的实现来源：思考/输出流式预览、工具语义化与通知卡片呼吸动效计时。
- [NatumRagnag/Eta](https://github.com/NatumRagnag/Eta)：参考分支，小米宿主桥接的实现来源：HyperOS 4 UIAgent 工具桥、内部 ToolsBridge 与 Vision / 外部 Agent 服务。
- [yooma1/Eta666](https://github.com/yooma1/Eta666)：参考分支，米家直连的实现来源：mijia 云客户端（OAuth2 授权 / 设备同步 / 属性读写 / 动作）、MIoT 规格解析与中文语音匹配核心零改造移植，`mijia_control` 工具目录原样引入；设置界面按本仓 M3 分段列表口径重写。
- [badnng/Hyper-pick-up-code（澎湃记）](https://github.com/badnng/Hyper-pick-up-code)：取餐码 / 取件码识别功能的实现参考，核心识别与规则引擎逻辑移植自该项目（AGPL-3.0-only），归属与许可证说明见 [第三方声明](docs/THIRD_PARTY_NOTICES.md)。
- [Pi Coding Agent](https://github.com/earendil-works/pi)：Agent Runtime 的核心参考，包括 Agent Loop、Tool Calling、Steering 与 Transcript 状态管理。
- [dsh-superagent](https://github.com/deepseek-ai/dsh-superagent-prototype)：DeepSeek 开源的主动式 Agent 研究原型。「调度智能体」的理念来源：主 Session 仅负责路由与研判、工单/授权/准入流水线，以及结构化提问、如实汇报等行为律。
- [TaiJi（太极）](https://github.com/zhushanwen321/tai-ji)：AI Agent 桌面工作台。「调度台」的会话形态与机制参考：受限工具白名单的调度模式、自包含 Brief、Notify-once 完成通知债权与防注入规范。
- [OmniBot](https://github.com/omnimind-ai/OmniBot)：Android AI Agent 方向的参考项目。
- [opencode](https://github.com/sst/opencode)：终端 AI Coding Agent。远程 OpenCode 接入的协议参考，第二版协议 wire 格式核证自其 serve 实现（v2.2.5）。
- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) / [sherpa-ncnn](https://github.com/k2-fsa/sherpa-ncnn)：离线语音运行时。两个项目的 Kotlin JNI 绑定原样引入并随包分发（Apache-2.0），支撑本地语音识别、合成与 VAD。
- [OpenMinis](https://github.com/OpenMinis/OpenMinis)：内置浏览器的改编来源。浏览器源码改编自该项目（GPL-3.0），并做包/资源隔离、Linux 访客路径映射、Cookie 卸载与用户接管等适配，详见 `third_party/openminis-browser/NOTICE.md`。
- [lzhhhhc/imagine](https://github.com/lzhhhhc/imagine)：图像生成协议参考。参考图/遮罩编辑、尺寸档位与 JSON 编辑协议的接口行为核证自其 ApiModels、ImageRepository 等实现。
- [st-chatu8（智绘姬）](https://github.com/damoshen123/st-chatu8)：SillyTavern 插件，NovelAI 工作台的设计思路借鉴来源；未复制源码，仅以其公开接口行为为兼容目标。
- [libxposed API](https://github.com/libxposed/api)：现代 Xposed API。
- [miuix](https://github.com/compose-miuix-ui/miuix)：页面切换转场专用库——NavDisplay 导航容器提供栈式转场动画与系统屏幕圆角适配；界面组件本体为 Material Design 3 Expressive，不使用 miuix 组件。
- [multiplatform-markdown-renderer](https://github.com/mikepenz/multiplatform-markdown-renderer)：聊天消息与悬浮内容的 Markdown 渲染库，提供 Compose 多平台渲染与 Material 3 样式适配。
- [erweixin/RaTeX](https://github.com/erweixin/RaTeX)：聊天公式的原生 LaTeX 排版引擎，Android 原生库随包分发（MIT）。
- [KaTeX fonts](https://github.com/KaTeX/KaTeX)：公式渲染使用的字体素材，随包分发（SIL Open Font License 1.1）。
- [Zafiro](https://github.com/niki914/zafiro)：用户对话气泡的样式参考。其气泡设计与 Google Material Design 3 Expressive 的示例气泡高度相似，因此采用并适配到本项目。
- [Material Design 3 Expressive](https://m3.material.io)：Google Material Design 3 Expressive 官方站点，本程序的界面设计语言与视觉风格均参考自其中的示例与规范。
- [KernelSU](https://github.com/tiann/KernelSU)：本应用“外观与主题”子设置页面的设计参考。
- vd-preview-gateway：开发期取证的本地预览网关（MIT，版权归 AcidGr，全文见 `tools/vd-preview-gateway/LICENSE`），不随 APK 分发。
- 此外，感谢所有在手机上本地部署运行的开源模型——包括语音合成与识别模型、Embedding 模型等——它们让 EtaExpressive 能够在不依赖云端的情况下完成语音交互、语义检索与本地推理。

- [Eta](https://github.com/Mangi-11/Eta)：本项目基于的上游项目。
- [y2485871697/Eta](https://github.com/y2485871697/Eta)：参考仓库，大量实用功能来自此分支。
- [Number444/Eta](https://github.com/Number444/Eta)：小米超级岛实现来源——焦点通知 param_v2 官方协议、双通道岛展开机制与真机全链路测试文档。
- [liyunkkk/Eta](https://github.com/liyunkkk/Eta)：灵动岛思维流来源——思考 / 输出流式预览、工具语义化与通知卡片呼吸动效计时。
- [NatumRagnag/Eta](https://github.com/NatumRagnag/Eta)：小米宿主桥接来源——HyperOS 4 UIAgent 工具桥、内部 ToolsBridge 与 Vision / 外部 Agent 服务。
- [yooma1/Eta666](https://github.com/yooma1/Eta666)：米家直连来源——mijia 云客户端（OAuth2、设备同步、属性读写、动作）、MIoT 规格解析与中文语音匹配核心零改造移植，设置界面按本仓 M3 分段列表口径重写。
- [badnng/Hyper-pick-up-code（澎湃记）](https://github.com/badnng/Hyper-pick-up-code)：取餐码 / 取件码识别功能的实现参考，核心识别与规则引擎移植自该项目（AGPL-3.0-only），归属见 [第三方声明](docs/THIRD_PARTY_NOTICES.md)。
- [Pi Coding Agent](https://github.com/earendil-works/pi)：Agent Runtime 的核心参考，包括 Agent Loop、Tool Calling、Steering 与 Transcript 状态管理。
- [dsh-superagent](https://github.com/deepseek-ai/dsh-superagent-prototype)：主动式 Agent 研究原型，「调度智能体」理念来源。
- [TaiJi（太极）](https://github.com/zhushanwen321/tai-ji)：AI Agent 桌面工作台，调度台的会话形态与机制参考。
- [OmniBot](https://github.com/omnimind-ai/OmniBot)：Android AI Agent 方向的参考项目。
- [opencode](https://github.com/sst/opencode)：终端 AI Coding Agent，远程接入协议参考（第二版 wire 格式核证自其 serve 实现）。
- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) / [sherpa-ncnn](https://github.com/k2-fsa/sherpa-ncnn)：离线语音运行时，Kotlin JNI 绑定原样引入（Apache-2.0），支撑本地识别、合成与 VAD。
- [OpenMinis](https://github.com/OpenMinis/OpenMinis)：内置浏览器改编来源（GPL-3.0），做了包与资源隔离、Linux 访客路径映射、Cookie 卸载与用户接管等适配。
- [lzhhhhc/imagine](https://github.com/lzhhhhc/imagine)：图像生成协议参考，参考图 / 遮罩编辑与尺寸档位的接口行为核证自其实现。
- [st-chatu8（智绘姬）](https://github.com/damoshen123/st-chatu8)：SillyTavern 插件，NovelAI 工作台的设计思路借鉴来源。
- [libxposed API](https://github.com/libxposed/api)：现代 Xposed API。
- [miuix](https://github.com/compose-miuix-ui/miuix)：页面切换转场专用库；界面组件本体为 Material Design 3 Expressive。
- [multiplatform-markdown-renderer](https://github.com/mikepenz/multiplatform-markdown-renderer)：聊天与悬浮内容的 Markdown 渲染。
- [Zafiro](https://github.com/niki914/zafiro)：用户对话气泡的样式参考。
- [Material Design 3 Expressive](https://m3.material.io)：界面设计语言与视觉风格的规范来源。
- [KernelSU](https://github.com/tiann/KernelSU)：「外观与主题」子设置页面的设计参考。
- vd-preview-gateway：开发期取证的本地预览网关（MIT，版权归 AcidGr，全文见 `tools/vd-preview-gateway/LICENSE`），不随 APK 分发。
- 以及所有在手机上本地部署运行的开源模型——语音合成与识别、Embedding 等——它们让 EtaExpressive 在不依赖云端的情况下完成语音交互、语义检索与本地推理。

## 社区与贡献

- 问题反馈：[GitHub Issues](https://github.com/alone06101/EtaExpressive/issues)，带上版本号、机型与复现步骤。
- 功能想法：直接开 Issue 写清场景与期望行为，比 PR 更快被接住。
- 源码与发版：[alone06101/EtaExpressive](https://github.com/alone06101/EtaExpressive)。

## 许可证

本项目与上游 Eta 一样采用 [GPL-3.0](LICENSE) 开源，详情见 [LICENSE](LICENSE)。上游版权归 [蛮吉（Mangi-11）](https://github.com/Mangi-11) 所有。
