plugins { `java-library` }

java {
    // 公共层要跟 1.12.2 装进同一个 jar, 字节码必须停在 Java 8 (class 52)。
    // 用更新的 JVM 跑没问题, 反过来 1.12.2 的 Java 8 跑不了 21 的字节码。
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(8)
}

dependencies {
    compileOnly("org.jetbrains:annotations:26.1.0")
}
