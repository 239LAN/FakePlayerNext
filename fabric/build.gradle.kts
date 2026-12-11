plugins {
    `java-library`
    id("fabric-loom") version "1.13.6"
}

// Fabric 平台层。
//
// 与 Bukkit 三平台的差别不是「换了个 API」, 而是没有 Bukkit 那一层:
// 命令走 Brigadier, 玩家实体直接是原版 ServerPlayer, 生命周期靠一个 Mixin 钩在 MinecraftServer 上。
// 映射用官方 Mojang 名, 这样桥接层与 Paper 各变体是同一套类名/方法名, 抄过来就能编译。
dependencies {
    implementation(project(":fp-common"))
    minecraft("com.mojang:minecraft:1.21.1")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:0.20.1")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
}

loom {
    // 运行期是 intermediary 名, 所以 Mixin 的目标方法必须经过 refmap 重映射, 否则服务器一启动就找不到目标。
    mixin { defaultRefmapName.set("fakeplayer-fabric-refmap.json") }
    runs {
        named("server") { server() }
    }
}

base { archivesName.set("FakePlayerNext-fabric") }

tasks.jar {
    // 公共层也并进这个 jar: 模组是自包含的, 不该要求服主再装一个依赖。
    from(project(":fp-common").tasks.named<Jar>("jar").map { zipTree(it.archiveFile) })
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.processResources {
    val v = project.version.toString()
    inputs.property("version", v)
    filesMatching("fabric.mod.json") { expand("version" to v) }
}
