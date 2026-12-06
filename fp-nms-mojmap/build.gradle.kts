plugins {
    `java-library`
    id("io.papermc.paperweight.userdev")
}

// Mojang 映射 NMS 适配层: 编译期直接使用 net.minecraft.* 类型化调用, 运行期无需反射。
// Paper / Folia / Purpur / Leaf / Lophine 运行期即 Mojang 映射, 该模块可原样运行。
dependencies {
    compileOnly(project(":fp-common"))
    paperweight.paperDevBundle("26.3.build.273-stable")
    compileOnly("org.jetbrains:annotations:26.1.0")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(25)
}

tasks.named("reobfJar") { enabled = false }
