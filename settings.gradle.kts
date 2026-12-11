pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://maven.fabricmc.net/")
    }
}

rootProject.name = "fakeplayer"

// 公共层
include("fp-common")

// NMS 变体: 每个版本一份, 同一 jar 内共存, 启动时按服务端版本择一加载
include("fp-nms-mojmap")   // 26.x (最新, 含 26.3)
include("fp-nms-mc12111")  // 1.21.11
include("fp-nms-mc1211")   // 1.21.1
include("fp-nms-mc1201")   // 1.20.1
include("fp-nms-mc1182")   // 1.18.2
include("fp-nms-spigot12111") // Spigot 1.21.11
include("fp-nms-spigot1211")  // Spigot 1.21.1
include("fp-nms-spigot")   // Spigot 26.x

// Bukkit 系共用的界面层(设置菜单 / 拾取拦截)
include("fp-bukkit-ui")

// 平台层: 三套接线, 一个合并包
include("fp-platform-paper")
include("fp-platform-folia")
include("fp-platform-spigot")
// 合并包: 同一个 jar 支持 Paper / Spigot / Folia, 启动时按运行期平台挑一套接线
include("fp-platform-bukkit")

// Fabric 平台: 独立文件夹, 自己一套 loom 构建
include("fabric")
// Fabric 26.3 平台: 同样独立一套 loom 构建, 26.x 用官方类名。
// 它用的 Loom 1.20.1 要求 Gradle >= 9.9, 而 1.21.1 的 fabric 模块仍停在 Loom 1.13.6 (Gradle 9.1 即可),
// 两套 Loom 无法共存于同一次配置。所以在旧 Gradle 上直接跳过它, 其余模块照常构建, 而不是让整仓配置失败。
if (GradleVersion.current() >= GradleVersion.version("9.9")) {
    include("fabric26")
} else {
    println("跳过 fabric26: 它需要 Gradle 9.9 及以上 (当前 ${GradleVersion.current().version}), 其余模块不受影响")
}
