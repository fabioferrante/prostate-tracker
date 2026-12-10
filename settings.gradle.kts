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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ProstateTracker"

// Camada Core Kotlin/JVM Pura (Zero Android) — Fase 2.1
include(":core:model")
include(":core:guidelines")
include(":core:clinical-engine")

// Camada Core Android — Fase 2.2, 2.3 e 2.4
include(":core:security")
include(":core:database")
include(":core:sync")
include(":core:data")
include(":core:designsystem")
include(":core:ui")

// App Android — Fase 2.3/2.4
include(":app")
