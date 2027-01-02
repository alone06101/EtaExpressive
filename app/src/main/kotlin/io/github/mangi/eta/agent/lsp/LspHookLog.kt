package io.github.mangi.eta.agent.lsp

import org.json.JSONArray
import org.json.JSONObject

/**
 * LSPosed 模块日志里本模块（io.github.mangi.eta）事件的纯解析层（无 Android 依赖，可单测）。
 *
 * 行样例（2026-12-30 实测，/data/adb/lspd/log/modules_*.log）：
 *
 *   [ 2026-12-30T23:14:21.377  0: 3654: 12481 I/LSPosedLogDaemon ] (io.github.hyperisland)[io.github.mangi.eta,Eta,4f62-...,0,1]
 *     [Script] JS 脚本已装 hook：t4.e（1 个重载）
 *   ... (io.github.hyperisland)[io.github.mangi.eta,Eta,...] [Dynamic] Hook 安装完成: installed=2, missing=0, failed=0, skipped=0
 *   ... (io.github.hyperisland)[io.github.mangi.eta,Eta,...] [Dynamic] 命中 hv3.i -> remap_arg（第 100 次）
 */
object LspHookLog {
    private val PKG = Regex("""\(([A-Za-z0-9_.]+)\)\[io\.github\.mangi\.eta""")
    private val HIT = Regex("""命中 (\S+) -> (\S+?)（第 (\d+) 次）""")
    private val INSTALL = Regex("""Hook 安装完成: installed=(\d+), missing=(\d+)""")
    private val SCRIPT = Regex("""JS 脚本已装 hook：(\S+?)（""")
    /** `lookup <类名>: methods=N fields=M filter=...` */
    private val LOOKUP_HEAD = Regex("""lookup (\S+): methods=(\d+) fields=(\d+)(?: filter=(.*))?$""")
    /** `... ] [Dynamic]   m e(android.content.Context) -> long` */
    private val LOOKUP_METHOD = Regex("""\[Dynamic\]\s+m (\S+\(.*?\)) -> (.+)$""")
    /** `... ] [Dynamic]   f hv3 e` */
    private val LOOKUP_FIELD = Regex("""\[Dynamic\]\s+f (\S+) (\S+)$""")

    fun parse(text: String, maxEntries: Int = 40): JSONObject {
        val hits = LinkedHashMap<String, Int>()
        val installs = LinkedHashMap<String, Pair<Int, Int>>()
        val scripts = LinkedHashMap<String, String>()
        // 一次 lookup 会连续输出 1 行头 + N 行成员，用 currentLookup 把成员挂到当前类上。
        val lookups = LinkedHashMap<String, LookupBucket>()
        var currentLookup: LookupBucket? = null
        var lines = 0
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            lines++
            val pkg = PKG.find(line)?.groupValues?.getOrNull(1) ?: continue
            if (currentLookup != null && currentLookup?.packageName != pkg) currentLookup = null
            HIT.find(line)?.let { match ->
                val key = "$pkg|${match.groupValues[1]}|${match.groupValues[2]}"
                val count = match.groupValues[3].toIntOrNull() ?: 0
                hits[key] = maxOf(hits[key] ?: 0, count)
            }
            INSTALL.find(line)?.let { match ->
                installs[pkg] = (match.groupValues[1].toIntOrNull() ?: 0) to
                    (match.groupValues[2].toIntOrNull() ?: 0)
            }
            SCRIPT.find(line)?.let { match -> scripts[pkg] = match.groupValues[1] }
            LOOKUP_HEAD.find(line)?.let { match ->
                val className = match.groupValues[1]
                val key = "$pkg|$className"
                val bucket = lookups.getOrPut(key) {
                    LookupBucket(pkg, className, match.groupValues[4].trim())
                }
                currentLookup = bucket
            }
            LOOKUP_METHOD.find(line)?.let { match ->
                currentLookup?.methods?.add("${match.groupValues[1]} -> ${match.groupValues[2]}")
            }
            LOOKUP_FIELD.find(line)?.let { match ->
                currentLookup?.fields?.add("${match.groupValues[1]} ${match.groupValues[2]}")
            }
        }
        val hitArray = JSONArray()
        hits.entries.take(maxEntries).forEach { (key, count) ->
            val parts = key.split("|")
            hitArray.put(
                JSONObject()
                    .put("package", parts[0])
                    .put("rule", parts[1])
                    .put("action", parts[2])
                    .put("maxCount", count),
            )
        }
        val installArray = JSONArray()
        installs.entries.take(maxEntries).forEach { (pkg, pair) ->
            installArray.put(
                JSONObject()
                    .put("package", pkg)
                    .put("installed", pair.first)
                    .put("missing", pair.second),
            )
        }
        val scriptArray = JSONArray()
        scripts.entries.take(maxEntries).forEach { (pkg, hook) ->
            scriptArray.put(JSONObject().put("package", pkg).put("hook", hook))
        }
        val lookupArray = JSONArray()
        lookups.values.take(maxEntries).forEach { bucket ->
            val methods = JSONArray()
            bucket.methods.forEach { methods.put(it) }
            val fields = JSONArray()
            bucket.fields.forEach { fields.put(it) }
            lookupArray.put(
                JSONObject()
                    .put("package", bucket.packageName)
                    .put("class", bucket.className)
                    .put("filter", bucket.filter)
                    .put("methods", methods)
                    .put("fields", fields),
            )
        }
        return JSONObject()
            .put("lines", lines)
            .put("hits", hitArray)
            .put("installs", installArray)
            .put("scripts", scriptArray)
            .put("lookups", lookupArray)
    }

    private class LookupBucket(
        val packageName: String,
        val className: String,
        val filter: String,
    ) {
        val methods = mutableListOf<String>()
        val fields = mutableListOf<String>()
    }
}
