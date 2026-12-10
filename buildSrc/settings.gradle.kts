// Maven Central 会给 CI 出口 IP 回 429（asm、compose-group-mapping 都撞过）。
// buildSrc 是独立构建，不继承主 settings.gradle.kts 的镜像；而 Gradle 9 默认
// PREFER_SETTINGS_REPOSITORIES，仓库只能声明在这里，写在 build.gradle.kts 会被判违规。
dependencyResolutionManagement {
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
    }
}
