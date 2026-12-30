// Dependencies are pre-fetched into a sibling project's .local-maven on this
// VM (its Java cannot reach Maven/Google through the proxy). On a normal
// machine the google()/mavenCentral() fallback below is used instead.
pluginManagement {
    repositories {
        val localMaven = java.io.File(rootDir, "../aegis-lock/.local-maven")
        if (localMaven.exists()) maven { url = uri(localMaven) }
        google(); mavenCentral(); gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        val localMaven = java.io.File(rootDir, "../aegis-lock/.local-maven")
        if (localMaven.exists()) maven { url = uri(localMaven) }
        google(); mavenCentral()
    }
}
rootProject.name = "Lumina"
include(":app")
