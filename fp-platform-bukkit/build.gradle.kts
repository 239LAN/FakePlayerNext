plugins {
    `java-library`
}

// 合并包: 一个 jar 同时支持 Paper / Spigot / Folia。
//
// 这个模块自己几乎不含业务代码 —— 三套接线本来就分别写在 fp-platform-paper / -spigot / -folia 里,
// 这里只做两件事:
//   1) 启动时判定运行期平台, 用字符串反射挑出一套接线 (绝不能静态引用, 否则在别的平台上解析阶段就炸);
//   2) 把三套接线 + 公共层 + 界面层 + 全部 NMS 变体拼进同一个 jar。
//
// 编译依赖仍取 paper-api 1.20.1 (class 61): 入口自身要能在 Java 17 的 1.18.2 服上加载。
dependencies {
    compileOnly(project(":fp-common"))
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

tasks.jar {
    archiveBaseName.set("FakePlayerNext")

    // 公共层与界面层: 三个平台共用同一份, 只打一次。
    from(project(":fp-bukkit-ui").tasks.named<Jar>("jar").map { zipTree(it.archiveFile) })
    from(project(":fp-common").tasks.named<Jar>("jar").map { zipTree(it.archiveFile) })

    // 三套平台接线: 取各模块的 thinJar (只有 class, 没有各自的 plugin.yml / variants.txt)。
    listOf("fp-platform-paper", "fp-platform-spigot", "fp-platform-folia").forEach { name ->
        from(project(":$name").tasks.named<Jar>("thinJar").map { zipTree(it.archiveFile) })
    }

    // 纸端变体。
    // 1.21.11 与 26.x 运行期已是 Mojang 映射, 直接摊平 / 内嵌; 1.18.2~1.21.1 三代要 reobf 后的 Spigot 映射产物。
    from(project(":fp-nms-mc12111").tasks.named<Jar>("jar").map { zipTree(it.archiveFile) })
    listOf("fp-nms-mc1211", "fp-nms-mc1201", "fp-nms-mc1182").forEach { name ->
        val reobf = project(":$name").tasks.named("reobfJar")
        from(
            reobf.map { task ->
                zipTree(task.outputs.files.files.single { it.name.endsWith(".jar") })
            }
        )
    }

    // Spigot 端变体: 1.21.1 / 1.21.11 两档 reobf 成 Spigot 映射。
    listOf("fp-nms-spigot1211", "fp-nms-spigot12111").forEach { name ->
        val reobf = project(":$name").tasks.named("reobfJar")
        from(
            reobf.map { task ->
                zipTree(task.outputs.files.files.single { it.name.endsWith(".jar") })
            }
        )
    }

    // 26.x 两档都是 Java 25 字节码, 都不能摊在 jar 根上:
    // 一旦摊平, Paper 1.20.5~1.21.x 启动时的 PluginRemapper 会用旧版 ASM 扫整包, 整个插件被判 remap 失败。
    // 两档各打成一个内嵌 jar, 由 VariantLoader 在命中 26.x 时用自己的类加载器取。
    from(project(":fp-nms-mojmap").tasks.named<Jar>("jar").map { it.archiveFile }) {
        into("fakeplayer/embedded")
        rename { "mc263.jar" }
    }
    from(project(":fp-nms-spigot").tasks.named<Jar>("jar").map { it.archiveFile }) {
        into("fakeplayer/embedded")
        rename { "mc263-spigot.jar" }
    }

    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}
