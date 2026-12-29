// Google's copy of Maven Central comes first: the original refuses many machines asking at once.
pluginManagement { repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/"); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/"); mavenCentral() }
}
rootProject.name = "cadro"
include(":apps:android", ":packages:domain", ":packages:design", ":packages:storage", ":packages:media", ":packages:camera", ":packages:voice", ":packages:vision", ":packages:link")
