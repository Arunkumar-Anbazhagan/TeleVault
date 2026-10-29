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
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "TeleVault"

include(":app")
include(":core:common")
include(":core:ui")
include(":core:data")
include(":core:crypto")
include(":core:telegram")
include(":core:media")
include(":core:classifier")
include(":core:work")
include(":feature:onboarding")
include(":feature:dashboard")
include(":feature:folders")
include(":feature:bots")
include(":feature:queue")
include(":feature:library")
include(":feature:backups")
include(":feature:settings")
