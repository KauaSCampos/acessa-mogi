import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val connectionProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val publicKey = connectionProperties.getProperty("SUPABASE_TEST_PUBLISHABLE_KEY", "").trim()
require(publicKey.isEmpty() || publicKey.matches(Regex("sb_publishable_[A-Za-z0-9_-]+"))) {
    "Use somente uma chave publishable publica do projeto descartavel."
}
val authEnabled = connectionProperties.getProperty("SUPABASE_TEST_AUTH_ENABLED", "false") == "true"
val dataEnabled = connectionProperties.getProperty("SUPABASE_TEST_DATA_ENABLED", "false") == "true"
val googleEnabled = connectionProperties.getProperty("SUPABASE_TEST_GOOGLE_ENABLED", "false") == "true"
val googleClientId = connectionProperties.getProperty("SUPABASE_TEST_GOOGLE_WEB_CLIENT_ID", "").trim()
require(googleClientId.isEmpty() || googleClientId.matches(Regex("[A-Za-z0-9_-]+\\.apps\\.googleusercontent\\.com"))) { "Client ID publico Google invalido." }
require(!googleEnabled || (authEnabled && googleClientId.isNotEmpty())) { "Google exige Auth habilitado e Web Client ID publico configurado." }
require(!dataEnabled || authEnabled) { "Dados reais exigem autenticacao de teste habilitada." }

val mapsKey = providers.environmentVariable("GOOGLE_MAPS_API_KEY").orNull ?: connectionProperties.getProperty("GOOGLE_MAPS_API_KEY", "")
require(mapsKey.matches(Regex("[A-Za-z0-9_-]*")))

android {
    namespace = "com.acessamogi.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.acessamogi.app"
        manifestPlaceholders["mapsApiKey"] = mapsKey
        buildConfigField("String", "GOOGLE_MAPS_API_KEY", "\"$mapsKey\"")
        // MVP: Google photo requests are suspended regardless of local configuration.
        buildConfigField("boolean", "GOOGLE_PLACE_PHOTOS_ENABLED", "false")
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SUPABASE_TEST_PUBLISHABLE_KEY", "\"$publicKey\"")
        buildConfigField("boolean", "SUPABASE_TEST_AUTH_ENABLED", "false")
        buildConfigField("boolean", "SUPABASE_TEST_DATA_ENABLED", "false")
        buildConfigField("boolean", "SUPABASE_TEST_GOOGLE_ENABLED", "false")
        buildConfigField("String", "SUPABASE_TEST_GOOGLE_WEB_CLIENT_ID", "\"$googleClientId\"")
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "SUPABASE_TEST_AUTH_ENABLED", authEnabled.toString())
            buildConfigField("boolean", "SUPABASE_TEST_DATA_ENABLED", dataEnabled.toString())
            buildConfigField("boolean", "SUPABASE_TEST_GOOGLE_ENABLED", googleEnabled.toString())
        }
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation("com.google.maps.android:maps-compose:8.4.0")
    implementation("com.google.android.libraries.places:places:6.0.2")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("com.google.android.gms:play-services-base:18.5.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation(libs.supabase.auth)
    implementation(libs.ktor.client.okhttp)
    testImplementation(libs.kotlinx.coroutines.test)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

// Launcher regression tests inspect source and merged manifests without launching Android.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    inputs.files("src/main/AndroidManifest.xml", "src/debug/AndroidManifest.xml")
    if(name=="testDebugUnitTest") dependsOn("processDebugMainManifest")
}
