# 从 eta-flat 引入两组能力：QuickJS 插件底座 与 多云 ASR

对应两个待合并分支：

| 分支 | 提交数 | 文件 | 行数 |
| --- | --- | --- | --- |
| feat/quickjs-plugin-runtime | 4 | 35 | +5353 / -2 |
| feat/asr-pipeline | 10 | 42 | +3466 / -6 |

两分支均从 main@21693d5 切出，互不依赖，可分别合并。

---

## 一、feat/quickjs-plugin-runtime：QuickJS 插件底座 + coexist 共存变体

### 能力

- 插件运行时：.etaplugin / .zip 导入，QuickJS-NG 沙盒（16MB 堆 / 1MB 栈 / UI 3s / 工具 15s），
  宿主 API 白名单只有 storage / fs / http / tools.register / ui.render / include / log / permission。
- AI 生成插件闭环：plugin_list -> plugin_validate -> plugin_stage_install，第三步只暂存并弹确认卡，
  用户手点才落盘；配套内置技能 plugin-builder（111 行工作流规范）。
- 模型可调用插件工具：安装时注册的工具按 plugin_<name>_<hash8> 命名，每轮由 PluginRunSnapshot
  并入 additionalTools，不会与本地工具撞名。
- 声明式插件面板：17 类视图节点（文本/指标/键值/进度/提示/列表/表格/图表/步骤/按钮/开关/选项/输入/图片等）。
- coexist 共存变体：buildType coexist + applicationIdSuffix .coexist，不改变 assembleDebug /
  assembleRelease 的任务名，可与官方版同机安装。

### 移植时做的适配（与 flat 的差异）

1. flat 的插件 UI 依赖自研 Flat 主题组件，弃用原版三屏与两级组件，改为：
   PluginCenterScreen（列表/开关/删除/导入/待确认安装卡）+ PluginViewRenderer（图表降级为标签+数值文本行）。
2. flat 的 AgentToolCatalog 在 agent/model/catalog/，expr 在 agent/model/；插件工具改走 additionalTools 通道，
   避免侵入 expr 的「延迟组 + 决策收窄」目录体系。
3. flat 的 RoutingToolExecutor 只有 local/mcp 两路，新增 PluginRoutingToolExecutor 三路（插件 -> MCP -> 本地）。
4. AgentModelClient.ToolExecutor 在 expr 是 fun interface（无 close），执行器改为自带 AutoCloseable。

### 关键文件

    agent/plugin/js/{QuickJsNativeBridge,PluginJsEngine}.kt
    agent/plugin/model/{PluginModels,PluginManifestParser,PluginViewModels,PluginViewParser}.kt
    agent/plugin/runtime/{PluginManager,PluginHostBridge,PluginPackageArchive,PluginStorage,PluginValidator}.kt
    agent/plugin/tool/{AgentPluginToolCatalog,PluginToolExecutor}.kt
    ui/screens/plugins/PluginCenterScreen.kt
    ui/components/plugin/PluginViewRenderer.kt
    ui/state/AgentPluginsStore.kt
    jniLibs/arm64-v8a/libeta_quickjs.so（预编译 1.05MB）
    assets/builtin_skills/plugin-builder/SKILL.md
    scripts/native/quickjs/eta_quickjs_jni.c + scripts/build-quickjs-native.ps1

---

## 二、feat/asr-pipeline：多云语音识别

### 能力

- 6 个识别渠道：千问实时/短音频/文件、豆包、MiMo、DeepSeek；配套 OSS 中转（OSS4-HMAC-SHA256 预签名）。
- 录音 -> 流式/整段识别 -> 转写纠错（用当前对话模型，失败保留原文）-> 交付输入框。
- 独立设置页（M3）：总开关、渠道选择、按渠道凭据、OSS、纠偏开关。

### 移植时做的适配（与 flat 的差异）

1. OssSpeechSigner 改为自包含纯 JDK：expr 没有 data.model.SpeechCredentials/SpeechOssConfig，也没有 flat 的
   SpeechFailure 体系，故输出 SignedRequest(method,url,headers)，由调用方用自己的 HTTP 栈发。附 4 个单测。
2. SpeechTranscriptRefiner 去 purpose：expr 的 ProviderRequest 无 purpose 字段（源码头注释已说明），
   纠错请求改为 tools 传空数组，语义等价且不改既有协议；7 个 import 由 agent.model.provider.* 收到 agent.model.*。
3. EtaSpeechPhase/EtaSpeechState 单独成文件：flat 把状态机与 Composable 反馈面板放在同一文件，这里只取数据部分。
4. SettingsDataStore 补三件套：speech_settings_v1 键、speechJson（ignoreUnknownKeys/encodeDefaults/
   coerceInputValues）、speechSettingsFlow / speechSettings / setSpeechSettings。
5. 资源去重落库：从 flat 的三份 strings_voice.xml 逐条比对后只写 expr 缺失项（各语言 127 条，合计 381），
   另补 2 条 repo_err_speech_*；整文件覆盖会撞 expr 已有同名资源。
6. 输入栏接线采用回退策略：豆包就绪时完全走原链路，只有豆包未就绪才让多云接管
   （MultiProviderSpeech.available 判据 = 识别开关 + 凭据齐全 + 端点合法）。
   两套占麦机制（AudioManager 租约 vs 进程级 Mutex）靠这个判据互斥，不同时启用。
7. 修掉一个隐藏挂起点：SpeechInputController.start() 在 recognitionEnabled=false 时静默 return@launch，
   既不回调也不报错；适配层已前置判断，并加 120s 看门狗。

### 关键文件

    agent/voice/audio/（9）SpeechAudioLease SpeechHttp SpeechPcmDecoder SpeechPcmOutput
                            SpeechProtocol SpeechRecorder SpeechSegmentFade SpeechSocket SpeechSseReader
    agent/voice/asr/（12）SpeechInputController SpeechOssUpload DoubaoAsrCodec QwenTranscript
                           StreamingSpeechRecognition FileSpeechRecognition MimoSpeechRecognition
                           DeepSeekSpeechRecognition SystemSpeechRecognizer SpeechTranscriptRefiner
                           OssSpeechSigner MultiProviderSpeech
    agent/voice/ui/EtaSpeechPhase.kt
    data/model/SpeechSettings.kt（18 类型）
    data/repository/{SpeechSettingsRepository,SpeechCredentialsUnavailable}.kt
    ui/screens/voice/SpeechAsrSettingsScreen.kt
    res/values*/strings_voice.xml（三语言各 127 条）

---

## 三、验证

### CI（两个分支都新增 .github/workflows/plugin-compile-check.yml）

触发：推送 feat/**、对 main 的 PR、手动触发。

    ./gradlew --no-daemon --no-configuration-cache \
      :app:compileDebugKotlin :app:compileCoexistKotlin

手动触发时额外执行 :app:assembleCoexist 并上传未签名 APK（证明打包链路通）。
失败时 job summary 会把 e: file:// 开头的行摘出来，便于按行号定位。

本地未能完成 Gradle 编译：本环境访问 dl.google.com/dl/android/maven2 被 TLS 重置
（error:0A000126 unexpected eof），AGP 插件解析不到，属环境问题而非代码问题。
静态侧已做：新增文件对 io.github.mangi.eta.* 的 import 缺失为 0、括号配平全通过、资源引用缺失为 0。

### 真机用例（改过 UI，必须过这四条）

1. 豆包已配置：长按听写仍走原链路，文本正常落输入框。
2. 豆包未配置 + 设置页配了千问/DeepSeek/MiMo：长按听写由多云接管并出文本。
3. 两者都没配：听写条原位出「未配置」提示，右侧圆钮可直达设置。
4. 听写中熄屏：ACTION_SCREEN_OFF 停录，active 归位，无残留麦克风。

### 插件侧用例

1. 设置 -> 插件：空态文案正确；FAB 可导入 .etaplugin。
2. 让模型用 plugin-builder 生成一个最小插件 -> plugin_validate 通过 -> plugin_stage_install 弹确认卡 ->
   手点确认后出现在列表，开关可用。
3. 插件注册的工具在下一轮出现在工具目录里，调用一次能返回结果。
4. coexist 变体与主线可同机安装、通知互不覆盖。

---

### 顺带修掉的契约冲突（两分支共用）

接入新路由与设置项时，仓库的 Python 源码契约抓出三处必须同步的地方，已全部修好：

1. AgentNavigator.kt 的 appRouteTypes 必须登记新路由（漏了会在运行期抛「未登记的 NavEntry 类型」）。
   已补 AppRoute.Plugins 与 AppRoute.SpeechAsrSettings。
2. SettingsWideLayout.kt 必须为新设置项登记「路由 -> 锚点键」映射，已补两处。
3. ComposerDictation.kt 的云端同步判据字面量被契约锁定（离线判定必须留在 awaitReady 里），
   多云接管改写成「记一个 blocked 标记但不提前 return」，两边都满足。

另修了一个主干既有缺陷：Markdown 的 Mermaid 预览 WebView 没有实现 onRenderProcessGone，
渲染进程被系统回收时会连应用一起被杀；已补最保守的处理（声明已处理 + 清 tag，不 destroy），
并把该文件登记进 test_webview_renderer_exit_contract 的清单（清单仍是硬约束：
三个匿名 WebViewClient 都必须实现该方法）。

结果：两个分支上 python3 -m unittest discover -s app/src/test/python 均为 856 tests OK
（main 上原本有 1 个失败）。

## 四、风险与回滚

- 体积：libeta_quickjs.so 1.05MB（arm64-v8a）。不需要插件时整目录回滚即可。
- 资源键：新增 speech_settings_v1，与 flat 同键；将来与上游合并需确认 JSON 结构一致。
- 行为变更面：只有「豆包未就绪」这一条路径会走多云；豆包/离线链路代码未改动。
- 回滚：两分支独立，git revert 或直接不合并即可；插件部分可只回滚 agent/plugin + ui/screens/plugins +
  jniLibs + skill 资源四组。

## 五、许可

两组能力均源自 w3139808284-sys/eta-flat（上游 Mangi-11/Eta），GPL-3.0。
本仓继续按 GPL-3.0 分发，保留上游版权声明；QuickJS-NG 为 MIT（assets/licenses/quickjs-ng-MIT.txt）。
