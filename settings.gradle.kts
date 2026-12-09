pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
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
        mavenCentral()
    }
}

rootProject.name = "Eta"
include(":app")
include(":baselineprofile")
