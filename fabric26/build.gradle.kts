plugins {
    `java-library`
    id("fabric-loom") version "1.20.1"
}

// Fabric 平台层: 26.3。
//
// 26.x 起官方 jar 不再混淆, 没有 mojang mappings, 也没有 yarn, intermediary 是 0.0.0 的空映射,
// 所以这里直接喂 intermediary:0.0.0 当 identity 映射 —— 编译期与运行期都是同一套官方类名
// (net.minecraft.resources.Identifier 等), Mixin 也不需要 remap。
dependencies {
    implementation(project(":fp-common"))
    minecraft("com.mojang:minecraft:26.4.1")
    mappings(files("mappings/identity.jar"))
    modImplementation("net.fabricmc:fabric-loader:0.20.1")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(25)
}

loom {
    runs {
        named("server") { server() }
    }
}

base { archivesName.set("FakePlayerNext-fabric26") }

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
