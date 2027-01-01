import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")

    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
    
    // Firebase
    implementation(platform("com.google.firebase:firebase-bom:33.0.0"))
    implementation("com.google.firebase:firebase-database-ktx")
    implementation("com.google.firebase:firebase-auth-ktx")
    implementation("com.google.firebase:firebase-messaging-ktx")
    implementation("com.google.firebase:firebase-storage-ktx")
    
    // Additional Firebase libraries
    implementation("com.google.firebase:firebase-analytics-ktx")
    implementation("com.google.firebase:firebase-crashlytics-ktx")
}

// Use the registered Android app's public Firebase client configuration. It is
// not a service-account key. Keep runtime server credentials in Cloudflare secrets.
val firebaseClientConfig = providers.fileContents(layout.projectDirectory.file("google-services.json")).asText.orNull
val firebaseClientDefaults: Map<String, String> = firebaseClientConfig?.let { raw ->
    val root = JsonSlurper().parseText(raw) as Map<*, *>
    require(root["type"] != "service_account" && !root.containsKey("private_key")) {
        "Never use a service-account key as Android client configuration"
    }
    val project = root["project_info"] as Map<*, *>
    val matches = (root["client"] as List<*>).map { it as Map<*, *> }.filter {
        val info = it["client_info"] as? Map<*, *>
        (info?.get("android_client_info") as? Map<*, *>)?.get("package_name") == "com.oyoplast.myoyobusinessapp"
    }
    require(matches.size == 1) { "google-services.json must contain exactly one matching OYO Android app" }
    val client = matches.single()
    val info = client["client_info"] as Map<*, *>
    val apiKey = (client["api_key"] as List<*>).first() as Map<*, *>
    val config = mapOf(
        "oyoFirebaseAppId" to info["mobilesdk_app_id"].toString(),
        "oyoFirebaseApiKey" to apiKey["current_key"].toString(),
        "oyoFirebaseProjectId" to project["project_id"].toString(),
        "oyoFirebaseSenderId" to project["project_number"].toString()
    )
    require(config.values.none { it.isBlank() || it == "null" } &&
        config.getValue("oyoFirebaseSenderId").matches(Regex("[0-9]+"))) { "Incomplete Firebase Android configuration" }
    config
} ?: emptyMap()

android {
    namespace = "com.oyoplast.myoyobusinessapp"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        // Production moved to the official apex domain; ignore stale overrides of the retired host.
        val officialConnectOrigin = "https://yemenpack.com"
        val configuredConnectOrigin = providers.gradleProperty("oyoConnectOrigin").orNull
            ?.trim()?.trimEnd('/')?.takeIf { it.isNotBlank() }
        manifestPlaceholders["oyoConnectOrigin"] = when (configuredConnectOrigin) {
            null, "https://oyo-business-app.yemenpack.com" -> officialConnectOrigin
            else -> configuredConnectOrigin
        }
        // Firebase client configuration is public project metadata, not the server credential.
        for (key in listOf("oyoFirebaseAppId", "oyoFirebaseApiKey", "oyoFirebaseProjectId", "oyoFirebaseSenderId")) {
            val value = providers.gradleProperty(key).orNull?.takeIf { it.isNotBlank() }
                ?: firebaseClientDefaults[key] ?: "disabled"
            // Preserve a numeric sender ID as a String in Android's metadata Bundle.
            manifestPlaceholders[key] = if (key == "oyoFirebaseSenderId" && value != "disabled") "fcm:$value" else value
        }
        applicationId = "com.oyoplast.myoyobusinessapp"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

