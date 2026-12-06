plugins {
    `java-library`
    id("io.papermc.paperweight.userdev")
}

// fp-nms-mc12111 : 1.21.11-R0.1-SNAPSHOT 的 NMS 变体, 编译期直接使用 net.minecraft.* 类型化调用, 运行期零反射。
dependencies {
    compileOnly(project(":fp-common"))
    paperweight.paperDevBundle("1.21.11-R0.1-SNAPSHOT")
    compileOnly("org.jetbrains:annotations:26.1.0")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
}

tasks.named("reobfJar") { enabled = false }
