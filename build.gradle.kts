plugins {
    java
}

group = "souhi.transport"
version = "1.0.0-SNAPSHOT"
description = "Encrypted TCP transport backend for PowerNukkitX"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

repositories {
    mavenCentral()
    maven("https://repo.powernukkitx.org/releases")
}

dependencies {
    compileOnly("org.powernukkitx:server:3.0.6-SNAPSHOT:all") {
        isTransitive = false
    }
    compileOnly("org.projectlombok:lombok:1.18.42")
    annotationProcessor("org.projectlombok:lombok:1.18.42")
}

tasks.jar {
    archiveBaseName.set("transport-pnx")
}
