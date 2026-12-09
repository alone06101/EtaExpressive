# 构建失败模式与处理步骤

记录本项目 CI 上真实发生过的失败类型、根因与对应处理步骤，避免重复踩。
凡是「本可静态发现」的，都已经收敛到 `tools/preflight.py`，并在
`build-debug.yml` 与 `auto-release.yml` 的编译之前执行。

## 1. DAO 注解与函数声明被拆开

**现象**：KSP 阶段报 `Each bind variable in the query must have a matching function parameter` 或 `An abstract DAO function must be annotated with one and only one of ...`。

**根因**：在某个函数声明「之前」插入新方法时，容易插到上一个方法的 `@Query`
与它自己的声明之间。于是那个 `@Query` 挂到了新方法上，原方法变成没有注解的
抽象函数。

**处理步骤**：

1. 插入 DAO 方法时，锚点选「上一个完整函数块之后」，不要选「函数声明行之前」。
2. 提交前跑 `python3 tools/preflight.py`，它会检查每个注解后面是否紧跟声明。

## 2. 缺 import

**现象**：`Unresolved reference 'xxx'`。

**根因**：新增代码引用跨包符号时凭记忆写，没核对是否已 import。

**处理步骤**：

1. 新增跨包引用后立刻确认 `import` 行存在。
2. `preflight.py` 覆盖了一批高频符号（`AndroidAgentLogger`、`safeLogType`、
   分析导入导出相关类、`DatabaseTestRetryRule`）；用全限定名引用时不算缺 import。
3. 扩充脚本里的 `KNOWN_SYMBOLS` 就能持续覆盖新的高频符号。

## 3. @Query 绑定变量与参数不一致

**现象**：KSP 报缺参数。

**根因**：改 SQL 或改了参数名，只改了一边。

**处理步骤**：同上，`preflight.py` 会比对 `:name` 与函数参数列表。
它只在冒号前是等号、逗号、左括号或空白时才认作绑定变量，避免把
`https://host`、`{"k":true}` 里的冒号当成参数。

## 4. 契约测试与实现不一致

**现象**：Python 契约测试失败，例如要求 `supportsGptSpeedBinding(runProvider, runModel)`。

**根因**：改动了被断言的具体表达式，但没看测试。

**处理步骤**：

1. 改动可能是「契约」的表达式前，先 `grep app/src/test/python` 看有没有断言它。
2. 如果实现语义确实要变，同步改契约测试并在提交信息里说明为什么变。

## 5. Robolectric 与共享 DB 的环境性失败

**现象**：`Failed to fetch maven artifact ...android-all-instrumented`（429 限流），
或迁移测试报 `expected:<41> but was:<5>`、`Can't downgrade database from 41 to 38`。

**根因**：同一 JVM 内所有测试类共享应用私有目录，别的测试类留下的 SQLite 连接
不归单例管，清库后仍可能把旧版本写回；429 是 Maven Central 限流。

**处理步骤**：

1. 先判断是不是环境问题：失败用例每次不同、同类其它用例都通过 → 环境。
2. 已知脆弱类挂 `DatabaseTestRetryRule`（确定性重试，持续失败仍然会红）。
3. `setUp` 里的清库改为重试删除，删不掉时明确报错，不要让它伪装成业务断言失败。
4. 纯 429 的失败直接重跑，不要改业务代码。

## 6. Gradle 插件解析失败

**现象**：`Plugin [id: 'org.gradle.toolchains.foojay-resolver-convention', version: '1.0.0'] was not found`。

**根因**：Gradle Plugin Portal 瞬时不可用，`settings.gradle.kts` 本身没有变化。

**处理步骤**：确认该文件近期无改动后先重跑一次。

**已采取的根本修法**：该插件已从 settings.gradle.kts 移除。它只用于「缺 JDK 时自动下载工具链」，
而 CI 由 actions/setup-java 预装 JDK 25、本地开发也自带 JDK，属于纯冗余依赖；
每多一个 Plugin Portal 依赖就多一次配置阶段失败的机会（曾连续两次 24 秒 BUILD FAILED）。
将来确实需要工具链自动下载时再启用。

## 7. 发布链路

- 只有 `versionName` 变化且对应 tag 不存在时才会真正发版；文档提交会被跳过。
- 已经失败过、但 `versionName` 未变的提交，需要手动触发 `auto-release.yml`
  才会重新构建发布。
- 创建 Release 前会检查同名 Release 是否存在，避免与 tag 触发的路径撞车。

## 8. 跨进程调用不能被协程超时打断

**现象**：导入分析文件时永远提示「正在恢复上次运行」，两个入口（备份页、空白会话长按）都被挡住；加 `withTimeoutOrNull` 和看门狗都没用，日志里连一条超时告警都没有。

**根因**：`AgentAppState.recoverRuntimeRuns()` 通过 `AgentRuntimeClient` 走跨进程 Binder 调用。运行时服务不可达时，线程阻塞在 `binder transact` 上——这类阻塞不经过协程挂起点，`withTimeoutOrNull` 取消不了它，`finally` 也就不执行，锁一直被持有。

**误判过程**（值得记下来）：先怀疑「锁没释放」，于是加超时、加看门狗，连续两版都没解决。真正该问的第一句话是「这个前置条件合理吗」：恢复只刷新已有会话的外部运行状态，与导入写一条新会话没有数据冲突（持久化都走 `conversationPersistenceMutex`），它本来就不该成为导入的前置条件。

**教训**：

- 给 suspend 函数加超时前，先确认它内部有没有阻塞调用（Binder、文件锁、同步 IO）；
- 拿不准时，优先问「这个检查是否必要」，而不是「怎么让它更快通过」；
- 判据里只保留真会冲突的条件：会话生成中、上下文压缩中、子代理运行中、模型切换中、手动压缩挂起。

## 9. 同一个实体有两个 id 时，写与读必须用同一个

**现象**：「工具档」切到纯聊天后，模型仍能执行 uname -a、仍能读屏幕。芯片显示是纯聊天，功能完全没被收窄。

**根因**：模型在 UI 层有两个标识——AgentModelOptionUi.id（模型配置条目的 UUID）与 AgentModelOptionUi.modelId（真实模型名，如 deepseek-flash）。写入档位时用了 id，而运行期 constrain 读取 config.model，也就是 modelId，两者永不相等，于是每次都回落到默认值 ALL。

**取证方式**：设备上的偏好文件直接给出答案——两条同源映射用了不同的 key：

```
agent_tool_profiles                  : "provider|9f2c…(UUID)"    : chat
agent_compress_reasoning_effort_json : "provider|deepseek-flash" : off
```

**教训**：

- 跨层传递的 key 必须与消费方实际读取的字段对齐，不要用「看起来像 id」的那个；
- 单元测试要覆盖「写进去能不能读回来」——只测纯函数收窄会漏掉这类断链；
- 诊断日志不要只在「值非默认」时打印：最需要的一次恰好是读回默认值（第一版日志就是这样把自己过滤掉的）。

## 10. 看起来像渲染问题，其实是组装问题

**背景**：给消息里的块公式接原生排版（RaTeX），连续六版才真正跑通，其中四次是我自己引入的。

| 版 | 我以为 | 实际是 |
|---|---|---|
| 1 | 正则写错 | 加在了死代码路径：解析层已把块公式转成 isMath 代码块，MarkdownText 根本收不到 |
| 2 | 找不到公式 | 入口错，应该在 MarkdownCodeBlock |
| 3-4 | 尺寸或约束算错 | RaTeXView.onMeasure 恒返回 0，clipToBounds 与 heightIn 都无效 |
| 5 | — | 换 RaTeXSpan + TextView，渲染成功但与代码块重叠 |
| 6 | — | 代码块与预览是 Box 作用域里的并列语句，画在了同一位置 |

**教训**：

- 改渲染前先问「这个分支真的会被走到吗」，用 grep 确认调用点：本次那个正则在被解析层接管后就是死代码。
- 第三方 View 包进 Compose 前先看它是否依赖外部给尺寸；onMeasure 返回 0 的组件不适合 AndroidView。
- 库有多个 API 时读源码确认语义（RaTeXSpan 是 ReplacementSpan，必须挂到占位字符上，且 create 是 suspend）。
- 同一个 Composable 里并列写两个 UI 块，先确认父级是 Column 还是 Box：Box 会叠放。

## 11. 提交前自检清单

1. `python3 tools/preflight.py`
2. 改 DAO：确认注解与声明相邻
3. 改被测试断言的表达式：`grep app/src/test`
4. 新增文案：三语 `strings.xml` 的 key 数量一致
5. 一次提交只做一类改动，便于失败时二分定位
