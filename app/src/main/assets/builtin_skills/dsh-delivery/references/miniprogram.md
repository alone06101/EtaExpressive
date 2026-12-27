# 小程序包结构分析

改写自 `dsh-infinite-gen-n/knowledge/miniprogram.md`：保留取包、解包与静态分析，去掉重打包回灌段。

## 获取与解包

1. 本机缓存路径（以实际环境为准）：PC 端 `%APPDATA%\Tencent\WeChat\XPlugin\Plugins\RadiumWMPF`，手机端 `/data/data/com.tencent.mm/MicroMsg/.../appbrand/pkg/`。
2. 解包工具（任选，按已安装的为准）：`unveilr 样本.wxapkg -o out_dir` 或 `wxappUnpacker`。
3. 产物：`app.json`（页面路由）、`app-service.js`（业务逻辑）、`pages/`（WXML/WXSS 模板样式）、分包目录。

## 静态分析

- 路由表：从 `app.json` 与 `pages/` 列出页面路径、参数来源、对应接口。
- 接口：`grep -oE "https?://[a-zA-Z0-9./_-]+" app-service.js`；再搜 `wx.request`、`updateManager`、`getStorage` 调用点。
- 签名与参数构造：搜 `encrypt`、`sign`、`token`、`aes`、`rsa`、`md5`、`secret` 相关函数，记录参与字段与顺序。
- 常量与配置：搜索 `appid`、`version`、`env`、`baseUrl` 与本地存储键名。

## 动态分析（观察记录）

- 开发者工具打开解包目录（需有效 appid），在 `wx.request` 前打日志记录参数。
- 记录本地存储键与值类型：`wx.getStorageSync` 调用点与键名。
- 记录登录态字段与过期时间。

## 交付

- 路由表：页面路径、参数、对应接口。
- 接口表：方法、URL、鉴权方式、签名参与字段。
- 存储表：键名、类型、是否含敏感值。
- 未覆盖项：云函数、分包、动态下发模块，写明原因。
