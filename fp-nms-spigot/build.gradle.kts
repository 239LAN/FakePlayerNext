plugins { `java-library` }

// Spigot 系运行期是 spigot 映射: 编译期对着 spigot 服务端 jar + spigot-api 编译,
// 这样误用 Paper 专有 API 会当场编译失败, 而不是上线后 NoSuchMethodError。
// 服务端 jar 与依赖库路径可用 -PspigotLibs=... 覆盖。
val spigotLibs: String = (findProperty("spigotLibs") as String?) ?: "/opt/fp/spigotlibs"

dependencies {
    compileOnly(project(":fp-common"))
    compileOnly(files("$spigotLibs/spigot-api.jar"))
    compileOnly(files("$spigotLibs/spigot-server.jar"))
    compileOnly(fileTree("$spigotLibs/nms-libs") { include("*.jar") })
    compileOnly("org.jetbrains:annotations:26.1.0")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(25)
    options.encoding = "UTF-8"
}
