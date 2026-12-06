plugins {
    `java-library`
    id("io.papermc.paperweight.userdev")
}

// fp-nms-spigot1211 : Spigot 1.21.1 的 NMS 变体。
//
// 源码与 fp-nms-mc1211 同构 (Mojang 名字, 类型化调用, 零反射), 差别只有两处:
//   1) 去掉 Paper 补的 isRealPlayer 字段 —— 真 Spigot 上没有这个字段, 写了就是 NoSuchFieldError;
//   2) 产出的必须是 Spigot 映射字节码, 因为 Spigot 1.21.x 运行期是 net.minecraft.server.v1_21_R1 那一套。
// 映射由 paperweight 的 REOBF_PRODUCTION 完成, 不手写反射。
dependencies {
    compileOnly(project(":fp-common"))
    paperweight.paperDevBundle("1.21.1-R0.1-SNAPSHOT")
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
