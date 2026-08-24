import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

plugins {
    alias(libs.plugins.kotlin.jvm)
}

tasks.withType<KotlinJvmCompile>().configureEach {
    compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
}

dependencies {
    api(project(":core:model"))
    api(project(":core:common"))
    api(project(":audio:api"))
    api(project(":prep:api"))
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
}
