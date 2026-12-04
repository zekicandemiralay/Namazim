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

rootProject.name = "Namazim"
include(":app")

// The repo may live in a synced folder (Proton Drive): -Pnamazim.buildRoot=<dir> keeps the
// build output outside it, so the sync client never locks or rewrites files mid-build.
val buildRoot = providers.gradleProperty("namazim.buildRoot").orNull
if (!buildRoot.isNullOrBlank()) {
    gradle.beforeProject {
        layout.buildDirectory.set(File(buildRoot, if (path == ":") "root" else name))
    }
}
