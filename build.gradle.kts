plugins {
    java
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.21" apply false
}

allprojects {
    group = "run.cxtech"
    version = "alpha-1.0.5"
}

subprojects {
    apply(plugin = "java")

    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://libraries.minecraft.net/")
        maven("https://maven.fabricmc.net/")
    }

    java {
        toolchain { languageVersion.set(JavaLanguageVersion.of(25)) }
    }

    // 同一个 jar 里混装不同 class 版本是允许的, 各模块按自己要贴的服务端分别设定。
    // 每个模块的字节码目标, 由它要贴的那个服务端要求的 JVM 上限倒推。
    // 平台层与 1.18.2 / 1.20.1 变体统一 17: class 61 在 Java 17/21/25 上都能加载, 一份通吃。
    // 26.x 变体必须 25, 因为 26.3 服务端本身要求 Java 25。
    val targetRelease =
        when (project.name) {
            "fp-common" -> 8
            "fp-nms-mc1182", "fp-nms-mc1201" -> 17
            "fp-nms-mc1211", "fp-nms-mc12111", "fp-nms-spigot1211", "fp-nms-spigot12111" -> 21
            "fp-nms-mojmap", "fp-nms-spigot", "fabric26" -> 25
            "fabric" -> 21
            else -> 17
        }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(targetRelease)
        options.compilerArgs.addAll(listOf("-Xlint:-options", "-parameters"))
    }
}

// 平台隔离守卫: common / nms 模块一旦出现平台符号即构建失败
val forbidden = listOf("org.bukkit", "io.papermc", "dev.folia", "net.minecraft", "net.fabricmc")
tasks.register("guard") {
    doLast {
        // 只有公共层受约束: fp-nms-* 本来就要写平台符号
        listOf("fp-common").forEach { m ->
            val dir = file("$m/src/main/java")
            if (!dir.exists()) return@forEach
            dir.walkTopDown().filter { it.extension == "java" }.forEach { f ->
                val text = f.readText()
                forbidden.forEach { sym ->
                    if (Regex("(^|[^A-Za-z0-9_.])" + Regex.escape(sym) + "\\.").containsMatchIn(text)) {
                        throw GradleException("$m 含有平台符号 $sym: ${f.path}")
                    }
                }
            }
        }
    }
}
