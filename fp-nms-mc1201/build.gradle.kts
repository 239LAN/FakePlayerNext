plugins {
    `java-library`
    id("io.papermc.paperweight.userdev")
}

// fp-nms-mc1201 : 1.20.1-R0.1-SNAPSHOT 的 NMS 变体, 编译期直接使用 net.minecraft.* 类型化调用, 运行期零反射。
dependencies {
    compileOnly(project(":fp-common"))
    paperweight.paperDevBundle("1.20.1-R0.1-SNAPSHOT")
    compileOnly("org.jetbrains:annotations:26.1.0")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

// 这一代服务端跑的是 Spigot 映射, 必须 reobf 成 net.minecraft.server.vX_XX_RX.* 才能在真服上链接;
// 26.x / 1.21.11 运行期已经是 Mojang 映射, 那两档不做 reobf。
tasks.named("reobfJar") { enabled = true }

// paperweight 2.0 默认按「运行期就是 Mojang 映射」处理, 那样 reobf 出来是空的。
// 这一档要的是 Spigot 映射产物, 必须显式声明。
paperweight {
    reobfArtifactConfiguration =
        io.papermc.paperweight.userdev.ReobfArtifactConfiguration.REOBF_PRODUCTION
}
