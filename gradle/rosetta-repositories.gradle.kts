import java.util.Properties

val checkoutOptions = Properties().apply {
    load(providers.fileContents(rootProject.layout.projectDirectory.file("rosetta-local.properties"))
        .asText.orElse("").get().reader())
}
fun option(name: String, default: String): String = providers.gradleProperty(name)
    .getOrElse(checkoutOptions.getProperty(name, default))

val mode = option("rosetta.maven", "remote")
require(mode in setOf("local", "remote")) { "rosetta.maven must be local or remote (got '$mode')" }
val rosettaRepository = if (mode == "local") {
    rootProject.file(option("rosetta.maven.path", "../../Rosetta_Library/build/maven-repository")).toURI()
} else {
    java.net.URI("https://raw.githubusercontent.com/Rasa-Novum/Rosetta_Library/maven/")
}
repositories {
    maven {
        name = if (mode == "local") "localRosetta" else "remoteRosetta"
        url = rosettaRepository
        content { includeGroup("net.rasanovum.rosetta") }
    }
}
