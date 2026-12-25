import net.fabricmc.loom.task.RemapJarTask
import org.gradle.language.jvm.tasks.ProcessResources

plugins {
    id("net.fabricmc.fabric-loom-remap")
    id("me.modmuss50.mod-publish-plugin")
}

apply(from = rootProject.file("gradle/rosetta-repositories.gradle.kts"))
val rosettaDependencies = (extra["rosettaDependencies"] as List<*>).map { it as String }

version = "${property("mod.version")}+${property("deps.minecraft")}-fabric"
base.archivesName = property("mod.id") as String

loom {
    runs {
        named("client") {
            runDirectory.set(layout.projectDirectory.dir("run"))
            systemProperties.put("sodium.checks.issue2561", "false")
        }
        named("server") { runDirectory.set(layout.projectDirectory.dir("run/server")) }
    }
    mixin {
        useLegacyMixinAp = true
        defaultRefmapName = "${property("mod.id")}.refmap.json"
    }
    accessWidenerPath = rootProject.file("src/main/resources/${property("mod.id")}.accesswidener")
}

repositories {
    maven("https://repo.sleeping.town/")
    maven("https://maven.blamejared.com")
    maven("https://maven.terraformersmc.com/")
    maven("https://maven.shedaniel.me/")
    maven("https://api.modrinth.com/maven")
    maven("https://maven.parchmentmc.org")
    maven("https://modmaven.k-4u.nl/")
    maven("https://jm.gserv.me/repository/maven-public/") { content { includeGroup("info.journeymap") } }
    maven("https://cursemaven.com")
    mavenCentral()
}

dependencies {
    minecraft("com.mojang:minecraft:${property("deps.minecraft")}")
    mappings(loom.officialMojangMappings())

    modImplementation("net.fabricmc:fabric-loader:${property("deps.fabric_loader")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${property("deps.fabric_api")}")
    modRuntimeOnly("me.lucko:fabric-permissions-api:0.3.1")
    val viewerMc = property("deps.minecraft")
    val reiVersion = if (viewerMc == "1.20.1") "12.1.785" else "16.0.799"
    modCompileOnly("dev.emi:emi-fabric:1.1.24+$viewerMc:api")
    modCompileOnly("me.shedaniel:RoughlyEnoughItems-api-fabric:$reiVersion")
    modCompileOnly("mezz.jei:jei-$viewerMc-fabric-api:${if (viewerMc == "1.20.1") "15.20.0.106" else "19.44.0.403"}")

    rosettaDependencies.forEach { dependency ->
        modImplementation(dependency)
        include(dependency)
    }

    annotationProcessor("net.fabricmc:sponge-mixin:0.12.5+mixin.0.8.5")
    modImplementation("com.google.code.gson:gson:2.10.1")
}

if (property("deps.minecraft") == "1.20.1") {
    configurations.configureEach {
        resolutionStrategy.force(
            "org.lwjgl:lwjgl:3.3.1",
            "org.lwjgl:lwjgl-glfw:3.3.1",
            "org.lwjgl:lwjgl-jemalloc:3.3.1",
            "org.lwjgl:lwjgl-openal:3.3.1",
            "org.lwjgl:lwjgl-opengl:3.3.1",
            "org.lwjgl:lwjgl-stb:3.3.1",
            "org.lwjgl:lwjgl-tinyfd:3.3.1"
        )
    }
}

tasks.named<ProcessResources>("processResources") {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE

    val props = mapOf(
        "version" to project.version,
        "mc" to project.property("deps.minecraft"),

        "modName" to project.property("mod.name"),
        "modId" to project.property("mod.id"),
        "modDescription" to project.property("mod.description"),
        "authors" to project.property("mod.authors"),
        "contributors" to project.property("mod.contributors"),
        "license" to project.property("mod.license"),
        "homepage" to project.property("mod.homepage"),
        "issues" to project.property("mod.issues"),
        "sources" to project.property("mod.sources"),

        "fl" to project.property("deps.min_fabric_loader"),
        "fapi" to project.property("deps.min_fabric_api"),

        "rosetta" to project.property("deps.rosetta"),
    )

    inputs.properties(props)

    filesMatching("fabric.mod.json") { expand(props) }

    exclude("**/neoforge.mods.toml", "**/mods.toml")
    if (stonecutter.eval(stonecutter.current.version, ">=1.21")) {
        exclude("data/minecraft/tags/blocks/**", "data/timber_frames/tags/blocks/**", "data/timber_frames/advancements/**")
    }
}

stonecutter {
    val loaderClientField = "@net.fabricmc.api.Environment(net.fabricmc.api.EnvType.CLIENT)"
    val stringReplacements = mapOf(
        "@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)" to loaderClientField,
        "@net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)" to loaderClientField
    )

    stringReplacements.forEach { (from, to) ->
        replacements.string {
            direction = true
            replace(from, to)
        }
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    val javaVersion = if (stonecutter.eval(stonecutter.current.version, ">=1.20.5")) 21 else 17
    options.release.set(javaVersion)
}

sourceSets.main {
    java.exclude("**/client/render/forge/**")
}


java {
    withSourcesJar()
    val javaVersion = if (stonecutter.eval(stonecutter.current.version, ">=1.20.5")) 21 else 17
    sourceCompatibility = JavaVersion.toVersion(javaVersion)
    targetCompatibility = JavaVersion.toVersion(javaVersion)
}

publishMods {
    file = tasks.named<RemapJarTask>("remapJar").get().archiveFile
    changelog = rootProject.file("CHANGELOG.md").takeIf { it.exists() }?.readText() ?: "No changelog provided"
    type = STABLE
    modLoaders.add("fabric")
    
    modrinth {
        accessToken = providers.environmentVariable("MODRINTH_TOKEN")
        projectId = property("publish.modrinth") as String
        minecraftVersions.add(property("deps.minecraft") as String)

        requires { slug = "fabric-api" }
    }
    
    curseforge {
        accessToken = providers.environmentVariable("CURSEFORGE_TOKEN")
        projectId = property("publish.curseforge") as String
        minecraftVersions.add(property("deps.minecraft") as String)

        clientRequired = true
        serverRequired = true
        
        requires { slug = "fabric-api" }
    }
}
