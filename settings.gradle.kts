pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "cadro"
include(":apps:android", ":packages:domain", ":packages:design", ":packages:storage", ":packages:media", ":packages:camera", ":packages:voice", ":packages:vision")
