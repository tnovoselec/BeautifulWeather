import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinAndroid)
    alias(libs.plugins.composeCompiler)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.isFile) {
        file.inputStream().use(::load)
    }
}

fun resolveSigningProp(name: String): String? =
    providers.gradleProperty(name).orNull?.trim()?.takeIf { it.isNotEmpty() }
        ?: localProps.getProperty(name)?.trim()?.takeIf { it.isNotEmpty() }
        ?: providers.environmentVariable(name).orNull?.trim()?.takeIf { it.isNotEmpty() }

val uploadStorePath = resolveSigningProp("UPLOAD_STORE_FILE") ?: "upload.keystore"
val uploadStoreFile = File(uploadStorePath).let { candidate ->
    if (candidate.isAbsolute) candidate else rootProject.file(uploadStorePath)
}
val uploadStorePassword = resolveSigningProp("UPLOAD_STORE_PASSWORD")
val uploadKeyAlias = resolveSigningProp("UPLOAD_KEY_ALIAS") ?: "upload"
val uploadKeyPassword = resolveSigningProp("UPLOAD_KEY_PASSWORD")
val hasReleaseSigning =
    uploadStoreFile.isFile &&
        !uploadStorePassword.isNullOrEmpty() &&
        !uploadKeyPassword.isNullOrEmpty()

android {
    namespace = "com.tnovoselec.beautifulweather"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.tnovoselec.beautifulweather"
        minSdk = 24
        targetSdk = 36
        versionCode = 11
        versionName = "1.1.4"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = uploadStoreFile
                storePassword = uploadStorePassword
                keyAlias = uploadKeyAlias
                keyPassword = uploadKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(projects.composeApp)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)

    debugImplementation(libs.leakcanary.android)
    testImplementation(libs.junit)
}
