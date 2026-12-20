plugins {
    id("java-library")
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.codemc.io/repository/maven-releases/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
    compileOnly("net.dv8tion:JDA:5.3.2")
    compileOnly("com.github.retrooper:packetevents-spigot:2.15.1") {
        // Adventure and Netty are provided by the Paper server at runtime.
        exclude(group = "net.kyori")
    }
    compileOnly(files("../MCore/build/libs/MCore-1.0.0.jar"))
    compileOnly(files("../SMClass/build/libs/SMClass-1.0.0.jar"))
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks {
    runServer {
        // Sets the Minecraft version for the run task.
        // This is the only required configuration besides applying the plugin.
        // The plugin JAR (or shadowJar if present) will be used automatically.
        minecraftVersion("26.3")
        jvmArgs("-Xms2G", "-Xmx2G")
    }

    processResources {
        val props = mapOf("version" to version)
        filesMatching("plugin.yml") {
            expand(props)
        }
    }

}
