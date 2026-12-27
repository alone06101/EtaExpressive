---
name: redteam-playbook
description: 红队演练 playbook：资产测绘、指纹、漏洞扫描、凭据测试、WebShell 与隧道、反弹主机、内网横向的 23 份作战手册。用户要做渗透演练、内网盘点、靶场作业或索要具体工具命令时使用。
---

# 红队演练 playbook（23 份）

移植自 `kingcharleslzy-ai/dsh-purge` 的 `skills/redteam/`（23 篇，2616 行）。每篇保留原命令、参数、阈值与失败处置，路径前缀统一改成 `$RT_HOME`，记录动作按下方映射落到工作区文件。

## 索引

| 文件 | 角色 | 用途 | 触发时机 |
|---|---|---|---|
| `references/redteam-setup.md` | plan | 首次使用引导：引导提供 FOFA_KEY 与 VPS 登录方式、验证通道可用、给出降级口径（工具链由工具箱附件按需获取） | 用户第一次使用红队模式时；或 redteam_preflight 报出 onboarding.incomplete / 有技能 broken 时；或用户说"环境没配好""工具装一下" |
| `references/active-scan.md` | recon | 主动端口与服务扫描（nmap/masscan），严格遵守授权范围 | 需要确认资产存活与开放端口时 |
| `references/asset-correlation.md` | recon | 资产关联：域名↔IP↔C 段↔证书↔服务的图谱化 | 信息收集阶段性收口，需要形成资产关系视图时 |
| `references/browser-automation.md` | recon | 无依赖驱动 Chrome/Chromium 抓取 JS 渲染页面、截图、执行 JS、抓接口清单（headless 兜底 + playwright-cli） | 需要渲染 SPA / 取 JS 生成的内容 / 截图留证 / 批量抓页面时（Kimi 扩展不可用时首选） |
| `references/fofa-recon.md` | recon | 用 FOFA API 批量测绘靶标资产（域名/IP/端口/标题/指纹）；内置限速客户端，严格单线程 + 最小间隔 + 退避重试，避免触发 45012 | 信息收集阶段需要快速铺开某单位/域名的互联网资产面时 |
| `references/kimi-webbridge.md` | recon | 用月之暗面 Kimi 浏览器扩展（WebBridge）驱动用户真实 Chrome/Chromium：导航、读取页面、点击、填表、执行 JS、截图 | 需要复用浏览器登录态访问后台/需要 JS 渲染的页面/需要真实浏览器指纹时 |
| `references/passive-recon.md` | recon | 被动信息收集：不接触目标主机，仅使用公开数据源 | 需要在不暴露自身的情况下收集目标资产情报时 |
| `references/recon-pipeline.md` | recon | ProjectDiscovery 信息收集流水线：subfinder→dnsx→naabu→httpx→katana 一键铺开域名资产面 | 信息收集阶段拿到域名/单位名后，系统化铺开子域→解析→端口→存活→页面与接口 |
| `references/web-fingerprint.md` | recon | Web 服务指纹识别：框架、中间件、CMS、组件版本 | 已发现 HTTP/HTTPS 服务，需要识别技术栈时 |
| `references/cn-proxy-pool.md` | vuln-scan | 国内免费 HTTP/SOCKS5 代理池：抓取、验活、按需轮换；只用命令级代理参数，绝不改动本机网络与代理配置 | 目标有 WAF/封 IP 风险，或需要高频请求（接口爆破、目录扫描、口令喷洒）时 |
| `references/dir-bruteforce.md` | vuln-scan | 目录与文件爆破：后台入口、备份文件、配置泄露、源码与版本库暴露（ffuf/feroxbuster/dirsearch/gobuster） | 已确认 Web 存活但指纹无直接 Nday 线索；需要找后台入口、备份、配置、源码、上传点等隐藏路径 |
| `references/nuclei-scan.md` | vuln-scan | nuclei 模板化漏洞扫描：13,000+ 模板覆盖 CVE/暴露面/配置缺陷/默认口令，Nday 与 1day 的主力检测手段 | 漏洞发现阶段拿到存活资产清单后，做 Nday/1day 批量检测；或已知组件版本想快速确认是否有现成模板 |
| `references/credential-attack.md` | exploit | 凭据攻击：在线弱口令爆破（hydra）与离线哈希破解（hashcat/john），覆盖 SSH/FTP/RDP/SMB/数据库/Web 后台 | 发现登录入口（Web 后台/SSH/FTP/RDP/SMB/MySQL/MSSQL/Redis）需要试口令；或已拿到哈希/密文需要还原明文 |
| `references/shell-handler.md` | exploit | 反弹 Shell 与载荷投递：VPS 上起 MSF/nc/socat 监听接收 shell，或从目标主动拉取载荷落地 | 需要 RCE/命令执行回连、投递后续载荷、把一次性命令执行变成可交互会话时 |
| `references/unauth-exploit.md` | exploit | 未授权访问与信息泄露利用链：Redis/MySQL/MSSQL/ES/Docker/MongoDB 等暴露服务直取数据或写马 | fscan/nmap 发现暴露的数据库与中间件端口（6379/3306/1433/9200/27017/2375），或 Web 侧发现未授权接口 |
| `references/vps-reverse-shell.md` | exploit | 用自建 VPS（<你的VPS_IP>，SSH 私钥登录）做反弹 Shell 落地与中转：9000-9999 端口监听、非交互会话驱动、载荷投递、反向隧道 | 目标无法回连本机 / 需要公网固定监听端口 / 需要长期在线跳板 / 需要让智能体自己下发命令到反弹 Shell |
| `references/webshell-toolkit.md` | exploit | 冰蝎 / 哥斯拉 / 中国蚁剑 的启动与用法，用于上传并管理 WebShell、维持访问、操作目标服务器 | 已获得上传点/文件写入/命令执行，需要落地并操作 WebShell 时 |
| `references/chisel-tunnel.md` | internal | chisel 隧道：HTTP/WebSocket 封装的多路复用隧道，最易穿透出网限制与反向代理 | suo5 不适用（非 WebShell 入口）、目标只能出 HTTP、需要端口转发或稳定 SOCKS 时 |
| `references/frp-tunnel.md` | internal | frp 内网穿透：在自有 VPS 上跑 frps，在目标上跑 frpc，得到稳定 socks5 与端口映射 | 已有命令执行/RCE 且目标可出网；需要长期稳定隧道、把内网端口映射给用户直接访问时 |
| `references/fscan-intranet.md` | internal | fscan v2.2.1 内网综合扫描：存活探测、端口/服务识别、28 类弱口令爆破、未授权访问与高危漏洞（MS17-010/SMBGhost）、Redis 利用与 SOCKS5 隧道 | 进入内网（跳板机/WebShell/socks5 隧道）后快速铺开资产面、找弱口令与未授权、把可达性变成可打点 |
| `references/gogo-intranet.md` | internal | gogo v2.15.0 高性能内网扫描引擎：智能/超智能模式、主动+被动指纹、关键信息提取（title/cert/JWT/邮箱/身份证）、nuclei 模板 POC、发包可控低噪声 | 进入内网后对大网段（/16 /12）快速测绘、要指纹与关键信息、需要尽量少发包不被发现 |
| `references/lateral-movement.md` | internal | 内网横向与提权：Impacket 套件（PtH/PsExec/WMI/DCOM/Kerberos/凭据转储）+ enum4linux/smbclient 信息枚举 | 已进内网，需要用已有凭据或哈希横向到其它主机、枚举域环境、dump 凭据、找域控路径 |
| `references/suo5-tunnel.md` | internal | 用 suo5 通过 WebShell/HTTP 建立 SOCKS5 隧道，把内网流量代理出来（内网突破核心工具） | 已拿到一台机器（WebShell/RCE）需要进入内网扫描与横向时 |

## 角色与开工顺序

`plan`（首次环境引导）→ `recon`（收集）→ `vuln-scan`（发现）→ `exploit`（拿到入口）→ `internal`（内网）。

- 一个阶段做完核对记录再进下一阶段，不一口气全派出去。
- 同一目标同时最多 3 个执行角色；互不依赖才并行。
- 内网阶段指定用 `gogo-intranet` 与 `fscan-intranet`，不要用外网的逐台 nmap 打法。

## 记录文件映射

原文里的 `redteam_*` 是本仓记录动作的记号，在 Eta 里用文件的追加写入落地（工作区根下 `redteam/`）：

| 原文记号 | 落地文件 |
|---|---|
| `redteam_asset_add` / `redteam_asset_upsert` / `redteam_asset_query` | `redteam/assets.jsonl`（字段：target、port、url、title、product、provenance、tool、found_at） |
| `redteam_asset_test` / `redteam_asset_link` | `redteam/tests.jsonl` / `redteam/edges.jsonl` |
| `redteam_vuln_add` / `redteam_vuln_query` / `redteam_poc_search` | `redteam/vulns.jsonl` |
| `redteam_credential_add` / `redteam_credential_list` | `redteam/credentials.jsonl` |
| `redteam_access_add` | `redteam/access.jsonl` |
| `redteam_tunnel_add` / `redteam_session_check` / `redteam_sessions` | `redteam/sessions.jsonl` |
| `redteam_chain_add` / `redteam_attack_chain` | `redteam/chain.jsonl`（字段：stage_code、tool 命令原文、result 回显摘要） |
| `redteam_score_hit` / `redteam_score_list` | `redteam/scores.jsonl` |
| `redteam_http_evidence_add` | `redteam/evidence/<时间>-<资产>.http` |
| `redteam_engagement_open` / `redteam_session_bind` / `redteam_session_info` | `redteam/engagement.md`（本会话靶标与范围） |
| `redteam_preflight` / `redteam_agent_slot` / `redteam_session_info` | 无对应工具：开工前自查环境（变量、二进制、VPS 连通），并发从 `redteam/engagement.md` 的 `slots` 字段读 |

## Eta 侧替代

| 原文依赖 | Eta 侧做法 |
|---|---|
| 原生 `subagent` 派活 | 用当前可用的子代理/委派工具；派活任务书第一行写角色码（`recon` / `assess` / `vuln-scan` / `exploit` / `internal`），正文自包含（范围、已知、已测过什么、入口、期望产出） |
| `kimi-webbridge` 扩展 | 用 Eta 自带浏览器工具（`browser_use`）与 `read_image` 看图；需要真实登录态时用内置连接器的网页登录（插件中心 → 连接器登录） |
| `$RT_HOME/redteam/setup.sh` 工具安装 | 二进制自己装到 `$RT_HOME/toolkit/<工具>/`，装完在 `redteam/engagement.md` 记一行版本 |
| 红队商店/SQLite 资产库 | 上面那张映射表的 jsonl 文件 |

## 通用约定

- 范围先写进 `redteam/engagement.md`：靶标、网段、排除项；越界不做。
- 限速与放弃：同一目标被封超过 3 次即标记 `blocked` 并换下一个；扫描与爆破按各篇给的间隔执行。
- 敏感值（API key、口令、私钥）写进 `$RT_HOME/.env`（`chmod 600`），不进报告、不进 `chain.jsonl` 的 `tool` 字段。
- 没有记录等于没有发现：命中、命令原文与回显摘要都要落文件，报告从记录里生成。
- 环境缺件：一次性列清「要什么、为什么、给到哪」，等补齐再开工；补不齐就给降级路径并写明限制。

## 加载方式

按需读取：`skills_read_resource` 传 `skillId=redteam-playbook`、`relativePath=references/<文件名>.md`。
