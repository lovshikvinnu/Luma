plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.lovshikvinnu.luma"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.lovshikvinnu.luma"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0-rc1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
