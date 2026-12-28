pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "FazePod"
include(":app", ":core:model", ":core:protocol", ":core:bluetooth", ":core:media", ":core:design", ":core:tools",
    ":feature:popup", ":feature:dashboard", ":feature:diagnostics", ":feature:system",
    ":feature:widgets", ":feature:onboarding", ":feature:settings")
