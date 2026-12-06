plugins {
    `java-library`
}

// Bukkit 系三个平台(Paper / Spigot / Folia)共用的界面层: 设置菜单与拾取拦截。
//
// 编译依赖用 paper-api 1.20.1(与三个平台层同一份), 但这里只用 org.bukkit 里最普通的那一层,
// 不碰 Paper 专有 API —— 同一份字节码要能原样跑在 Spigot 上。
dependencies {
    compileOnly(project(":fp-common"))
    compileOnly("io.papermc.paper:paper-api:1.20.1-R0.1-SNAPSHOT")
    compileOnly("org.jetbrains:annotations:26.1.0")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
    options.encoding = "UTF-8"
}
