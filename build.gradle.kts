plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "2.4.10"
    id("org.jetbrains.intellij.platform")
}

group = "com.chen.reader"
version = "0.11.7"

kotlin {
    jvmToolchain(25)

    sourceSets {
        main {
            kotlin.exclude("**/probe/**")
        }
    }
}

dependencies {
    intellijPlatform {
        intellijIdea("2026.3.1")
        bundledPlugin("com.intellij.modules.jcef")
    }
}

intellijPlatform {
    pluginConfiguration {
        id = "com.chen.reader.novel"
        name = "Novel Reader"
        version = project.version.toString()

        ideaVersion {
            sinceBuild = "263"
            untilBuild = "263.*"
        }

        vendor {
            name = "Chen"
        }
    }

    pluginVerification {
        ides {
            recommended()
        }
    }
}

tasks {
    patchPluginXml {
        sinceBuild.set("263")
        untilBuild.set("263.*")
    }
}
