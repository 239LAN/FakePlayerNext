plugins { `java-library` }

// Spigot 平台层。
//
// 编译依赖用 1.21.1 的 spigot-api: 一份平台层要同时跑 1.21.1 / 1.21.11 / 26.x,
// 只能用三者里最老的那套 API, 误用新 API 会在编译期报错, 而不是让 1.21.1 服主撞上 NoSuchMethodError。
// 版本专属的 NMS 调用全部下沉到各 fp-nms-spigot* 变体。
// API jar 取自 1.21.1 服务端包内自带的 spigot-api, 路径可用 -Pspigot1211Libs 覆盖。
val spigot1211: String = (findProperty("spigot1211Libs") as String?) ?: "/opt/fp/spigot/1211/libs"

dependencies {
    compileOnly(project(":fp-common"))
    compileOnly(project(":fp-bukkit-ui"))
    compileOnly(fileTree(spigot1211) { include("spigot-api-*.jar", "*.jar") })
    compileOnly("org.jetbrains:annotations:26.1.0")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
    options.encoding = "UTF-8"
}

tasks.processResources {
    val v = project.version.toString()
    inputs.property("version", v)
    filesMatching("plugin.yml") { expand("version" to v) }
}

// 发行包: 公共层 + 三档 Spigot NMS 变体并进同一个 jar,
// 运行期由 /fakeplayer/variants.txt 按服务端版本择一加载, 只依赖服务端本身。
tasks.jar {
    // 界面层(设置菜单/拾取拦截)同样并进发行包: 插件运行时没有额外依赖。
    from(project(":fp-bukkit-ui").tasks.named<Jar>("jar").map { zipTree(it.archiveFile) })
    // 插件名与产物名统一成 FakePlayerNext
    archiveBaseName.set("FakePlayerNext-spigot")
    from(project(":fp-common").tasks.named<Jar>("jar").map { zipTree(it.archiveFile) })
    // 1.21.1 / 1.21.11 要的是 reobfJar 的产物 (Spigot 映射), 普通 jar 里那份是 Mojang 映射,
    // 在真 Spigot 上会 NoClassDefFoundError。
    listOf("fp-nms-spigot1211", "fp-nms-spigot12111").forEach { name ->
        val reobf = project(":$name").tasks.named("reobfJar")
        from(
            reobf.map { task ->
                zipTree(task.outputs.files.files.single { it.name.endsWith(".jar") })
            }
        )
    }
    // 26.x 变体直接摊平: Spigot 没有 Paper 那个 PluginRemapper, 不存在「Java 25 字节码被旧 ASM 扫崩」
    // 的问题, 没必要多套一层内嵌 jar。少一层加载机制, 少一处只有真服才暴露的坑。
    from(project(":fp-nms-spigot").tasks.named<Jar>("jar").map { zipTree(it.archiveFile) })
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
