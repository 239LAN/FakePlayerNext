plugins {
    `java-library`
}

// Folia / Lophine 平台层。
//
// 编译依赖用 paper-api 1.20.1 (class 61) 而不是 26.3 的 dev bundle, 理由与 Paper 版一致:
// 平台层要跟着整个 jar 在更低版本的 JVM 上加载, 版本专属的 NMS 调用全部下沉到 fp-nms-* 变体。
//
// Folia 的调度 API (RegionScheduler / GlobalRegionScheduler / AsyncScheduler / EntityScheduler /
// Bukkit.isOwnedByCurrentRegion) 在 1.20.1 的 paper-api 里就已经齐全, 而且 26.3 的签名与它逐字一致
// (本轮用 javap 对过 1.20.1 与 26.3 两份 jar), 所以一份 release 17 的平台层可以直接吃到 26.x。
dependencies {
    compileOnly(project(":fp-common"))
    compileOnly(project(":fp-bukkit-ui"))
    compileOnly("io.papermc.paper:paper-api:1.20.1-R0.1-SNAPSHOT")
    compileOnly("org.jetbrains:annotations:26.1.0")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

tasks.processResources {
    val v = project.version.toString()
    inputs.property("version", v)
    filesMatching("plugin.yml") { expand("version" to v) }
}

// 发行包: 公共层 + NMS 变体并进同一个 jar, 运行期由 /fakeplayer/variants.txt 按服务端版本择一加载。
//
// Folia 运行期是 Mojang 映射 (与 Paper 主线一致), 26.x 变体不需要 reobf, 直接摊平即可;
// 也没有 Paper 那个 PluginRemapper, 所以不用像 Paper 包那样把 Java 25 的变体藏进内嵌 jar。
tasks.jar {
    // 界面层(设置菜单/拾取拦截)同样并进发行包: 插件运行时没有额外依赖。
    from(project(":fp-bukkit-ui").tasks.named<Jar>("jar").map { zipTree(it.archiveFile) })
    // 插件名与产物名统一成 FakePlayerNext
    archiveBaseName.set("FakePlayerNext-folia")
    listOf("fp-common", "fp-nms-mojmap").forEach { name ->
        from(project(":$name").tasks.named<Jar>("jar").map { zipTree(it.archiveFile) })
    }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

// 合并包 (:fp-platform-bukkit) 只取本模块的 class 输出: plugin.yml / config.yml / variants.txt
// 三个平台各不相同, 由合并模块统一提供一份, 所以这里另开一个不含资源的瘦 jar。
// 原来的 jar 任务保持不变, 单平台发行包照样能单独出。
val thinJar = tasks.register<Jar>("thinJar") {
    archiveClassifier.set("thin")
    from(sourceSets["main"].output.classesDirs)
    includeEmptyDirs = false
}
