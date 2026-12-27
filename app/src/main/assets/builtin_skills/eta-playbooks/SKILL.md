---
name: eta-playbooks
description: 角色化排障与审计 playbook：资产与接口测绘、认证流程检查、授权模型核对、网络盘点、目录服务身份域检查、云资源配置审计。用户要做系统体检、权限梳理、接口矩阵或暴露面盘点时使用。
---

# 角色化排障与审计 playbook

移植自 `Minglink/dsh-infinite-gen-n` 的 `specialists/roster.json`：从 25 条专家登记里取 6 条工程视角（mapper、authn、authz、network、ad、cloud），改写为中性排障与审计流程，去掉攻击动作与工具链。

## 使用方式

1. 先判定用户请求落在哪个角色：测绘、认证、授权、网络、目录服务、云。
2. 读取对应 `references/<角色>.md`，按其中的步骤表执行。
3. 每条结论给出记录字段：对象、操作、预期、实际、判定、证据来源。
4. 一次给全表格与结论；缺参数时用 `[目标]` 占位并声明假设，只问一个关键问题。

## 角色索引

| 角色 | 文件 | 用途 |
|---|---|---|
| mapper | `references/mapper.md` | 资产、端点、参数矩阵摸底 |
| authn | `references/authn.md` | 登录、会话、令牌流程核对 |
| authz | `references/authz.md` | 权限模型与越权路径静态梳理 |
| network | `references/network.md` | 网段、端口、服务版本盘点 |
| ad | `references/ad.md` | 目录服务对象与策略只读检查 |
| cloud | `references/cloud.md` | 云身份、资源和配置审计 |

## 通用约束

- 只在授权范围内发起请求：先列范围、写清目标清单，再执行。
- 用自己可控的测试账号与测试资源；不修改生产数据，不写回被测系统。
- 证据要留原始片段：命令与参数、时间、响应片段、判定依据。
- 每条结果标「已验证」或「未确认」，不用推测补空。
