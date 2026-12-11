plugins {
    `java-library`
}

// Paper 平台层。
//
// 编译依赖刻意用 paper-api 1.20.1 而不是 26.3 的 dev bundle: 平台层要跟整个 jar 一起在 Java 17 上加载,
// 不能用 class 69 的库编译(那样 1.18.2 服主的 Java 17 直接 UnsupportedClassVersionError)。
// 1.20.1 的 API 是 class 61, 打出来的平台层也是 class 61, 1.18.2 ~ 26.3 全程可加载。
// 版本专属的 NMS 调用全部下沉到各 fp-nms-* 变体, 平台层只碰 org.bukkit 这一层。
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

// 发行包: 公共层 + 五个版本的 NMS 变体全部并进同一个 jar,
// 运行期由 /fakeplayer/variants.txt 按服务端版本择一加载, 只有插件本身, 没有外部依赖。
//
// 注意取的是各模块 jar 任务的产物, 不是 sourceSets 的 class 目录:
// 1.18.2 / 1.20.1 / 1.21.1 三档要的是 reobf 之后(Spigot 映射)的字节码,
// class 目录里那份是 Mojang 映射, 在那些服务端上会 NoClassDefFoundError。
tasks.jar {
    // 界面层(设置菜单/拾取拦截)同样并进发行包: 插件运行时没有额外依赖。
    from(project(":fp-bukkit-ui").tasks.named<Jar>("jar").map { zipTree(it.archiveFile) })
    // 插件名与产物名统一成 FakePlayerNext
    archiveBaseName.set("FakePlayerNext-paper")
    // 公共层与 1.21.11 变体(Java 21 字节码)直接摊平进 jar
    listOf("fp-common", "fp-nms-mc12111").forEach { name ->
        from(project(":$name").tasks.named<Jar>("jar").map { zipTree(it.archiveFile) })
    }
    // 26.x 变体是 Java 25 字节码, 不能摊在 jar 根上: Paper 1.20.5~1.21.x 启动时的
    // PluginRemapper 会用旧版 ASM 扫整包, 读到它就把整个插件判成 remap 失败。
    // 打成内嵌 jar, 由 VariantLoader 在命中 26.x 时用自己的类加载器取。
    from(project(":fp-nms-mojmap").tasks.named<Jar>("jar").map { it.archiveFile }) {
        into("fakeplayer/embedded")
        rename { "mc263.jar" }
    }
    // 这三档要的是 reobfJar 的产物(Spigot 映射), 普通 jar 里那份是 Mojang 映射, 不能发
    listOf("fp-nms-mc1211", "fp-nms-mc1201", "fp-nms-mc1182").forEach { name ->
        val reobf = project(":$name").tasks.named("reobfJar")
        from(
            reobf.map { task ->
                zipTree(task.outputs.files.files.single { it.name.endsWith(".jar") })
            }
        )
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
