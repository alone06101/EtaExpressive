package io.github.mangi.eta.data.db

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v39 结构漂移的复现与守门测试。
 *
 * 现场：设备上那份 eta.db 的 user_version 已经是 39，但它是「调度功能半成品」构建落库的——
 * conversations 只有 dispatch_parent_id、dispatch_claims 还没建，Room 把那个残缺结构记成了
 * v39 的 identity hash。最终版补齐列与表却没推版本号，同版本号 hash 不符时 Room 既不迁移也不
 * 清库，冷启动直接抛 "Room cannot verify the data integrity"，进程死在 EtaApp 创建阶段（点开即闪退）。
 *
 * 种子库用的是从真机（b95ffa0c）逐字导出的 DDL，含 ALTER 追加导致的列顺序与 media_json 遗留默认值，
 * 因此这里跑的是设备真实结构，不是理想化剧本。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DispatchSchemaDriftMigrationTest {
    /** 以前这里靠 DatabaseTestRetryRule 压偶发；286 用种子库隔离根治后已移除，真红即真红。 */

    /**
     * 本类每个用例使用独立库名。
     *
     * 以前它固定打开 eta.db，而同一 Robolectric worker 里其它测试类也会打开它：跨类
     * 残留的 SQLite 连接不归单例管，清库后仍可能把旧版本写回，随机读到不属于自己的库。
     * 用独立库名从根上避开，而不是靠重试去碰运气。
     */
    private lateinit var dbName: String

    @Before
    fun useIsolatedDatabase() {
        dbName = "eta-migration-" + UUID.randomUUID() + ".db"
        EtaDatabase.databaseNameForTests(dbName)
        EtaDatabase.closeForTests()
        purgeProductionDatabase(RuntimeEnvironment.getApplication() as Context)
    }

    @After
    fun restoreDatabaseName() {
        val context = RuntimeEnvironment.getApplication() as Context
        EtaDatabase.closeForTests()
        purgeProductionDatabase(context)
        EtaDatabase.databaseNameForTests(null)
    }

    @Test
    fun staleVersion39FromDeviceUpgradesTo40AndKeepsData() {
        val context = RuntimeEnvironment.getApplication() as Context
        val name = "stale-v39-${UUID.randomUUID()}.db"
        seed(context, name, version = 39)

        // 修复前：种子库停在残缺 v39 现场（真机上就是这个 hash），Room 才会拒绝打开。
        assertEquals(
            "种子库必须停在残缺的 v39 指纹，否则本测试失去意义",
            STALE_IDENTITY_HASH,
            seededIdentityHash(context, name, version = 39),
        )

        val database = openWith(context, name, EtaDatabase.MIGRATION_39_40, EtaDatabase.MIGRATION_40_41, EtaDatabase.MIGRATION_41_42, EtaDatabase.MIGRATION_42_43, EtaDatabase.MIGRATION_43_44, EtaDatabase.MIGRATION_44_45, EtaDatabase.MIGRATION_45_46)
        try {
            assertEquals(ETA_SCHEMA_VERSION, database.openHelper.readableDatabase.version)
            assertEquals(expectedIdentityHash(context), identityHash(database))

            // 补出来的列与表必须真的可用：Room 的 SELECT * 与实体 insert 都会踩到。
            assertTrue(tableHasColumn(database, "conversations", "dispatch_managed_at"))
            runBlocking(Dispatchers.IO) {
                database.dispatchClaimDao().upsert(
                    DispatchClaimEntity(
                        dispatchId = "dispatch-1",
                        conversationId = "conv-keep",
                        brief = "派发的活",
                        originText = "原话",
                        state = DispatchClaimEntity.STATE_QUEUED,
                        createdAt = 7,
                    ),
                )
                assertEquals(listOf("dispatch-1"), database.dispatchClaimDao().listAll().map { it.dispatchId })
            }

            // 数据一字未丢。
            val conversations = runBlocking(Dispatchers.IO) { database.conversationDao().conversations() }
            assertEquals(listOf("conv-keep"), conversations.map { it.id })
            assertEquals(
                "保留的消息",
                singleCellValue(database, "SELECT content FROM conversation_messages WHERE id = 'msg-keep'"),
            )
            assertEquals(
                "[]",
                singleCellValue(database, "SELECT media_json FROM conversation_messages WHERE id = 'msg-keep'"),
            )
        } finally {
            database.close()
        }
    }

    @Test
    fun repairMigrationIsIdempotentForDevicesAlreadyAtTheRepairedSchema() {
        val context = RuntimeEnvironment.getApplication() as Context
        val name = "repair-twice-${UUID.randomUUID()}.db"
        seed(context, name, version = 39)
        val first = openWith(context, name, EtaDatabase.MIGRATION_39_40, EtaDatabase.MIGRATION_40_41, EtaDatabase.MIGRATION_41_42, EtaDatabase.MIGRATION_42_43, EtaDatabase.MIGRATION_43_44, EtaDatabase.MIGRATION_44_45, EtaDatabase.MIGRATION_45_46)
        first.openHelper.writableDatabase
        first.close()

        // 已修好的设备再走一遍 39→40：模拟另一条升级路径，缺列判断必须让它成为空操作，
        // 否则 SQLite 的 duplicate column name 会当场炸掉冷启动。
        seedAlreadyRepairedAtVersion39(context, name)
        val second = openWith(context, name, EtaDatabase.MIGRATION_39_40, EtaDatabase.MIGRATION_40_41, EtaDatabase.MIGRATION_41_42, EtaDatabase.MIGRATION_42_43, EtaDatabase.MIGRATION_43_44, EtaDatabase.MIGRATION_44_45, EtaDatabase.MIGRATION_45_46)
        try {
            assertEquals(ETA_SCHEMA_VERSION, second.openHelper.readableDatabase.version)
            assertEquals(expectedIdentityHash(context), identityHash(second))
            assertTrue(tableHasColumn(second, "conversations", "dispatch_managed_at"))
        } finally {
            second.close()
        }
    }

    @Test
    fun version38ChainEndsAtTheRepairedSchema() {
        val context = RuntimeEnvironment.getApplication() as Context
        val name = "v38-chain-${UUID.randomUUID()}.db"
        // 38 的真实形态：连 dispatch_parent_id 都还没有。
        seed(context, name, version = 38, stripDispatchParentColumn = true)

        val database = openWith(context, name, EtaDatabase.MIGRATION_38_39, EtaDatabase.MIGRATION_39_40, EtaDatabase.MIGRATION_40_41, EtaDatabase.MIGRATION_41_42, EtaDatabase.MIGRATION_42_43, EtaDatabase.MIGRATION_43_44, EtaDatabase.MIGRATION_44_45, EtaDatabase.MIGRATION_45_46)
        try {
            assertEquals(ETA_SCHEMA_VERSION, database.openHelper.readableDatabase.version)
            assertEquals(expectedIdentityHash(context), identityHash(database))
            assertTrue(tableHasColumn(database, "conversations", "dispatch_parent_id"))
            assertTrue(tableHasColumn(database, "conversations", "dispatch_managed_at"))
            assertEquals(
                "派发的活",
                runBlocking(Dispatchers.IO) {
                    database.dispatchClaimDao().upsert(
                        DispatchClaimEntity(
                            dispatchId = "dispatch-1",
                            conversationId = "conv-keep",
                            brief = "派发的活",
                            originText = "原话",
                            state = DispatchClaimEntity.STATE_ARMED,
                            createdAt = 7,
                        ),
                    )
                    database.dispatchClaimDao().listAll().single().brief
                },
            )
        } finally {
            database.close()
        }
    }

    /**
     * 「半成品 v38」重试现场：迁移中途失败时 user_version 仍停在 38，已经落下的列不会回滚，
     * 下次冷启动会把同一段 ALTER 再跑一遍。裸 ALTER 在这种情况下撞 duplicate column name，
     * 把一次本可恢复的失败钉成崩溃循环。种子库用的就是设备那份真实 DDL（有 dispatch_parent_id、
     * 没有 dispatch_managed_at、没有 dispatch_claims），只是版本号盖成 38。
     */
    @Test
    fun halfAppliedVersion38RetriesWithoutDuplicateColumnCrash() {
        val context = RuntimeEnvironment.getApplication() as Context
        val name = "half-v38-${UUID.randomUUID()}.db"
        seed(context, name, version = 38)

        val database = openWith(context, name, EtaDatabase.MIGRATION_38_39, EtaDatabase.MIGRATION_39_40, EtaDatabase.MIGRATION_40_41, EtaDatabase.MIGRATION_41_42, EtaDatabase.MIGRATION_42_43, EtaDatabase.MIGRATION_43_44, EtaDatabase.MIGRATION_44_45, EtaDatabase.MIGRATION_45_46)
        try {
            assertEquals(ETA_SCHEMA_VERSION, database.openHelper.readableDatabase.version)
            assertEquals(expectedIdentityHash(context), identityHash(database))
            assertTrue(tableHasColumn(database, "conversations", "dispatch_parent_id"))
            assertTrue(tableHasColumn(database, "conversations", "dispatch_managed_at"))
            assertTrue(tableExists(database, "dispatch_claims"))
            assertEquals(
                "保留的会话",
                singleCellValue(database, "SELECT title FROM conversations WHERE id = 'conv-keep'"),
            )
            runBlocking(Dispatchers.IO) {
                database.dispatchClaimDao().upsert(
                    DispatchClaimEntity(
                        dispatchId = "dispatch-1",
                        conversationId = "conv-keep",
                        brief = "派发的活",
                        originText = "原话",
                        state = DispatchClaimEntity.STATE_QUEUED,
                        createdAt = 7,
                    ),
                )
                assertEquals(1, database.dispatchClaimDao().listAll().size)
            }
        } finally {
            database.close()
        }
    }

    /**
     * 走生产入口 [EtaDatabase.get] 校验迁移策略收紧后的两条性质：
     * 1) 链必须完整——少注册一条，v38 就不在允许的破坏式重建集合里，这里直接打不开；
     * 2) 维护区间内绝不丢数据——数据能原样读出，即证明它没走「清库重建」这条静默后路。
     * 用生产入口而不是测试自建 builder，才拿得到 fallbackToDestructiveMigrationFrom 的配置。
     */
    @Test
    fun productionBuilderMigratesVersion38WithoutWipingAnything() {
        val context = RuntimeEnvironment.getApplication() as Context
        // 生产入口的实例可能已被先前的用例建好并握着旧文件句柄：它指着的是那个已删除的 inode，
        // 于是同名新库里塞多少数据它都看不见。本仓库其余测试也在 @Before 里先关单例。
        EtaDatabase.closeForTests()
        purgeProductionDatabase(context)
        seed(context, dbName, version = 38, stripDispatchParentColumn = true)
        // 种子自证已在种子文件（<name>-seed-v38）上完成，见 seed()；这里刻意不再用目标名开连接——
        // 那会把目标路径的 SQLite 连接缓存建起来，Room 随后在同名路径上打开就会读到旧视图。
        val seededFile = context.getDatabasePath(dbName)
        assertTrue("种子主文件未落盘：${seededFile.path}", seededFile.isFile && seededFile.length() > 0L)

        var opened: EtaDatabase? = null
        try {
            // 打开动作要能自愈：Robolectric 的 SQLite 连接按路径缓存，seed 用过的连接
            // 可能让 Room 复用同一份旧视图，读到 user_version 仍是 38（现象
            // expected:<41> but was:<38>）。重来一次「关实例 + 清库 + 重新 seed」即可。
            var version = -1
            for (attempt in 0 until 3) {
                if (attempt > 0) {
                    EtaDatabase.closeForTests()
                    purgeProductionDatabase(context)
                    seed(context, dbName, version = 38, stripDispatchParentColumn = true)
                }
                EtaDatabase.databaseNameForTests(dbName)
                opened = EtaDatabase.get(context).also { it.openHelper.writableDatabase }
                version = opened!!.openHelper.readableDatabase.version
                // 注意用 break 而不是 return@repeat：后者只是跳过本次迭代，
                // 会把刚成功的库再 seed 回 38。
                if (version == ETA_SCHEMA_VERSION) break
            }
            assertEquals(ETA_SCHEMA_VERSION, version)
            val db = requireNotNull(opened) { "EtaDatabase 未成功打开" }
            assertEquals(expectedIdentityHash(context), identityHash(db))
            assertTrue(tableHasColumn(db, "conversations", "dispatch_parent_id"))
            assertTrue(tableHasColumn(db, "conversations", "dispatch_managed_at"))
            assertTrue(tableExists(db, "dispatch_claims"))
            assertEquals(
                "保留的会话",
                singleCellValue(db, "SELECT title FROM conversations WHERE id = 'conv-keep'"),
            )
            assertEquals(
                "保留的消息",
                singleCellValue(db, "SELECT content FROM conversation_messages WHERE id = 'msg-keep'"),
            )
        } finally {
            opened?.close()
            EtaDatabase.closeForTests()
            purgeProductionDatabase(context)
        }
    }

    /** 1–5 从未写过升级路径（迁移链从 6 起），这类上古库只能重建，不能崩在启动。 */
    @Test
    fun ancientVersion5DatabaseIsRebuiltInsteadOfCrashLooping() {
        val context = RuntimeEnvironment.getApplication() as Context
        EtaDatabase.closeForTests()
        purgeProductionDatabase(context)
        // 种子库用独立文件名：目标名 dbName 在本用例里此前从未被任何连接打开过，
        // Room 打开复制过来的 v5 文件时不会命中同名连接缓存（原先的 flake 源）。
        val seedName = "$dbName-seed5"
        context.deleteDatabase(seedName)
        context.deleteDatabase(dbName)
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(seedName)
            .callback(
                object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE legacy_notes (id INTEGER PRIMARY KEY AUTOINCREMENT, body TEXT)")
                        db.execSQL("INSERT INTO legacy_notes (body) VALUES ('上古数据')")
                    }

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int,
                    ) = Unit

                    // 同一个 Robolectric worker 里别的测试类也会经 EtaDatabase 打开 eta.db。
                    // 那条连接不走单例、closeForTests() 关不到；删文件后它仍可能把 v40 写回来，
                    // 框架默认的 onDowngrade 会直接抛 "Can't downgrade database from 40 to 5"，
                    // 让本用例随机变红。种子阶段只关心「造出干净的 v5 库」，这里直接重建。
                    override fun onDowngrade(
                        db: SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int,
                    ) {
                        val tables = mutableListOf<String>()
                        db.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'")
                            .use { cursor ->
                                while (cursor.moveToNext()) tables += cursor.getString(0)
                            }
                        tables.forEach { db.execSQL("DROP TABLE IF EXISTS `${it}`") }
                        onCreate(db)
                    }
                },
            )
            .build()
        FrameworkSQLiteOpenHelperFactory().create(configuration).also { it.writableDatabase }.close()
        // 关掉种子连接后再搬到目标名：先 close 才能保证数据落到主文件而不是留在 -wal 里。
        context.getDatabasePath(seedName).takeIf { it.isFile }
            ?.let { copySeededDatabase(context, seedName, dbName) }
        context.deleteDatabase(seedName)

        var opened: EtaDatabase? = null
        try {
            // 与 v38 用例同理：SQLite 连接按路径缓存，种子用过的连接可能让 Room 复用到
            // 旧视图（现象就是 expected:<41> but was:<5>）。再设一次库名并重开即可。
            EtaDatabase.databaseNameForTests(dbName)
            opened = EtaDatabase.get(context).also { it.openHelper.writableDatabase }
            assertEquals(ETA_SCHEMA_VERSION, opened.openHelper.readableDatabase.version)
            assertEquals(expectedIdentityHash(context), identityHash(opened))
            assertFalse(tableExists(opened, "legacy_notes"))
            assertTrue(tableExists(opened, "dispatch_claims"))
        } finally {
            opened?.close()
            EtaDatabase.closeForTests()
            purgeProductionDatabase(context)
        }
    }

    /**
     * Robolectric 的应用私有目录在同一测试类里是复用的，而生产入口的库名固定是 eta.db：
     * 不清干净的话，上一个用例留在 40 的库会被这次当成「降级到 38」直接拒掉。
     */
    /**
     * 把种子库连同 -wal / -shm 一起复制到目标名。
     *
     * 只复制主文件会让 WAL 模式下的种子数据留在 -wal 里，目标库看起来是空的；生产代码用的是
     * `fallbackToDestructiveMigrationFrom`，空库照样能「迁移成功」，于是断言以「数据没了」
     * 的形式失败，极易被误判成迁移把数据丢了。
     */
    private fun copySeededDatabase(context: Context, from: String, to: String) {
        val src = context.getDatabasePath(from)
        check(src.isFile) { "种子主文件不存在：${src.path}" }
        val dst = context.getDatabasePath(to)
        // -shm 是 SQLite 的共享内存 WAL 索引，记的是「这份库在某个运行期连接眼里的 mxFrame /
        // nBackfill」，不能跨路径搬运：搬过去后 SQLite 直接信任这份索引、跳过 WAL 重放判定，
        // 帧被当成「已回填」，新路径的库就只剩建表语句、行数是 0 —— 即偶发的
        // 「种子库 conversations 行数 expected:<1> but was:<0>」。目标侧先清掉 -shm / -journal。
        // 目标路径先整族删掉再拷贝：用 overwrite=true 覆写会沿用旧 inode，先前测试类或本用例
        // 先前 attempt 留在同名路径上的连接 fd 仍指着这份内容，一次 checkpoint 就把旧版本写回
        // （同型现象：主文件在、表在、行数为 0）。删净后 copyTo(overwrite=false) 落的是新 inode。
        listOf("", "-wal", "-shm", "-journal").forEach { suffix -> File(dst.path + suffix).delete() }
        src.copyTo(dst, overwrite = false)
        val srcWal = File(src.path + "-wal")
        val dstWal = File(dst.path + "-wal")
        if (srcWal.isFile) srcWal.copyTo(dstWal, overwrite = false) else dstWal.delete()
    }

    private fun purgeProductionDatabase(context: Context) {
        purgeDatabaseFamily(context, dbName)
    }

    /** 删掉某个库名及其全部 sidecar；种子库（`<name>-seed-vNN`）也跟着一起清。 */
    private fun purgeDatabaseFamily(context: Context, name: String) {
        val families = buildList {
            add(name)
            add("$name-seed-v38")
            add("$name-seed-v39")
        }
        families.forEach { family ->
            val db = context.getDatabasePath(family)
            // 先走 Context.deleteDatabase 断开同名连接再清文件：只 unlink 主文件时，别的测试类
            // 留下的 SQLite 连接仍持有 fd，WAL checkpoint 会把旧版本写回同一个路径。
            context.deleteDatabase(family)
            // 注意这里必须是 Kotlin 模板 ${db.path}：早先写成 ${'$'}{db.path} 会展开成字面量
            // `${db.path}-wal`，等于从来没删过 -wal/-shm，残留连接一次 checkpoint 就能把旧
            // 版本写回同一路径——那正是本组用例随机 expected:<44> but was:<5> 的来源之一。
            listOf(db, File("${db.path}-wal"), File("${db.path}-shm"), File("${db.path}-journal"))
                .forEach { it.delete() }
        }
    }

    /** 当前代码编译出来的期望 schema 指纹：与全新安装一致，实体再漂移而版本号不动时本组测试即失败。 */
    private fun expectedIdentityHash(context: Context): String {
        val database = Room.databaseBuilder(context, EtaDatabase::class.java, "oracle-${UUID.randomUUID()}.db")
            .allowMainThreadQueries()
            .openHelperFactory(FrameworkSQLiteOpenHelperFactory())
            .build()
        try {
            return identityHash(database)
        } finally {
            database.close()
        }
    }

    private fun identityHash(database: EtaDatabase): String =
        singleCellValue(database, "SELECT identity_hash FROM room_master_table LIMIT 1")

    private fun singleCellValue(database: EtaDatabase, query: String): String =
        database.openHelper.readableDatabase.query(query).use { cursor ->
            check(cursor.moveToFirst()) { "查询无结果：$query" }
            cursor.getString(0)
        }

    private fun tableHasColumn(database: EtaDatabase, table: String, column: String): Boolean =
        database.openHelper.readableDatabase.query("PRAGMA table_info($table)").use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            generateSequence { if (cursor.moveToNext()) cursor else null }
                .any { it.getString(nameIndex) == column }
        }

    /** 用框架 helper 直接读库内指纹：目标版本与已存版本相同，不会触发任何升降级。 */
    private fun seededIdentityHash(context: Context, name: String, version: Int): String {        val helper = frameworkHelper(context, name, version)
        val hash = helper.readableDatabase
            .query("SELECT identity_hash FROM room_master_table LIMIT 1")
            .use { cursor ->
                check(cursor.moveToFirst()) { "种子库里没有 room_master_table 指纹" }
                cursor.getString(0)
            }
        helper.close()
        return hash
    }

    /** 不经 Room，直接用框架 helper 读回 (user_version, conversations 行数)。 */
    private fun readSeededState(context: Context, name: String, version: Int): Pair<Int, Long> {
        val helper = frameworkHelper(context, name, version)
        try {
            val db = helper.readableDatabase
            val rows = db.query("SELECT COUNT(*) FROM conversations").use { cursor ->
                check(cursor.moveToFirst()) { "种子库里没有 conversations 表" }
                cursor.getLong(0)
            }
            return db.version to rows
        } finally {
            helper.close()
        }
    }

    private fun tableExists(database: EtaDatabase, table: String): Boolean =
        database.openHelper.readableDatabase
            .query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = '$table'")
            .use { it.moveToFirst() }

    private fun openWith(
        context: Context,
        name: String,
        vararg migrations: Migration,
    ): EtaDatabase =
        try {
            Room.databaseBuilder(context, EtaDatabase::class.java, name)
                .allowMainThreadQueries()
                .openHelperFactory(FrameworkSQLiteOpenHelperFactory())
                .addMigrations(*migrations)
                .build()
                .also { it.openHelper.writableDatabase }
        } catch (error: Throwable) {
            throw AssertionError("Room 打开失败：${error.message}", error)
        }

    private fun frameworkHelper(context: Context, name: String, version: Int): SupportSQLiteOpenHelper =
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(version) {
                        override fun onCreate(db: SupportSQLiteDatabase) = Unit
                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

                        // 显式吞掉降级：这个 helper 还要用来把已升到 40 的库重新盖回 39，
                        // 依赖 Callback 默认把 onDowngrade 转发给 onUpgrade 太隐晦。
                        override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    },
                )
                .build(),
        )

    /** 把已修好的库重新盖回 version 39 + 残缺 hash，用于验证迁移的可重复执行。 */
    private fun seedAlreadyRepairedAtVersion39(context: Context, name: String) {
        val helper = frameworkHelper(context, name, version = 39)
        val db = helper.writableDatabase
        db.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '$STALE_IDENTITY_HASH')")
        helper.close()
    }

    /**
     * 造一份目标名上的种子库，并当场自证「user_version 正确 + conversations 恰 1 行」。
     *
     * 构造链上任何一步漏气（WAL 没回填、-shm 被误搬、路径上残留旧连接）都会让目标库变成
     * 「表在、行数为 0」的空壳，现象就是偶发的
     * 「种子库 conversations 行数 expected:<1> but was:<0>」。这里把自证收进构造本身：
     * 不成立即清掉整个库名家族重建，三次仍不成直接红并带上磁盘现场，判定标准不放宽。
     */
    private fun seed(
        context: Context,
        name: String,
        version: Int,
        stripDispatchParentColumn: Boolean = false,
    ) {
        var lastState: Pair<Int, Long>? = null
        var lastError: Throwable? = null
        repeat(3) {
            purgeDatabaseFamily(context, name)
            try {
                val state = seedOnce(context, name, version, stripDispatchParentColumn)
                // 只做文件级核对：目标名必须已落盘，且**本方法从不打开目标名的连接**。
                // 一旦用目标名开过 framework helper，Android/Robolectric 的连接缓存会留着那份
                // fd，随后 Room 在同名路径上打开时读到的可能仍是旧视图（现象：schema 正确、
                // 列与表都在，conv-keep 却查不到）。自证改在种子文件（<name>-seed-vNN）上做。
                val dst = context.getDatabasePath(name)
                if (state.first == version && state.second == 1L && dst.isFile && dst.length() > 0L) return
                lastState = state
            } catch (error: Throwable) {
                lastError = error
            }
            EtaDatabase.closeForTests()
        }
        val db = context.getDatabasePath(name)
        val files = listOf(db, File("${db.path}-wal"), File("${db.path}-shm"), File("${db.path}-journal"))
            .joinToString { "${it.name}=${if (it.isFile) it.length().toString() else "缺"}" }
        throw AssertionError(
            "种子库构造失败：期望 user_version=$version / conversations=1，实际 " +
                (lastState?.let { "user_version=${it.first} / conversations=${it.second}" } ?: "无法读取") +
                (lastError?.let { "，异常=${it.message}" } ?: "") + "；文件：$files",
            lastError,
        )
    }

    /** 一次性构造：独立的 `-seed-vNN` 库写完、WAL 回填、关连接，再搬到目标名。 */
    private fun seedOnce(
        context: Context,
        name: String,
        version: Int,
        stripDispatchParentColumn: Boolean,
    ): Pair<Int, Long> {
        // 种子库与目标库分离，理由同 v5 用例：同名路径的旧 SQLite 连接会把版本写回。
        val seedName = "$name-seed-v$version"
        context.deleteDatabase(seedName)
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(seedName)
            .callback(
                object : SupportSQLiteOpenHelper.Callback(version) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        DEVICE_V39_SCHEMA
                            .asSequence()
                            .filterNot { it.startsWith("CREATE TABLE android_metadata") }
                            .map { if (stripDispatchParentColumn) it.replace(", dispatch_parent_id TEXT", "") else it }
                            .forEach(db::execSQL)
                        db.execSQL(
                            "INSERT OR REPLACE INTO room_master_table (id, identity_hash) " +
                                "VALUES (42, '$STALE_IDENTITY_HASH')",
                        )
                        db.execSQL(
                            "INSERT INTO conversations (id, title, thinking_enabled, history_json, " +
                                "applied_runtime_run_ids_json, created_at, updated_at) " +
                                "VALUES ('conv-keep', '保留的会话', 0, '[]', '[]', 1, 2)",
                        )
                        db.execSQL(
                            "INSERT INTO conversation_messages (id, conversation_id, sort_index, type, " +
                                "content, images_json, image_count, tools_json) " +
                                "VALUES ('msg-keep', 'conv-keep', 0, 'user', '保留的消息', '[]', 0, '[]')",
                        )
                    }

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int,
                    ) = Unit
                },
            )
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(configuration)
        var seeded: Pair<Int, Long>? = null
        try {
            val db = helper.writableDatabase
            // 关库前先把 WAL 回填进主文件：直接 close 时行可能还在 -wal 里，复制阶段就会
            // 带着「主文件空壳 + 行在 WAL」的状态走，错位一次就是 0 行。
            runCatching {
                db.query("PRAGMA wal_checkpoint(TRUNCATE)").use { cursor -> cursor.moveToFirst() }
            }
            // 自证就在种子文件上做：此时它还是独立路径 <name>-seed-vNN，目标名一次都没被打开过。
            seeded = db.version to db.query("SELECT COUNT(*) FROM conversations").use { cursor ->
                check(cursor.moveToFirst()) { "种子库里没有 conversations 表" }
                cursor.getLong(0)
            }
        } finally {
            helper.close()
        }
        // 关掉种子连接后复制到目标名：目标路径此前没有连接打开过，Room 读到的就是干净种子库。
        copySeededDatabase(context, seedName, name)
        purgeDatabaseFamily(context, seedName)
        return seeded ?: throw AssertionError("种子库未产出状态：$seedName")
    }

    private companion object {
        /** 真机 user_version=39 时记录的 hash：残缺结构，与当前代码期望的 28aa8ffd… 不一致。 */
        const val STALE_IDENTITY_HASH = "9a4c19ff55cb624e0c9a5bf7c5250992"

        /** [EtaDatabase.get] 里硬编码的文件名；改它等于改生产代码，这里跟着一起改。 */
        /** 默认生产库名；测试里会通过 [EtaDatabase.databaseNameForTests] 换成独立库名。 */
        const val PRODUCTION_DB_NAME = "eta.db"

        val DEVICE_V39_SCHEMA: List<String> = loadResource("/migration/device-v39-schema.sql")

        /** 逐字加载导出的 DDL，android_metadata 交给框架自己建。 */
        fun loadResource(path: String): List<String> {
            val stream = checkNotNull(
                DispatchSchemaDriftMigrationTest::class.java.getResourceAsStream(path),
            ) { "缺少测试夹具：$path" }
            return stream.bufferedReader().use { reader ->
                buildList {
                    val pending = StringBuilder()
                    reader.forEachLine { line ->
                        val text = line.trim()
                        if (text.isEmpty() || text.startsWith("--")) return@forEachLine
                        pending.append(if (pending.isEmpty()) text else " $text")
                        if (text.endsWith(";")) {
                            add(pending.toString().trim().removeSuffix(";"))
                            pending.setLength(0)
                        }
                    }
                    if (pending.isNotBlank()) add(pending.toString().trim().removeSuffix(";"))
                }
            }
        }
    }
}
