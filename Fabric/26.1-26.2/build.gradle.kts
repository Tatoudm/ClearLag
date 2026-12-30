plugins {
    id("net.fabricmc.fabric-loom") version "1.20.2"
}

group = "fr.tatoudm.clearlag"
version = "1.1.0"

fun prop(name: String) = providers.gradleProperty(name).get()

repositories {
    mavenCentral()
}

dependencies {
    minecraft("com.mojang:minecraft:${prop("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${prop("loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${prop("fabric_api_version")}")

    // Bundled in the mod JAR, server owners have nothing else to install.
    include(implementation("me.lucko:fabric-permissions-api:${prop("permissions_api_version")}") {
        // Its own Fabric API version would replace the one chosen above.
        isTransitive = false
    })
    include(implementation("org.yaml:snakeyaml:${prop("snakeyaml_version")}")!!)

    testImplementation("net.fabricmc:fabric-loader-junit:${prop("loader_version")}")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks.processResources {
    val modVersion = project.version.toString()
    inputs.property("version", modVersion)
    filesMatching("fabric.mod.json") { expand("version" to modVersion) }
}

tasks.jar {
    archiveVersion.set("${project.version}-fabric-mc26.1-26.2")
    from("LICENSE")
}

tasks.test {
    useJUnitPlatform()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}
