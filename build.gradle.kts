// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.roborazzi) apply false
}
// Static analysis for every module. New code must pass with zero issues (config/detekt/detekt.yml).
subprojects {
    apply(plugin = "io.gitlab.arturbosch.detekt")

    extensions.configure<io.gitlab.arturbosch.detekt.extensions.DetektExtension> {
        buildUponDefaultConfig = true
        config.setFrom(rootProject.file("config/detekt/detekt.yml"))
        parallel = true
        // Accepted legacy findings per module; regenerate only to SHRINK (docs/ARCHITECTURE_STANDARD.md, Static analysis).
        // Absent file (before the first generation) means no baseline.
        val baselineFile = file("detekt-baseline.xml")
        if (baselineFile.exists()) baseline = baselineFile
    }
}
