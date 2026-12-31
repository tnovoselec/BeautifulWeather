import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinxSerialization)
}

abstract class GenerateWeatherBuildConfigTask : DefaultTask() {
    @get:Input
    abstract val apiKey: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val packageDir = outputDir.get().asFile.resolve("com/tnovoselec/beautifulweather/config")
        packageDir.mkdirs()
        val escapedApiKey = apiKey.get()
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("$", "\\$")
        packageDir.resolve("WeatherBuildConfig.kt").writeText(
            """
            package com.tnovoselec.beautifulweather.config

            public object WeatherBuildConfig {
                public const val OPENWEATHER_API_KEY: String = "$escapedApiKey"
            }
            """.trimIndent() + "\n"
        )
    }
}

val localPropertiesApiKey: String? = rootProject.file("local.properties")
    .takeIf { it.isFile }
    ?.let { file ->
        Properties().apply { file.inputStream().use(::load) }
            .getProperty("OPENWEATHER_API_KEY")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

val resolvedOpenWeatherApiKey: Provider<String> = providers.provider {
    val fromGradleProp = providers.gradleProperty("OPENWEATHER_API_KEY").orNull?.trim().orEmpty()
    val fromEnv = providers.environmentVariable("OPENWEATHER_API_KEY").orNull?.trim().orEmpty()
    when {
        fromGradleProp.isNotEmpty() -> fromGradleProp
        !localPropertiesApiKey.isNullOrEmpty() -> localPropertiesApiKey
        fromEnv.isNotEmpty() -> fromEnv
        else -> ""
    }
}

val generateWeatherBuildConfig = tasks.register<GenerateWeatherBuildConfigTask>("generateWeatherBuildConfig") {
    apiKey.set(resolvedOpenWeatherApiKey)
    outputDir.set(layout.buildDirectory.dir("generated/weatherConfig/commonMain/kotlin"))
}

kotlin {
    android {
        namespace = "com.tnovoselec.beautifulweather.shared"
        compileSdk = 36
        minSdk = 24

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }

        withHostTest {}

        androidResources {
            enable = true
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(generateWeatherBuildConfig.map { it.outputDir })
            dependencies {
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                implementation(libs.compose.material3)
                implementation(libs.compose.ui)
                implementation(libs.compose.components.resources)
                implementation(libs.compose.ui.tooling.preview)

                implementation(libs.androidx.lifecycle.viewmodel)
                implementation(libs.androidx.lifecycle.viewmodel.compose)
                implementation(libs.androidx.lifecycle.runtime.compose)

                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.datetime)

                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.content.negotiation)
                implementation(libs.ktor.serialization.kotlinx.json)
            }
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }

        androidMain.dependencies {
            implementation(libs.compose.ui.tooling.preview)
            implementation(libs.androidx.activity.compose)
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.play.services.location)
        }

        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
        }

        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }

        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.ktor.client.okhttp)
            }
        }

        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.compose.ui.test)
                implementation(libs.kotlin.test)
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.junit)
            }
        }
    }
}

tasks.withType<KotlinCompilationTask<*>>().configureEach {
    dependsOn(generateWeatherBuildConfig)
}

dependencies {
    androidRuntimeClasspath(libs.compose.ui.tooling)
}

compose.desktop {
    application {
        mainClass = "com.tnovoselec.beautifulweather.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "com.tnovoselec.beautifulweather"
            packageVersion = "1.1.4"

            macOS {
                iconFile.set(project.file("src/desktopMain/resources/app_icon.icns"))
            }
        }
    }
}
