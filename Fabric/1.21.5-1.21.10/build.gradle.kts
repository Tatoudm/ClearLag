plugins {
    id("net.fabricmc.fabric-loom-remap") version "1.20.2"
}

group = "fr.tatoudm.clearlag"
version = "1.1.0"

fun prop(name: String) = providers.gradleProperty(name).get()

repositories {
    mavenCentral()
}

dependencies {
    minecraft("com.mojang:minecraft:${prop("minecraft_version")}")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:${prop("loader_version")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${prop("fabric_api_version")}")

    // Bundled in the mod JAR, server owners have nothing else to install.
    include(modImplementation("me.lucko:fabric-permissions-api:${prop("permissions_api_version")}") {
        // Its own Fabric API version would replace the one chosen above.
        isTransitive = false
    })
    include(implementation("org.yaml:snakeyaml:${prop("snakeyaml_version")}")!!)

    testImplementation("net.fabricmc:fabric-loader-junit:${prop("loader_version")}")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

tasks.processResources {
    val modVersion = project.version.toString()
    inputs.property("version", modVersion)
    filesMatching("fabric.mod.json") { expand("version" to modVersion) }
}

tasks.remapJar {
    archiveVersion.set("${project.version}-fabric-mc1.21.5-1.21.10")
}

tasks.jar {
    from("LICENSE")
}

tasks.test {
    useJUnitPlatform()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
}
