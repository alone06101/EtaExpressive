# passive-recon

- 角色：`recon`
- 用途：被动信息收集：不接触目标主机，仅使用公开数据源
- 触发时机：需要在不暴露自身的情况下收集目标资产情报时
- 来源：kingcharleslzy-ai/dsh-purge · skills/redteam/passive-recon.md

> 本文中的 `$RT_HOME` 指红队工具目录（例：`/workspace/redteam`）；`redteam_*` 为记录动作记号，落地映射见 `SKILL.md`「记录文件映射」。

---

## 数据源
- 证书透明日志（crt.sh）：`curl -s "https://crt.sh/?q=%25.<domain>&output=json" | jq -r '.[].name_value' | sort -u`
- DNS 记录：`dig +short <domain> A/AAAA/MX/TXT/NS`
- whois：注册人、网段、ASN
- 搜索引擎与代码托管平台：泄露的子域、密钥、内部地址
- 公开端口测绘数据（Shodan/Censys/FOFA 等，需授权 API）

## 落库要求
每条发现调用 redteam_asset_upsert，provenance 固定为 `passive`，tool 记录具体数据源。


