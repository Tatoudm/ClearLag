plugins {
    java
}

group = "fr.tatoudm.clearlag"
version = "1.0.0"

repositories {
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    mavenCentral()
}

dependencies {
    // The Bukkit API is not published on its own, so only use org.bukkit classes here.
    compileOnly("org.spigotmc:spigot-api:26.4-R0.1-SNAPSHOT")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks.jar {
    archiveVersion.set("${project.version}-bukkit-mc26.4-26.4.1")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}
