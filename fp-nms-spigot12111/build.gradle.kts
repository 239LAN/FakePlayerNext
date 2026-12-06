plugins {
    `java-library`
    id("io.papermc.paperweight.userdev")
}

// fp-nms-spigot12111 : Spigot 1.21.11 的 NMS 变体。
//
// 与 1.21.1 那一支同理: 源码沿用 Mojang 名字, 去掉 Paper 专有的 isRealPlayer, 再 reobf 成 Spigot 映射。
// 单独成模块是因为这一代的建人入口、cookie 类型与 1.21.1 不同, 不能靠同一个类打天下。
dependencies {
    compileOnly(project(":fp-common"))
    paperweight.paperDevBundle("1.21.11-R0.1-SNAPSHOT")
    compileOnly("org.jetbrains:annotations:26.1.0")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
}

tasks.named("reobfJar") { enabled = true }

paperweight {
    reobfArtifactConfiguration =
        io.papermc.paperweight.userdev.ReobfArtifactConfiguration.REOBF_PRODUCTION
}
