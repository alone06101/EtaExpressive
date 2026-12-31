package io.github.mangi.eta.agent.lsp

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * M2 路线 B：随包携带的 aarch64 sqlite3（Termux 3.55.0 构建 + 4 个依赖库），
 * 直接对 /data/adb/lspd/config/modules_config.db 执行 SQL（免复制、免回写）。
 *
 * 资产放在 assets/lsp/sqlite/ 下，每个文件都钉死 SHA-256；第一次使用时解到
 * filesDir/lsp/sqlite/，校验不过就拒绝执行，防止同名文件被替换成别的二进制。
 */
object LspSqliteBackend {
    const val DB_PATH = "/data/adb/lspd/config/modules_config.db"
    private const val ASSET_DIR = "lsp/sqlite"
    private const val BIN_DIR = "lsp/sqlite"

    /** asset 名 -> SHA-256。 */
    val ASSETS: List<Pair<String, String>> = listOf(
        "sqlite3" to "3bc60f4ea872a54736fe051bde66e6a5988846db478ba4040d1b29ce40831456",
        "libandroid-support.so" to "739cf829511d71dafd6c67fdbb70f3f0c6048642ea2e1967790ee961fde14430",
        "libncurses.so.6" to "b3926cd5debc735a6625d958f9e20538445b2a94aff4cffec473038cc6894a14",
        "libncursesw.so.6" to "b3926cd5debc735a6625d958f9e20538445b2a94aff4cffec473038cc6894a14",
        "libreadline.so.8" to "7437d5e30e2a326f3000286295cb9ba30a2e45f9ca5a91feba9ec12d0f1a161d",
        "libz.so.1" to "df5e95e3ea1ffb8f2e0dcebfc43a6c0824b6aebec11752ad8f8764123e24f8a6",
    )

    fun scopeUpsertSql(module: String, pkg: String, userId: Int): String =
        "INSERT OR REPLACE INTO scope(module_pkg_name, app_pkg_name, user_id) " +
            "VALUES ('$module', '$pkg', $userId);"

    fun scopeDeleteSql(module: String, pkg: String, userId: Int): String =
        "DELETE FROM scope WHERE module_pkg_name = '$module' AND app_pkg_name = '$pkg' AND user_id = $userId;"

    fun scopeListSql(module: String): String =
        "SELECT app_pkg_name FROM scope WHERE module_pkg_name = '$module' ORDER BY app_pkg_name;"

    /** 生成 root shell 一行命令：LD_LIBRARY_PATH 指到解压目录，再跑 sqlite3。 */
    fun commandFor(sqlitePath: String, sql: String): String {
        val dir = File(sqlitePath).parent.orEmpty()
        return "LD_LIBRARY_PATH=$dir $sqlitePath $DB_PATH \"$sql\""
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun matches(bytes: ByteArray, expected: String): Boolean =
        sha256(bytes).equals(expected, ignoreCase = true)

    /** 解出资产并逐个校验 SHA-256，返回 sqlite3 绝对路径；任一文件不对返回 null。 */
    fun ensureInstalled(context: Context): String? {
        val dir = File(context.filesDir, BIN_DIR)
        if (!dir.isDirectory && !dir.mkdirs()) return null
        for ((name, expected) in ASSETS) {
            val target = File(dir, name)
            val existing = target.isFile && runCatching { matches(target.readBytes(), expected) }.getOrDefault(false)
            if (!existing) {
                val loaded = runCatching {
                    context.assets.open("$ASSET_DIR/$name").use { it.readBytes() }
                }.getOrNull() ?: return null
                if (!matches(loaded, expected)) return null
                if (!runCatching { target.writeBytes(loaded) }.isSuccess) return null
            }
            if (!target.setExecutable(true, true)) return null
        }
        return File(dir, "sqlite3").absolutePath
    }
}
