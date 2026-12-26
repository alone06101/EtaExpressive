# Eta × LSPosed 直连 hook 目标（2026-12-27 立项）

## 用户故事

主人对 Eta 说：「把 X 应用的高级版功能解掉」之后，Eta 自己完成三件事：
1. 写出该应用的 hook 规则（类 / 方法 / 行为）；
2. 把 X 应用加进 Eta 这个 LSPosed 模块的作用域并启用模块；
3. 重启 X 应用让 hook 生效，然后回报日志证据（命中行 / 返回值）。

## 设备现状（2026-12-27 01:2x 实测，root shell）

- LSPosed：Magisk 模块 `zygisk_lsposed`，`module.prop` = `v2.2.3 (7989)`，`lspctl status` 报 `LSPosed 2.2.3 (7986) / API: 102 / Developer mode: yes / Safe mode: no / System server: connected / Hook debug: enabled / Modules: 29 installed, 29 enabled user states`。
- 目录：`/data/adb/lspd/{config,log,modules}`；配置文件 `/data/adb/lspd/config/modules_config.db`（SQLite，含 `-wal`/`-shm`，01:12 仍在被写）。
- 数据库结构（`strings` 取得的 DDL）：

```
CREATE TABLE modules (module_pkg_name text PRIMARY KEY NOT NULL, apk_path text);
CREATE TABLE modules_state (module_pkg_name text NOT NULL, user_id integer NOT NULL,
  enabled BOOLEAN DEFAULT 0, scope_request_blocked BOOLEAN DEFAULT 0,
  PRIMARY KEY (module_pkg_name, user_id));
CREATE TABLE scope (module_pkg_name text NOT NULL, app_pkg_name text NOT NULL,
  user_id integer NOT NULL, PRIMARY KEY (module_pkg_name, app_pkg_name, user_id));
CREATE TABLE app_configs (app_pkg_name text NOT NULL, data blob NOT NULL, PRIMARY KEY (app_pkg_name));
CREATE TABLE module_configs (module_pkg_name text NOT NULL, user_id integer NOT NULL,
  group_name text NOT NULL, key_name text NOT NULL, data blob NOT NULL, PRIMARY KEY (...));
CREATE TABLE lspd_configs (key_name text NOT NULL PRIMARY KEY, data blob NOT NULL);
```

- 现成 CLI：`/data/adb/modules/zygisk_lsposed/lspctl`（353 字节 shell 包装，`exec app_process -Djava.class.path=$dir/daemon.apk ... org.lsposed.lspd.cli.CliMain`）。子命令：`status`、`stop`、`module {list,show,enable,disable,disable-all}`、`scope {list,add,remove,set,clear}`、`hook-debug`，`--json` 有结构化输出。
- **关键限制**：从 Eta 的 `su -c` shell 调 `lspctl module list` / `scope list` 均被拒：`developer commands are only allowed from an ADB root shell`；`status` 可跑。CLI 只允许 adbd 拉起的 root shell。
- 设备上**没有** `sqlite3` 可执行文件（`/system/bin` 无）；`/data/adb/modules` 里有 `zygisk_lsposed`（含 `bin/dex2oat{32,64}`、`daemon.apk`、`framework.dex`、`lspd`、`manager.apk`、`lspctl`），已有第三方模块 `com.Bilibili_Innocent_Lab.xposedmodule`、`io.github.hyperisland` 可作为 hook 模块样例参考。
- 系统里没有名为 `org.lsposed.manager` 的可见包（新版把 manager 收在模块目录里），第三方包里也没有 LSPosed 管理器。

## 实现路线

### M1 只读探测（不改任何状态）
- `lsp_status`：解析 `modules_config.db` 的 `modules` / `modules_state` / `scope` 三表，列出「模块 → 启用状态 → 作用域包名」，跑 `lspctl status` 拿 daemon 状态与模块计数。
- 读法：`su -c 'cat db[-wal][-shm]'` 拉到 app 私有目录，用 Android 自带 `SQLiteDatabase` 只读打开（不用外部 sqlite 二进制）。

### M2 作用域写入（自动勾选目标 app）
- 目标操作：`INSERT OR REPLACE INTO scope(module_pkg_name,app_pkg_name,user_id)` + `modules_state.enabled=1`（必要时补 `modules.apk_path`）。
- 两条候选实现：
  - **A（首选）**：app 私有目录里用 `SQLiteDatabase` 改完 → `su -c` 回写 `modules_config.db`（连带 `-wal`/`-shm` 一并替换）→ `su -c 'kill -9 $(pidof lspd)'`，由 Magisk 的 `service.sh` 拉起重载。
  - **B**：随包带一个 arm64 静态 `sqlite3` 直接对 `/data/adb/lspd/config/modules_config.db` 执行 SQL（省掉复制/回写，但要引入二进制资产并做签名/版本白名单）。
- 写入后立刻做读回校验（M1）并把 `lspctl status` 的模块计数纳入回报。

### M3 Eta 自身做成 Xposed 模块（配置驱动 hook 引擎）
- `AndroidManifest` 补 `meta-data`：`xposedmodule=true`、`xposedminversion=102`（与设备 API 对齐）、`xposeddescription`；`assets/xposed_init` 写入口类名。
- 入口：`IXposedHookLoadPackage.handleLoadPackage`，只处理配置里列出的包名；按 JSON 规则执行 `XposedHelpers.findClass` + `hookAllMethods`。
- 规则字段（草案）：`{ "pkg": "...", "rules": [ { "class": "com.x.Premium", "method": "isVip", "action": "return_true" | "return_const:<json>" | "replace_args:<json数组>" | "skip_original" } ] }`。
- 规则文件放 `files/lsp/`（Eta 私有）+ `/data/adb/eta-lsp/rules.json`（模块进程读，root 可写）双份，写谁看实现。
- 注意：Eta 自身已经是 `5.7.6-etaexp.NNN` 的常态发版包，加 `xposed_init` 后 LSPosed 会把它当模块识别，需要重启一次让模块进入 zygote 列表。

### M4 Eta 工具层（给 AI 用）
- `lsp_status()`：daemon 状态 + 模块/作用域清单 + 规则文件摘要。
- `lsp_scope_set(module, packages[])`：走 M2，返回写入前后作用域差异。
- `lsp_hook_write(pkg, rules)`：写规则文件（先校验类名/IPC 形态）。
- `lsp_restart(pkg)`：`am force-stop` + 拉起（或 `kill -9 $(pidof <pkg>)`）。
- `lsp_hook_log()`：读 `/data/adb/lspd/log/` 或 logcat 里 LSPosed 的模块日志，抓 hook 命中/异常行。

### M5 端到端验收
- 选一个真实目标：「X 应用的高级版功能」，先反查它的判定函数（jadx + 运行期日志），写规则 → `lsp_scope_set("io.github.mangi.eta", ["<目标包名>"])` → `lsp_restart(<目标包名>)` → 看高级版功能是否解锁 + 日志里 hook 命中。

## 已知风险与约束

1. `lspctl` 的 adbd 限制：Eta 内调用只能走 DB 直写路线，CLI 只用于本仓 CI/桌面侧诊断与读回校验。
2. 写 `modules_config.db` 时 LSPosed daemon 正持着 WAL，必须先停 daemon 再换文件，否则改动被 WAL 回滚或损坏（务必先备份 `modules_config.db*` 到 `/data/adb/lspd/backup-<时间戳>/`）。
3. 修改系统 root 域文件要求 Eta 的 su 授权稳定（当前 Android root 可用）。
4. Eta 自身成为模块后，发版包必须稳定签名，否则 LSPosed 侧模块记录会失效。
5. 目标应用的混淆名随版本变化，规则需按版本号管理（`rules.json` 里记 `versionCode` 条件）。

## 待确认（开工前）

- 首个演示目标应用包名与它「高级版」的判定点（由主人指定）。
- M2 选 A 还是 B（A 无二进制资产，B 少绕一圈但需引资产）。
- 规则引擎第一版要不要支持「改写入参」「跳过原方法调自己实现」两条（支持的话工作量翻倍）。

## 追加探测（2026-12-27 01:3x）

- root 方案是 **KernelSU**（`/data/adb/ksu`、`/data/adb/ksud`、`/system/bin/su` 为 KSU su），不是 Magisk；`/data/adb/ksu/bin/busybox` 里也没有 sqlite3（`busybox --list` 无 sqlite 子命令），全盘 `find` 也没找到 sqlite3 可执行文件。
- `/data/adb/ksu/bin/lspctl` 是 `zygisk_lsposed/lspctl` 的软链，同样受 adbd 限制；`lspctl status` 可用、`module list` / `scope list` 报 `developer commands are only allowed from an ADB root shell`。这句提示在 `daemon.apk`（jadx 解出的 `CliMain`/`CliCommand`）、`framework.dex`、`lspd`、`zygisk/*.so` 里都搜不到，是 lspd daemon 侧按调用方身份判的，改不了。
- `lspd`（pid 3319）同时持有 `modules_config.db`、`-wal`、`-shm` 三个 fd，且 `/proc/3319/maps` 映射了 `-shm` → **不能在它活着时直接替换文件**，只能走 SQLite 协议并发写。
- 试过「root chmod 0660 db 让 app uid 直写」：`getenforce` = `Enforcing`，`su 10330 -c 'echo x >> modules_config.db'` 仍 `Permission denied`（SELinux 拦 untrusted_app 进 `/data/adb`）。所以 app 进程自己写不了。
- 决定（M2 实现路线）：**root 侧 `app_process` 跑 Eta 自己的写入类**——`su -c 'app_process -Djava.class.path=<Eta base.apk> /system/bin io.github.mangi.eta.agent.lsp.LspSqlCli <sql>'`，在 root JVM 里用 `android.database.sqlite.SQLiteDatabase.openDatabase(..., OPEN_READWRITE)` 直连 `/data/adb/lspd/config/modules_config.db`，靠 SQLite 自身的 WAL 锁跟 lspd 并发；不需要外部 sqlite3 二进制、也不需要停 daemon。M1 只读复用同一条通道（`openDatabase(..., OPEN_READONLY)`）。
- 仍需验证：lspd 是否缓存了内存里的 scope（写完 DB 后新起的应用进程是否就吃到新作用域），这一步等 M2 落地后拿一个无害目标（如给 `io.github.mangi.eta` 自身加/减一个已存在模块的 scope）A/B 验。

## 既有基座与第一个演示靶（2026-12-27 01:4x）

**Eta 本身就是 LSPosed 模块**，不必从零搭：
- `app/build.gradle.kts`：`compileOnly(libs.libxposed.api)` 102.0.0 + `implementation(libs.libxposed.service)` 102.0.0；`packaging.merges += "META-INF/xposed/*"`。
- `resources/META-INF/xposed/module.prop`：`minApiVersion=102 / targetApiVersion=102 / staticScope=true / exceptionMode=protective`，`java_init.list` = `io.github.mangi.eta.ModuleMain`，`scope.list` 声明 7 项（`system`、`com.android.systemui`、`com.google.android.googlequicksearchbox`、`com.coloros.colordirectservice`、`com.heytap.speechassist`、`com.oplus.aimemory`、`com.miui.voiceassist`、`com.miui.home`、`com.mi.android.globallauncher`）。
- 入口 `ModuleMain : XposedModule`（libxposed API 102）：`onModuleLoaded` 里 `getRemotePreferences(Prefs.GROUP)`，`onPackageReady` 分派给各 `hook/*Hooks.install(...)`，日志走 `ModuleLogger`；配置写入走 `Prefs.remotePreferencesForUi(XposedService)`（`EtaApp` 实现了 `XposedServiceHelper.OnServiceListener`）。
- 现有 hook 组：SystemServer / SystemUI / GoogleEligibility / GoogleApp / HyperOsLauncher / HyperOsScreenSearch / ColorDirect / Breeno / ColorOsMemory / XiaoAi 等。

**DB 直读已跑通**（root 拷到 `/sdcard/Download/lspdb/` → 宿主机 python3 sqlite3 读）：
- `modules` 里 `io.github.mangi.eta` → `/data/app/~~7OIBuXnuVxZADa7BW1n_LQ==/io.github.mangi.eta-DS41dS8h2nI8NzGERvR0Fw==/base.apk`；`modules_state` = `(io.github.mangi.eta, user 0, enabled=1, scope_request_blocked=0)`；`scope` 现有 4 条：`com.android.systemui` / `com.miui.home` / `com.miui.voiceassist` / `system`。`modules` 表 41 行。
- `io.github.hyperisland` 自己也是模块（作用域 10 条：Settings / ScreenRecorder / SecurityCenter / Notification / system / SystemUI / milink / downloads 等）。

**第一个演示靶：HyperIsland 捐赠门禁**（承接上一个会话的实机结论）
- 旧方案：smali 改 `defpackage.t4.e(Context)` 返回 `0x7fffffffffffffff`，`smali assemble` + 自写 zip 对齐器 + `apksigner` 重打包重签名（原数据备份 `/data/local/tmp/eta/re/hyper_data.tar`，签名 CN=czero）。
- 新方案（目标形态）：不重打包，`io.github.mangi.eta` 模块作用域加 `io.github.hyperisland` → 动态规则 hook `t4.e` 返回 `Long.MAX_VALUE`。
- 需要先在代码里做：①`module.prop` 的 `staticScope=true` 要研究是否能保持（静态作用域下能否给任意第三方包勾选，还是必须改 false/换动态 scope 请求），②动态规则引擎（规则 JSON 从 RemotePreferences 读，`onPackageReady` 里按包名装链），③工具层与 scope 写入（M2）。
- 对照：CZero（`com.web.czero` 1.3.4）门禁在 `defpackage.ct0.c(Context)`（读 `czero_prefs/license_token`），是同规格的第二个演示靶，但云端接口 `app.czeropage.top/api/app` 仍 401 `supporter_required`，本地 hook 只解本地门禁。
