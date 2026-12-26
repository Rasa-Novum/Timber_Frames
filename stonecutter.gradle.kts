import me.modmuss50.mpp.ModPublishExtension

plugins {
    id("dev.kikugie.stonecutter")
    id("co.uzzu.dotenv.gradle") version "4.0.0"
    // Loom 1.18+ requires newer Gradle and Java. Mod compatibility checks use major.minor.
    id("net.fabricmc.fabric-loom-remap") version "1.17.21" apply false
    id("net.neoforged.moddev") version "2.0.147" apply false
    id("net.neoforged.moddev.legacyforge") version "2.0.147" apply false
    id ("dev.kikugie.postprocess.jsonlang") version "2.1-beta.4" apply false
    id("me.modmuss50.mod-publish-plugin") version "0.8.+" apply false
}

stonecutter.active("1.21.1-fabric")

subprojects {
    extra["rosettaDependencies"] = listOf(
        "rosetta", "rosetta-networking", "rosetta-attachments", "rosetta-resources", "rosetta-resources-sync"
    ).map { "net.rasanovum.rosetta:$it-${project.name}:${property("deps.rosetta")}" }

    plugins.withId("me.modmuss50.mod-publish-plugin") {
        extensions.configure<ModPublishExtension> {
            dryRun.set(
                providers.gradleProperty("publish.dryRun")
                    .orElse(providers.gradleProperty("dryRun"))
                    .map(String::toBoolean)
                    .orElse(false)
            )
        }
    }

    tasks.withType<org.gradle.language.jvm.tasks.ProcessResources>().configureEach {
        val (resourceFormat, dataFormat) = when (project.property("deps.minecraft")) {
            "1.20.1" -> 15 to 15
            "1.21.1" -> 34 to 48
            else -> error("Missing pack formats for ${project.name}")
        }
        val formats = mapOf("resourceFormat" to resourceFormat, "dataFormat" to dataFormat)
        inputs.properties(formats)
        filesMatching("pack.mcmeta") { expand(formats) }
    }
}

stonecutter {
    parameters {
        constants.match(node.metadata.project.substringAfterLast('-'), "fabric", "neoforge", "forge")
    }

    tasks {
        order("publishModrinth")
        order("publishCurseforge")
    }
}

for (version in stonecutter.versions.map { it.version }.distinct()) {
    tasks.register("publish$version") {
        group = "publishing"
        dependsOn(stonecutter.tasks.named("publishMods") { metadata.version == version }.map { it.values })
    }
}

for (project in stonecutter.versions) {
    val loader = project.project.substringAfterLast('-').replaceFirstChar { it.titlecase() }
    val version = project.version
    val taskName = "publish$version$loader"
    
    tasks.register(taskName) {
        group = "publishing"
        dependsOn(stonecutter.tasks.named("publishMods") { metadata.project == project.project }.map { it.values })
    }
}
