pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "KNOWLE"
include(":app")
include(":core:common", ":core:domain", ":core:ui", ":core:database")
include(":feature:library", ":feature:import", ":feature:review", ":feature:plan", ":feature:progress", ":feature:reader", ":feature:course")
