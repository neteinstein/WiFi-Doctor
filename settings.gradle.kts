pluginManagement {
    includeBuild("build-logic")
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
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "WiFiDoctor"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":app")

include(":core:model")
include(":core:domain")
include(":core:data")
include(":core:designsystem")
include(":core:ui")
include(":core:testing")
include(":core:screenshot-testing")

include(":feature:dashboard")
include(":feature:networks")
include(":feature:mynetworks")
include(":feature:settings")
include(":feature:tracker")
include(":feature:devices")
include(":feature:signal")
include(":feature:survey")
include(":feature:router")
