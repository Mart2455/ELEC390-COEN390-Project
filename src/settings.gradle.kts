pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Resolve the provisioning library and its scanner dependency.
        maven("https://jitpack.io") {
            content {
                includeGroup("com.github.espressif")
                includeGroup("com.github.yuriy-budiyev")
            }
        }
    }
}

rootProject.name = "Fridge Friends"
include(":app")
