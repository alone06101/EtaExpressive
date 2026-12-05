package io.github.mangi.eta.agent.model

import org.json.JSONArray
import org.json.JSONObject

/** adb 工具声明；归入扩展组（默认关闭），需要 Linux 环境里装好 adb 客户端。 */
internal object AgentAdbToolCatalog {
    const val NAME = "adb"

    fun appendTo(tools: JSONArray) {
        tools.put(
            AgentToolSchema.function(
                name = NAME,
                description = "Run adb from the Linux environment: list devices, connect to a device over TCP " +
                    "(host:port), run a shell command on it, install an APK, or dump logcat. " +
                    "Requires the Linux environment plus the adb client tool profile. " +
                    "Only operate devices you are allowed to debug.",
                parameters = JSONObject()
                    .put("type", "object")
                    .put(
                        "properties",
                        JSONObject()
                            .put(
                                "action",
                                JSONObject().put("type", "string")
                                    .put("enum", JSONArray(listOf("devices", "connect", "disconnect", "shell", "install", "logcat")))
                                    .put("description", "What to do."),
                            )
                            .put(
                                "host",
                                JSONObject().put("type", "string").put("maxLength", 64)
                                    .put("description", "For connect: host:port, e.g. 192.168.1.20:5555."),
                            )
                            .put(
                                "device",
                                JSONObject().put("type", "string").put("maxLength", 64)
                                    .put("description", "Optional adb serial from devices; omit when only one device."),
                            )
                            .put(
                                "command",
                                JSONObject().put("type", "string").put("maxLength", 2_000)
                                    .put("description", "For shell: the command to run on the target device."),
                            )
                            .put(
                                "apk_path",
                                JSONObject().put("type", "string").put("maxLength", 512)
                                    .put("description", "For install: absolute APK path inside the Linux environment."),
                            )
                            .put(
                                "lines",
                                JSONObject().put("type", "integer").put("minimum", 20).put("maximum", 500)
                                    .put("description", "For logcat: how many tail lines, default 200."),
                            ),
                    )
                    .put("required", JSONArray(listOf("action"))),
            ),
        )
    }
}
