pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        // Maven Central 会对 CI 出口 IP 限流（HTTP 429，repo.maven.apache.org 与 repo1 都会），
        // 高峰期直接拒下载，表现成配置/打包阶段随机 BUILD FAILED。Google 托管了 Central 的完整
        // 镜像：先镜像、后官方源，别把外部限流当成代码问题。
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        gradlePluginPortal()
    }
}
// foojay-resolver-convention 曾用于让 Gradle 在缺 JDK 时自动下载工具链。
// CI 用 actions/setup-java 预装 JDK 25（见 .github/actions/setup-build），
// 本地开发也要求自带 JDK，因此它并非必需；而它每次构建都要从 Plugin Portal
// 解析，Portal 抖动会直接让构建在配置阶段失败（实测连续两次 24s BUILD FAILED）。
// 需要自动下载工具链时再启用。
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // 同上：compose-group-mapping 这类构建期依赖也会被 Central 的 429 拒掉。
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
    }
}

rootProject.name = "Eta"
include(":app")
include(":baselineprofile")
