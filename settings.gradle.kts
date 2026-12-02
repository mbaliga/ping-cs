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

// com.asystemofcells:crash-recovery is single-sourced from mbaliga/Shared-Libraries-asoc, pinned as a
// git submodule at ./shared-libraries and composited in via includeBuild — the same idiom
// Android-IDE-core uses for the same repo (see that repo's settings.gradle.kts). The explicit
// dependencySubstitution below is scoped to exactly what csapp consumes today (:crash-recovery
// only): declaring it disables *automatic* group:name substitution for the rest of this
// included build, which is fine here since csapp doesn't (yet) consume any of the shared
// libraries' other modules (:search-core, :interaction-mode, :diagnostics-*, …) — see that
// repo's README for the full module list if a future lane adopts one of those too.
// Update the pin with:
//   git -C shared-libraries fetch && git -C shared-libraries checkout <sha> && git add shared-libraries
includeBuild("shared-libraries") {
    dependencySubstitution {
        substitute(module("com.asystemofcells:crash-recovery")).using(project(":crash-recovery"))
    }
}

// Hyle (mbaliga/Hyle-Design-System) is the design system: tokens, the colour system and the
// Compose cells. Pinned as a submodule at ./hyle-design-system and composited in. Only
// `com.asystemofcells:hyle` is substituted: Hyle's build also carries a `:crash-recovery`
// tombstone with the same coordinate as the real module above, and an explicit substitution
// list keeps that tombstone out (shared-libraries' substitution wins).
// Update the pin with:
//   git -C hyle-design-system fetch && git -C hyle-design-system checkout <sha> && git add hyle-design-system
includeBuild("hyle-design-system") {
    dependencySubstitution {
        substitute(module("com.asystemofcells:hyle")).using(project(":hyle"))
    }
}

rootProject.name = "csapp"
include(":app")
