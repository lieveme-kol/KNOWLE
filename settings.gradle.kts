pluginManagement {
    repositories {
        google()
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

rootProject.name = "KNOWLE"
include(":app")
include(":core:common", ":core:domain", ":core:ui")
include(":feature:library", ":feature:review", ":feature:plan", ":feature:progress")
