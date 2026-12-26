package io.github.mangi.eta.agent.lsp

import android.database.sqlite.SQLiteDatabase
import java.io.ByteArrayOutputStream
import java.io.ObjectOutputStream

/**
 * LSPosed 配置库的 root 侧写入口。
 *
 * lspctl 的 module/scope 子命令只允许 adbd 拉起的 root shell（Eta 的 su shell 被拒），
 * 而 lspd daemon 活着时一直持有 modules_config.db / -wal / -shm 三个 fd，不能直接替换文件；
 * 这里以 root 身份用 app_process 载入本类，走 SQLiteDatabase 与 lspd 并发读写同一份库
 * （SQLite 的 WAL 锁负责互斥）：
 *
 *   su -c 'app_process -Djava.class.path=<base.apk> /system/bin \
 *       io.github.mangi.eta.agent.lsp.LspLsposedCli scope-add io.github.mangi.eta io.github.hyperisland 0'
 *
 * 子命令：
 *   scope-add <module> <app> [userId]      往 scope 表插一行（已存在则覆盖）
 *   scope-remove <module> <app> [userId]   删一行
 *   scope-list <module>                    打印该模块作用域（每行一个包名）
 *   pref-put <module> <group> <key> <text> 写 RemotePreferences 的一条字符串（Java 序列化）
 *   pref-del <module> <group> <key>        删一条
 *   enable <module> [userId]               modules_state.enabled = 1
 */
object LspLsposedCli {
    private const val DB_PATH = "/data/adb/lspd/config/modules_config.db"

    @JvmStatic
    fun main(args: Array<String>) {
        val code = runCatching { dispatch(args) }.getOrElse { error ->
            System.err.println("error: ${error.javaClass.simpleName}: ${error.message}")
            1
        }
        if (code != 0) System.exit(code)
    }

    private fun dispatch(args: Array<String>): Int {
        val command = args.firstOrNull() ?: return usage()
        val database = SQLiteDatabase.openDatabase(DB_PATH, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            return when (command) {
                "scope-add" -> {
                    val module = args.getOrNull(1) ?: return usage()
                    val app = args.getOrNull(2) ?: return usage()
                    val userId = args.getOrNull(3)?.toIntOrNull() ?: 0
                    database.execSQL(
                        "INSERT OR REPLACE INTO scope(module_pkg_name, app_pkg_name, user_id) VALUES (?, ?, ?)",
                        arrayOf<Any>(module, app, userId),
                    )
                    println("scope-add ok: $module -> $app (user $userId)")
                    0
                }

                "scope-remove" -> {
                    val module = args.getOrNull(1) ?: return usage()
                    val app = args.getOrNull(2) ?: return usage()
                    val userId = args.getOrNull(3)?.toIntOrNull() ?: 0
                    database.execSQL(
                        "DELETE FROM scope WHERE module_pkg_name = ? AND app_pkg_name = ? AND user_id = ?",
                        arrayOf<Any>(module, app, userId),
                    )
                    println("scope-remove ok: $module -> $app (user $userId)")
                    0
                }

                "scope-list" -> {
                    val module = args.getOrNull(1) ?: return usage()
                    database.rawQuery(
                        "SELECT app_pkg_name FROM scope WHERE module_pkg_name = ? ORDER BY app_pkg_name",
                        arrayOf(module),
                    ).use { cursor ->
                        while (cursor.moveToNext()) println(cursor.getString(0))
                    }
                    0
                }

                "pref-put" -> {
                    val module = args.getOrNull(1) ?: return usage()
                    val group = args.getOrNull(2) ?: return usage()
                    val key = args.getOrNull(3) ?: return usage()
                    val text = args.getOrNull(4) ?: return usage()
                    database.execSQL(
                        "INSERT OR REPLACE INTO module_configs(module_pkg_name, user_id, group_name, key_name, data) " +
                            "VALUES (?, 0, ?, ?, ?)",
                        arrayOf<Any>(module, group, key, serialize(text)),
                    )
                    println("pref-put ok: $module $group/${key} (${text.length} chars)")
                    0
                }

                "pref-del" -> {
                    val module = args.getOrNull(1) ?: return usage()
                    val group = args.getOrNull(2) ?: return usage()
                    val key = args.getOrNull(3) ?: return usage()
                    database.execSQL(
                        "DELETE FROM module_configs WHERE module_pkg_name = ? AND group_name = ? AND key_name = ?",
                        arrayOf<Any>(module, group, key),
                    )
                    println("pref-del ok: $module $group/$key")
                    0
                }

                "enable" -> {
                    val module = args.getOrNull(1) ?: return usage()
                    val userId = args.getOrNull(2)?.toIntOrNull() ?: 0
                    database.execSQL(
                        "UPDATE modules_state SET enabled = 1 WHERE module_pkg_name = ? AND user_id = ?",
                        arrayOf<Any>(module, userId),
                    )
                    println("enable ok: $module (user $userId)")
                    0
                }

                else -> usage()
            }
        } finally {
            database.close()
        }
    }

    /** RemotePreferences 的值是 Java 序列化的对象，字符串就是 0xACED0005 74 <len> <utf8>。 */
    private fun serialize(value: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        ObjectOutputStream(bytes).use { stream -> stream.writeObject(value) }
        return bytes.toByteArray()
    }

    private fun usage(): Int {
        System.err.println("usage: scope-add|scope-remove|scope-list|pref-put|pref-del|enable ...")
        return 2
    }
}
