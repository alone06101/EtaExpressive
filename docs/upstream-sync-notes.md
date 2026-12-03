# 上游同步实录：v5.7.6（2026-12）

本文记录一次完整的上游同步：为什么同步、冲突怎么取舍、哪些坑必须提前堵。
下次 sync-upstream.yml 报冲突时照着走，能省掉大半来回。

## 1. 范围与结果

| 项 | 值 |
|---|---|
| 直接上游 | Sam-Fic/EtaExpressive main = 337e1da（tag v5.7.6） |
| 源头仓库 | Mangi-11/Eta（4.0.0 线，与本仓已分叉，只作参照） |
| 分叉基点 | fa9940b（2026-11-24） |
| 落后提交 | 53 个（含安全加固批、端侧 OCR、翻译、RaTeX 公式） |
| 本仓独有提交 | 296 个（etaexp 版本线） |
| 差异规模 | 398 文件，+17827 / -19423 |
| 冲突 | 14 文件 / 28 块，自动合并 384/398 文件 |
| 合并提交 | 642d38cd |
| 修复收尾 | 87b3b89d 到 56253fee 共 10 个修复提交 |
| CI | 5878 单测 0 失败（2 skipped）+ 856 python 契约全绿 |
| 发版 | v5.7.6-etaexp.121，versionCode 2026120301 |

## 2. 动手前先判断分叉形态

不要用提交时间判断落后，用 commit 图。

```bash
git remote add upstream https://github.com/Sam-Fic/EtaExpressive.git
git fetch upstream main
git rev-list --left-right --count HEAD...upstream/main   # 左=自己独有，右=上游新增
git merge-base --is-ancestor upstream/main HEAD && echo 可快进 || echo 已分叉
git merge-tree --write-tree --name-only HEAD upstream/main | grep CONFLICT
```

只有右侧计数大于 0 才需要同步；is-ancestor 失败说明要真实 merge 而不是快进。

## 3. 冲突处置口径

三类，按顺序判：

1. 取上游：上游已经把这块做完整（含配套测试与迁移），跟着上游走。
2. 保留 fork：fork 独有能力，上游没有对应实现。
3. 并集 / 自定义：两侧各加一条，互不覆盖。

本次 28 块的实际处置：

| 文件 | 块 | 处置 |
|---|---|---|
| README.md / README_EN.md | 1 / 1 | 取上游 |
| app/build.gradle.kts | 1 | 自定义 versionCode 与 5.7.6-etaexp.121 |
| McpServerManager.kt | 1 | 取上游 reason.wireValue |
| McpHttpClient.kt | 4 | 取上游（上限 2048 / 64 页、estimatedToolChars） |
| AgentRuntimePolicy.kt | 1 | 保留 fork 工具档收窄（块外代码依赖 narrowing） |
| Prefs.kt | 2 | import 并集；常量保留 AGENT_TOOL_PROFILES |
| SettingsCatalog.kt | 3 | import 取 fork；键与条目并集 |
| SettingsScreen.kt | 1 | 取 fork import |
| McpServersScreen.kt | 1 | 取上游 toolsTruncationReason |
| AgentAppState.kt | 6 | 全取上游（configuredDefaultReasoningEffort 等新 API） |
| MarkdownContent.kt | 2 | 块公式取上游 RaTeX；兜底字号并集 |
| McpProtocolValidationTest.kt | 3 | 取上游用例 |
| AgentRuntimePolicyTest.kt | 1 | import 并集 |

判据只有一条：块外代码是否依赖块内符号。依赖就保留，否则跟随上游。

## 4. 一定要删的重复实现

同功能双实现是这类合并最隐蔽的雷。

- McpHttpClient 内联的 McpDiscoveryTruncation：与 data/model/McpServer.kt 版本同名但枚举成员不同（TOOL_COUNT 对 TOOL_LIMIT），留着必然二义。统一用带 wireValue 的 data.model 版。
- McpServerManager.lastTruncation：上游改落库 mcp_servers.tools_truncation_reason 后该字段无人写入，删。
- 一次性工具（临时签名 workflow、debug 试装 workflow、临时 sync 分支）收尾即删，别留在默认分支上。

## 5. 合并后必查清单（按实际翻车顺序）

1. version catalog 重复键：libs.versions.toml 里 ratex 在 [versions] 与 [libraries] 各留两份，TOML 重复键会让解析直接失败。合并后先扫同段重复。
2. 重复 string 资源：mcp_refreshed_truncated 在三套语言各两条（1 参与 2 参两套格式），AAPT 报 Found item more than one time。只保留与调用方参数数量一致的那条。
3. 图标 import：合并取了一侧 import，另一侧代码仍在用 Icons.Rounded.Sort / VisibilityOff / Face 等，编译期 Unresolved reference。
4. 设置项登记：主页挂了 row(key = ...) 但 SettingsCatalog 没条目，搜索命中后无处可滚。本次补 6 条：SELF_REVIEW_MODEL、SELF_REVIEW_MODE、SELF_REVIEW、HIDE_THINKING、DIAGNOSTICS_EXPORT、CHARACTER_LIST。
5. 数据类字段丢失：MarkdownCode.isMath 被上游删除但 codeBlockMathLatex 与测试仍在用，补回带默认值的字段。
6. 包路径迁移：枚举/类从 agent.mcp 并入 data.model 后，旧 import 要删。
7. 重载冲突：Prefs.defaultReasoningEffort 两侧各一份，报 Conflicting overloads。
8. 路由锚点映射：SettingsWideLayout 的 AppRoute.X::class to SettingsKeys.Y 要与 catalog 的 Route 目标一一对应（本次缺 3 条）。
9. Room schema：ETA_SCHEMA_VERSION 与 app/schemas/*.json 必须同步提交，CI 有闸门。

## 6. CI 链路的坑

- pr-check.yml 跑 lintDebug、testDebugUnitTest、assembleDebug 与 schema 校验，约 22 分钟。
- build-debug.yml（正式签名）还多两步：tools/preflight.py 静态预检（注释 / import / @Query 形状）与 856 个 python 契约。预检先于编译，改完代码先本地跑一遍：

```bash
python3 tools/preflight.py
cd app/src/test/python && python3 -m unittest discover -s . -p "test_*.py"
```

- 单测 5878 个，官方 runner 上约 22 分钟。build-debug.yml 原本 timeout-minutes 为 12，会在 DetachedTaskSupervisorTest 处被硬砍，已放宽到 30（job 40 到 75）。

## 7. 语义冲突：revision 身份契约

本次唯一需要产品决策的地方。

- fork 在 AgentConversationRevisionReducer 里加了三级兜底：historyIndex、ownerFallbackIndex（按 turnId）、trailingUserFallbackIndex（从末尾数序数），并让 completePrefix 容忍残缺工具批次。目的是消除大会话里编辑 / 删除 / 分支提示「无法定位」。
- 上游新增严格身份契约测试，要求重复 payload、crossed anchors、salvaged envelope、摘要 / 补充内容一律 fail-closed。序数对齐在「两份相同文本」时可能挑中错误轮次，测试正是防这个。

尝试过「保留兜底 + 唯一性门槛」（turnId 唯一、UI 与 history 用户消息一一对应），失败数 28 到 16 卡住；最终选择整体采用上游严格实现：

- 删掉 ownerFallbackIndex 与 trailingUserFallbackIndex，boundary() 只用严格文本匹配；
- 保留一个不依赖兜底的 diagnose()，AgentAppState 的失败提示仍能给出位置；
- danglingToolCalls 用例断言改为 assertNull（悬空工具批次现在拒绝）。

代价：极端残缺历史会提示「无法定位」；收益：不会把别的轮次的工具结果带进上下文。

## 8. 性能：诊断开关与构建类型

- StreamDiagnosticControl.update() 原本把「键不存在」当开启（fail-open），导致每帧 record() 过 @Synchronized。改为仅显式写 0 才开启，异步输出仅显式 1。
- 同一份代码、同一台机器的真机数据：

| 构建 | 帧数 | Janky | p90 | Slow UI |
|---|---|---|---|---|
| debug | 2621 | 4.81% | 53ms | 126 |
| release | 3248 | 0.25% | 17ms | 8 |

结论：debug 变体本身就慢 3 倍以上，判断流畅度只能用 release 包。

## 9. 下次同步操作手册

```bash
# 1) 判定
git fetch upstream main
git rev-list --left-right --count HEAD...upstream/main

# 2) 开分支并保留冲突现场（日期用当天，示例为 20261203）
git switch -c sync/upstream-20261203 main
git merge --no-ff --no-commit upstream/main

# 3) 预演冲突面（不改工作区）
git merge-tree --write-tree --name-only HEAD upstream/main | grep CONFLICT

# 4) 解冲突：先低风险后高风险
#    README 与测试取上游；Prefs 与 Settings 并集；MCP 与运行时跟随上游
git diff --name-only --diff-filter=U

# 5) 本地先过两道闸
python3 tools/preflight.py
cd app/src/test/python && python3 -m unittest discover -s . -p "test_*.py"

# 6) 推分支开 PR，等 pr-check 绿
git push origin sync/upstream-20261203

# 7) 合并后由 auto-release 按 versionName 发版
```

## 10. 教训清单

- 先看 commit 图，别看时间。
- 块外依赖决定取舍方向。
- 同功能双实现必须收敛成一份。
- 合并后按「构建阻断、契约测试、语义冲突」顺序修，别反过来。
- 自定义预检与 python 契约比编译器先暴露问题，本地先跑。
- 判断性能只认 release 包。
- 一次性工具与临时分支收尾就删。
