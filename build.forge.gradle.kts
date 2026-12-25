import org.gradle.language.jvm.tasks.ProcessResources

plugins {
    id("net.neoforged.moddev.legacyforge")
    id("me.modmuss50.mod-publish-plugin")
}

apply(from = rootProject.file("gradle/rosetta-repositories.gradle.kts"))
val rosettaDependencies = (extra["rosettaDependencies"] as List<*>).map { it as String }

version = "${property("mod.version")}+${property("deps.minecraft")}-forge"
base.archivesName = property("mod.id") as String

legacyForge {
    version = "${property("deps.minecraft")}-${property("deps.forge_version")}"

    parchment {
        minecraftVersion = property("deps.minecraft") as String
        mappingsVersion = property("deps.parchment") as String
    }

    runs {
        configureEach { systemProperty("forge.logging.console.level", "info") }

        register("client") {
            client()
            gameDirectory.set(file("run"))
        }

        register("server") {
            server()
            gameDirectory.set(file("run/server"))
        }

        register("data") {
            data()
            gameDirectory.set(file("run/data"))
            programArguments.addAll("--mod", property("mod.id") as String, "--all", "--output", file("src/generated/resources/").absolutePath, "--existing", file("src/main/resources/").absolutePath)
        }
    }

    mods {
        register(property("mod.id") as String) {
            sourceSet(sourceSets.main.get())
        }
    }
}

mixin {
    add(sourceSets.main.get(), "timber_frames.refmap.json")
    config("timber_frames.mixins.json")
}

repositories {
    maven("https://maven.su5ed.dev/releases")
    maven("https://repo.sleeping.town/")
    maven("https://maven.blamejared.com")
    maven("https://maven.terraformersmc.com/")
    maven("https://maven.shedaniel.me/")
    maven("https://api.modrinth.com/maven")
    maven("https://maven.parchmentmc.org")
    maven("https://modmaven.k-4u.nl/")
    maven("https://jm.gserv.me/repository/maven-public/") { content { includeGroup("info.journeymap") } }
    maven("https://cursemaven.com")
    maven("https://maven.sinytra.org/releases")
    mavenCentral()
}


dependencies {
    modCompileOnly("dev.emi:emi-forge:1.1.24+1.20.1:api")
    modCompileOnly("me.shedaniel:RoughlyEnoughItems-api-forge:12.1.785")
    modCompileOnly("dev.architectury:architectury-forge:9.0.7")
    modCompileOnly("mezz.jei:jei-1.20.1-forge-api:15.74.0.234")
    modCompileOnly("mezz.jei:jei-1.20.1-common-api:15.74.0.234")
    rosettaDependencies.forEach { dependency ->
        jarJar(modImplementation(dependency)!!)
    }
    implementation("com.google.code.gson:gson:2.10.1")
    annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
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
        "forge" to project.property("deps.min_forge_version"),
        "rosetta" to project.property("deps.rosetta"),
    )

    inputs.properties(props)

    filesMatching("META-INF/mods.toml") {
        expand(props)
    }

    exclude("**/fabric.mod.json", "**/*.accesswidener", "**/neoforge.mods.toml")
}

stonecutter {
    val loaderClientField = "@net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)"
    val stringReplacements = mapOf(
        "@net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)" to loaderClientField,
        "@net.fabricmc.api.Environment(net.fabricmc.api.EnvType.CLIENT)" to loaderClientField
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
    val javaVersion = 17
    options.release.set(javaVersion)
}

java {
    withSourcesJar()
    val javaVersion = 17
    sourceCompatibility = JavaVersion.toVersion(javaVersion)
    targetCompatibility = JavaVersion.toVersion(javaVersion)
}

tasks.jar {
    manifest.attributes("MixinConfigs" to "timber_frames.mixins.json")
}

publishMods {
    file = tasks.named<Jar>("reobfJar").flatMap { it.archiveFile }
    changelog = rootProject.file("CHANGELOG.md").takeIf { it.exists() }?.readText() ?: "No changelog provided"
    type = STABLE
    modLoaders.add("forge")
    
    modrinth {
        accessToken = providers.environmentVariable("MODRINTH_TOKEN")
        projectId = property("publish.modrinth") as String
        minecraftVersions.add(property("deps.minecraft") as String)

    }
    
    curseforge {
        accessToken = providers.environmentVariable("CURSEFORGE_TOKEN")
        projectId = property("publish.curseforge") as String
        minecraftVersions.add(property("deps.minecraft") as String)

        clientRequired = true
        serverRequired = true
    }
}
