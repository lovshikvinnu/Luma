import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.isFile) {
        keystorePropertiesFile.inputStream().use(::load)
    }
}

fun resolveReleaseKeystoreFile(storePath: String): File {
    val candidate = File(storePath)
    return if (candidate.isAbsolute) candidate else rootProject.file(storePath)
}

android {
    namespace = "com.lovshikvinnu.luma"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.lovshikvinnu.luma"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val requiredKeys = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
            if (keystorePropertiesFile.isFile &&
                requiredKeys.none { keystoreProperties.getProperty(it).isNullOrBlank() }
            ) {
                storeFile = resolveReleaseKeystoreFile(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    sourceSets {
        getByName("main") {
            assets.directories.add("../../models")
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

val verifyFaceLandmarkerModel = tasks.register("verifyFaceLandmarkerModel") {
    val modelFile = layout.projectDirectory.file("../../models/face_landmarker.task").asFile
    doLast {
        if (!modelFile.isFile || modelFile.length() == 0L) {
            throw GradleException(
                "Missing MediaPipe Face Landmarker model at ${modelFile.absolutePath}. " +
                    "Expected shared repository asset models/face_landmarker.task.",
            )
        }
    }
}

tasks.named("preBuild") {
    dependsOn(verifyFaceLandmarkerModel)
}

gradle.taskGraph.whenReady {
    val buildingRelease = allTasks.any { task ->
        task.project == project &&
            task.name.contains("Release") &&
            (task.name.startsWith("assemble") ||
                task.name.startsWith("package") ||
                task.name.startsWith("bundle") ||
                task.name.startsWith("validateSigning"))
    }
    if (buildingRelease) {
        if (!keystorePropertiesFile.isFile) {
            throw GradleException(
                "Missing release signing config at ${keystorePropertiesFile.absolutePath}. " +
                    "Provide android/keystore.properties with storeFile, storePassword, keyAlias, and keyPassword.",
            )
        }
        val requiredKeys = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
        val missingKeys = requiredKeys.filter { keystoreProperties.getProperty(it).isNullOrBlank() }
        if (missingKeys.isNotEmpty()) {
            throw GradleException(
                "android/keystore.properties is missing required keys: ${missingKeys.joinToString(", ")}",
            )
        }
        val resolvedStore = resolveReleaseKeystoreFile(keystoreProperties.getProperty("storeFile"))
        if (!resolvedStore.isFile) {
            throw GradleException(
                "Release keystore file not found at ${resolvedStore.absolutePath}",
            )
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.mediapipe.tasks.vision)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    debugImplementation(libs.androidx.ui.tooling)
}
