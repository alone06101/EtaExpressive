# 与 Mangi-11/Eta 的功能差距盘点

本文件记录「是否把 Mangi-11/Eta 当作同步源」的判断依据、已移植项与待评估项。
结论先行：**不整体同步**，按功能点挑选移植。

## 一、为什么不当同步源

- 上游主线是 [Sam-Fic/EtaExpressive](https://github.com/Sam-Fic/EtaExpressive)，Mangi-11/Eta 是更早的源头分支，长期在 miuix / ColorOS 定制层上演进。
- 抽查 Mangi 侧 286 个提交，约六成改动依赖 miuix 组件库或 COUI 私有接口：自定义列表、卡片、导航转场、弹窗都绑在 miuix 上，移植等于把整套 miuix 绑回本仓。
- 本仓已统一到 Material 3 Expressive（M3E）加 EtaDimens 设计 token，并有 R1–R9 执法规则；引入 miuix 绑定会同时破坏设计一致性与规则闸门。
- 因此采用「按功能点挑选」：只搬与 UI 框架无关、或能用 M3E 等价实现的能力。

## 二、分类口径

| 类别 | 判据 | 处理 |
|---|---|---|
| A. 不可用 | 依赖 miuix / COUI 私有 API，或需要特定 ROM 组件 | 不移植 |
| B. 已具备 | 本仓已有等价或更强实现 | 不重复移植 |
| C. 值得移植 | 与 UI 框架解耦、能力确有缺口 | 移植并补单测与契约 |
| D. 待评估 | 需要真机或特定机型验证 | 记录后单独评估 |

## 三、已移植（C 类落地记录）

| 能力 | 来源 | 落地方式 |
|---|---|---|
| HyperOS 电源键去重与开机助理校正 | Mangi 0b7095345 | 取逻辑不取 UI，保留本仓 shouldIntercept 系列符号（提交 ea49df608） |
| 七渠道生图（含 Gemini / Vertex / Qwen 端点类型） | Mangi 生图包（fe3b0a251 起） | 只取协议层与 URL 构造，UI 与数据层自研；见 docs/ai-image-channels.md |
| 本地图片画廊 | 自研 | GeneratedImageGalleryIndex 加网格屏；生成图落 filesDir，重启不丢 |
| 通知监听自愈 | 自研（源自真机崩溃） | onListenerConnected 降级而非崩溃 |
| 公式预处理（CRLF 围栏越界） | 上游 71a3e9cdd | 采用上游实现，移除本仓 @Ignore |
| RaTeX 公式排版 | 上游 | 与上游一致 |

## 四、判定为不适用（B 类，避免重复劳动）

| 项 | 原因 |
|---|---|
| 角色会话标题 | 本仓**有**角色卡链路（CharacterCard / CharacterCardInjector / CharacterListScreen：酒馆 v2 卡导入、设定块与世界书注入、开场白），但**没有** Mangi 的 RoleplayBinding 会话绑定体系（无 RoleplayBinding、CharacterRepository、AgentAppState.roleplay）。标题来源不同，两件事不要混为一谈 |
| 默认思考深度 | 已具备 THINKING_EFFORT 体系 |
| 翻页竞态 | 本仓分页实现已避开该竞态 |
| 512K 与超长上下文预设 | 已支持手填 contextWindow；是否需要快捷档见第五节 |

## 五、待评估（D 类）

| 项 | 状态 |
|---|---|
| 上下文长度快捷预设（32K、128K、512K、1M） | 当前只能在模型编辑里手填数值；加 chips 属体验优化，约 120 行 |
| Mangi 侧的 miuix 自定义列表与卡片 | 与 M3E 冲突，除非整体换框架，否则不做 |
| COUI 深层接口（小布记忆等） | 本仓已有直连实现，无需再从 Mangi 搬 |
| 语音与播报类定制 | 需真机与特定模型验证，暂不评估 |

## 六、后续流程

1. 先从 Mangi 取提交清单，按「文件路径加依赖库」做初筛（miuix 与 COUI 直接归 A 类）。
2. 剩下的按能力点写一行说明，落到本文件的「待评估」。
3. 决定移植时：只取协议与算法层，UI 用 M3E 重写，并补 tools/preflight.py 与 python 契约能覆盖的测试。
4. 移植完成后把条目从「待评估」移到「已移植」，并同步 docs/fork-changes.md 与 README 概览。
