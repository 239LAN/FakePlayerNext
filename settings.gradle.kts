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

// 平台层
include("fp-platform-paper")
include("fp-platform-folia")
include("fp-platform-spigot")

// Fabric 平台: 独立文件夹, 自己一套 loom 构建
include("fabric")
// Fabric 26.3 平台: 同样独立一套 loom 构建, 26.x 用官方类名
include("fabric26")
