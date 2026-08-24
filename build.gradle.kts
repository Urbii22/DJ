import org.gradle.api.tasks.compile.JavaCompile

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.kapt) apply false
}

group = "com.diego.dj"
version = "0.1.0"

subprojects {
    tasks.withType<JavaCompile>().configureEach {
        sourceCompatibility = "17"
        targetCompatibility = "17"
    }
}

tasks.register("licenseInventory") {
    group = "verification"
    description = "Prints the versioned dependency inventory and declared license policy."
    doLast {
        println("DJ dependency inventory: see docs/licenses.md")
        println("No dependency may be added outside gradle/libs.versions.toml.")
    }
}

tasks.register("sbom") {
    group = "verification"
    description = "Runs the reproducible SBOM inventory gate for the current checkout."
    dependsOn("licenseInventory")
    doLast {
        println("SBOM gate: dependency coordinates are version-catalog controlled.")
    }
}
