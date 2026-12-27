# 移动端应用分析流程

改写自 `dsh-infinite-gen-n/knowledge/mobile-reverse.md`：保留解包、静态与动态分析步骤，去掉补丁、重打包与校验绕过段。

## 准备

- 记录样本信息：文件路径、包名、版本号、签名信息、来源。
- Android：`apktool d 样本.apk -o out_apktool`（资源与 smali）；`jadx -d out_jadx 样本.apk`（Java 反编译）。
- iOS：`unzip 样本.ipa`；Mach-O 用 Ghidra 或 Hopper 打开；`class-dump -H App.app -o headers`。

## 静态分析

1. 清单与权限：包名、版本、组件导出状态、权限列表、`network_security_config`。
2. 入口与路由：Activity/Service/Receiver 与 Flutter/RN 入口；找出页面到接口的调用链。
3. 通信层：搜索网络库类名与拦截器（如 okhttp3、Retrofit、URLSession），列出接口、加密参数位置、字段名。
4. 校验逻辑：搜索 `isValid`、`verify`、`license`、`token`、`expire` 之类字符串，定位调用链，记录判定条件与输入来源。
5. 存储：SharedPreferences、SQLite、Keychain 文件清单与字段（只看 schema 与是否明文）。
6. 壳与加固：apktool 失败或 smali 异常时记录加壳特征（段名、类名、加载顺序），作为材料标注。

## 动态分析（只做观察与记录）

- 附加进程：`frida -U -f <包名> -l observe.js`，在目标方法处打日志记录参数与返回值，不修改返回值。
- 网络：包装请求函数，记录方法、URL、请求头与响应长度；对证书绑定情况据实记录。
- 存储：`adb shell run-as <包名>` 或应用私有目录副本，导出数据库后看表结构（只读副本）。
- 时间线记录：操作、时间、触发方法、输出摘要，供复现。

## 交付

- 结构表：包名、入口、组件清单。
- 接口表：方法、URL、鉴权字段、加密方式。
- 校验表：函数、条件、输入来源、结论。
- 风险项：明文密钥、弱存储、调试开关（写明位置与修法）。
