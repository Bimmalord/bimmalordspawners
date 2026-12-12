plugins {
    java
}

group = "nl.bimmalord"
version = "26.4.14"

repositories {
    mavenCentral()
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    maven("https://repo.helpch.at/releases/")
}

dependencies {
    compileOnly("org.spigotmc:spigot-api:26.3-R0.1-SNAPSHOT")
    implementation("net.kyori:adventure-text-minimessage:4.17.0")
    implementation("net.kyori:adventure-text-serializer-legacy:4.17.0")
    compileOnly("me.clip:placeholderapi:2.12.3")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(27))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.jar {
    archiveFileName.set("BimmalordSpawners-26.4.14.jar")
    // Include Adventure's MiniMessage/legacy serializers because Spigot does not
    // provide Paper's Component-based Bukkit overloads at runtime.
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from({ configurations.getByName("runtimeClasspath").filter { it.isFile }.map { zipTree(it) } })
}


// Bundle the plugin-owned resource pack inside the plugin JAR.
val resourcePackZip = tasks.register<Zip>("resourcePackZip") {
    from(rootProject.file("../resource-pack"))
    archiveFileName.set("BimmalordSpawners-RP.zip")
    destinationDirectory.set(layout.buildDirectory.dir("generated/resource-pack"))
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

tasks.processResources {
    dependsOn(resourcePackZip)
    from(resourcePackZip.flatMap { it.archiveFile })
}
