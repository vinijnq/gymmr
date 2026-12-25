import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}

// Firebase's own file, which is not committed: CI writes it from a secret. Without it there is no push.
val googleServices = providers.fileContents(layout.projectDirectory.file("google-services.json")).asText.orNull

android {
    namespace = "com.gymmr.app"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.gymmr.app"
        minSdk = 26
        targetSdk = 37
        // CI numbers each build, so that a release installs over the one before it.
        versionCode = providers.gradleProperty("versionCode").getOrElse("1").toInt()
        versionName = "0.1.$versionCode"

        // The 3D renderer is native code, so every kind of processor adds megabytes.
        // CI only packs the one phones use, with -Pabi=arm64-v8a.
        ndk { abiFilters += providers.gradleProperty("abi").getOrElse("arm64-v8a,armeabi-v7a,x86_64").split(",") }

        // Both are public, and end up readable inside the APK, so gradle.properties holds them for every
        // build. local.properties wins, to point a build somewhere else.
        fun setting(name: String) =
            localProperties.getProperty(name) ?: providers.gradleProperty(name).getOrElse("")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${setting("google.webClientId")}\"")
        buildConfigField("String", "SERVER_URL", "\"${setting("server.url")}\"")
        buildConfigField("String", "MISTRAL_TEST_KEY", "\"\"")

        // The same strings Google's Gradle plugin would make, from which Firebase starts by itself.
        if (googleServices != null) {
            val json = groovy.json.JsonSlurper().parseText(googleServices) as Map<*, *>
            val project = json["project_info"] as Map<*, *>
            val client = (json["client"] as List<*>).map { it as Map<*, *> }.first {
                val info = (it["client_info"] as Map<*, *>)["android_client_info"] as Map<*, *>
                info["package_name"] == applicationId
            }
            resValue("string", "google_app_id", (client["client_info"] as Map<*, *>)["mobilesdk_app_id"] as String)
            resValue("string", "google_api_key", ((client["api_key"] as List<*>).first() as Map<*, *>)["current_key"] as String)
            resValue("string", "gcm_defaultSenderId", project["project_number"] as String)
            resValue("string", "project_id", project["project_id"] as String)
        }
    }

    buildTypes {
        debug {
            // Goes straight to Mistral while there is no server. Anybody can read it out of the APK, so it
            // only ever exists in debug builds.
            buildConfigField("String", "MISTRAL_TEST_KEY", "\"${localProperties.getProperty("mistral.testKey", "")}\"")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    // The exercises there are and what hurts where. The server goes by the same two files.
    sourceSets["main"].assets.srcDir("../server/catalog")

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

// Robolectric spends most of a test run on a single thread, so the classes are split between two processes.
tasks.withType<Test>().configureEach {
    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 2)
    // What the server knows as its own lines has to match what the app says.
    inputs.files("../server/bank/app.json").withPathSensitivity(PathSensitivity.RELATIVE)
}

// The interface is ours. Any dependency that drags Material in loses it here.
configurations.configureEach {
    exclude(group = "androidx.compose.material")
    exclude(group = "androidx.compose.material3")
    exclude(group = "com.google.android.material")
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.activity.compose)
    implementation(libs.credentials)
    implementation(libs.credentials.play)
    implementation(libs.googleid)
    implementation(libs.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.filament.utils)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}
