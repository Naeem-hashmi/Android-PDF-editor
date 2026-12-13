import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Your release key stays outside git: put it in keystore.properties (see docs/INSTALL_WARNINGS.md)
// or in PAGEWELL_STORE_FILE / _STORE_PASSWORD / _KEY_ALIAS / _KEY_PASSWORD environment variables.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(key: String, env: String): String? = keystoreProps.getProperty(key) ?: System.getenv(env)
val releaseStoreFile = signingValue("storeFile", "PAGEWELL_STORE_FILE")
val unsignedRelease = providers.gradleProperty("pagewellUnsignedRelease").orNull == "true"
val githubApkUpdates = providers.gradleProperty("pagewellGithubUpdates").orNull == "true"
val updatesRepository = providers.gradleProperty("pagewellUpdatesRepository")
    .orElse("Naeem-hashmi/Android-PDF-editor").get()
require(updatesRepository.matches(Regex("[A-Za-z0-9-]+/[A-Za-z0-9_.-]+"))) {
    "pagewellUpdatesRepository must be a GitHub owner/repository"
}

android {
    namespace = "com.naeemhashmi.pdfeditor"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.naeemhashmi.pdfeditor"
        minSdk = 29
        targetSdk = 36
        versionCode = 26
        versionName = "0.24.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        val notes = rootProject.file("docs/RELEASE_NOTES.md").readText()
            .replace("\\", "\\\\").replace("\"", "\\\"").replace("\r", "").replace("\n", "\\n")
        buildConfigField("String", "WHATS_NEW", "\"${notes}\"")
        buildConfigField("boolean", "GITHUB_APK_UPDATES", githubApkUpdates.toString())
        buildConfigField("String", "GITHUB_UPDATES_REPOSITORY", "\"$updatesRepository\"")
    }

    if (githubApkUpdates) {
        sourceSets.named("debug") { manifest.srcFile("src/githubUpdates/AndroidManifest.xml") }
        sourceSets.named("release") { manifest.srcFile("src/githubUpdates/AndroidManifest.xml") }
    }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = signingValue("storePassword", "PAGEWELL_STORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "PAGEWELL_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "PAGEWELL_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            manifestPlaceholders["libraryScheme"] = "pagewell-test"
            buildConfigField("String", "LIBRARY_URL", "\"https://refkyejnsecuyjvmrhhr.supabase.co\"")
            buildConfigField("String", "LIBRARY_KEY", "\"sb_publishable_wlowCBsPvMr66JTGb9_l9w_mUe57JIw\"")
        }
        getByName("release") {
            manifestPlaceholders["libraryScheme"] = "pagewell"
            buildConfigField("String", "LIBRARY_URL", "\"https://jhwsacoscixyydljyzno.supabase.co\"")
            buildConfigField("String", "LIBRARY_KEY", "\"sb_publishable_eMaObzEkaTy9ahfcYjt3EQ_fn1Ee3Fq\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Uses your release key when one is configured; otherwise the debug key, so test
            // builds still install directly (but Play and Play Protect will not trust them).
            if (!unsignedRelease) {
                signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            }
        }
    }

    // One APK per processor type keeps downloads small (the OCR engines are native code).
    splits {
        abi {
            // Per-ABI APKs for direct installs; Play builds the split itself from the bundle.
            isEnable = gradle.startParameter.taskNames.none { it.contains("bundle", ignoreCase = true) }
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        // OCR models are copied from asset streams, allowing lossless APK compression.
        noCompress += "ttf"
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            System.getenv("PAGEWELL_ROBOLECTRIC_DIR")?.let { dir ->
                test.systemProperty("robolectric.dependency.dir", dir)
            }
        }
    }
    packaging {
        // GitHub serves complete APK downloads. Deflate native libraries before signing.
        jniLibs.useLegacyPackaging = true
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // Post-quantum crypto tables from BouncyCastle; PDF encryption never uses them.
        resources.excludes += "org/bouncycastle/pqc/**"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.documentfile)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.pdfbox.android)
    implementation(libs.jsoup)
    implementation(libs.commonmark.core)
    implementation(libs.commonmark.tables)
    implementation(libs.reorderable)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.tesseract4android)
    implementation(libs.work.runtime)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.mlkit.document.scanner)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.core)
    // Espresso 3.7 uses getSystemService; older versions reflect a removed API on Android 17.
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.espresso.core)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.work.testing)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
}
