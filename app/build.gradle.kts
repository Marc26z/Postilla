import java.util.Properties
import java.net.URI
import java.security.MessageDigest
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    // AGP 9 built-in Kotlin replaces kotlin-kapt with the Android legacy-kapt bridge.
    alias(libs.plugins.android.legacy.kapt)
    alias(libs.plugins.objectbox)
}

android {
    val baseApplicationId = rootProject.extra["baseApplicationId"] as String
    val debugApplicationIdSuffix = rootProject.extra["debugApplicationIdSuffix"] as String

    namespace = "com.darkwisp.app"
    compileSdk = 37

    val localProps = Properties().apply {
        val f = rootProject.file("local.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    fun prop(name: String): String? =
        localProps.getProperty(name)?.takeIf { it.isNotBlank() }
            ?: System.getenv(name)?.takeIf { it.isNotBlank() }
            ?: if (name == "breez.api.key") System.getenv("BREEZ_API_KEY")?.takeIf { it.isNotBlank() } else null

    defaultConfig {
        applicationId = baseApplicationId
        minSdk = 26
        targetSdk = 35
        // Postilla 2.0.16: ignore stale NIP-51 profile pin-list revisions.
        // Staging preview validation only; this does not publish a release.
        versionCode = 247
        versionName = "2.0.44"
        // Postilla 2.0.24 staging: historical Blossom catalog, Wi-Fi-aware transfers and cellular media controls.
        resValue("string", "app_name", "Postilla")

        ndk {
            abiFilters += "arm64-v8a"
        }

        val breezApiKey = (prop("breez.api.key") ?: prop("BREEZ_API_KEY") ?: "").trim()
        buildConfigField("String", "BREEZ_API_KEY", "\"$breezApiKey\"")
        buildConfigField("String", "BREEZ_SDK_VERSION", "\"${libs.versions.breez.sdk.spark.get()}\"")
    }

    signingConfigs {
        create("release") {
            prop("RELEASE_STORE_FILE")?.let { path ->
                storeFile = rootProject.file(path)
                storePassword = prop("RELEASE_STORE_PASSWORD")
                keyAlias = prop("RELEASE_KEY_ALIAS")
                keyPassword = prop("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = debugApplicationIdSuffix
            resValue("string", "app_name", "Postilla Debug")
        }

        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed directly by Gradle when keystore props exist (local.properties or env);
            // contributors without the keystore still get app-release-unsigned.apk
            signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile != null }
        }

        create("staging") {
            // Keep staging non-debuggable, R8-minified and resource-shrunk.
            // CI supplies the permanent signing key so staging upgrades remain stable
            // and the tested APK uses the same certificate as the eventual release.
            // Local builds without release secrets fall back to the debug key.
            initWith(getByName("release"))
            applicationIdSuffix = ".staging"
            resValue("string", "app_name", "Postilla Preview")
            val releaseConfig = signingConfigs.getByName("release")
            signingConfig = if (System.getenv("POSTILLA_UNSIGNED_STAGING") == "true") {
                null
            } else if (releaseConfig.storeFile != null) {
                releaseConfig
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Kotlin 2.4 compiler options use the typed DSL (required by AGP 9+).
    kotlin {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_17
        }
    }

    packaging {
        // Direct-APK distribution only (Zapstore/GitHub): compressed native libs give the
        // smallest download (44MB vs 82MB measured on 1.0.0 vs 1.0.2). The uncompressed
        // 16KB page-size packaging is only required for Google Play; revisit if Play
        // distribution or 16KB-kernel devices ever matter.
        // Also load-bearing for kmp-tor: its exec loader needs libtor.so extracted to
        // nativeLibraryDir (W^X: app storage is non-executable on targetSdk 29+).
        jniLibs.useLegacyPackaging = true
        // Foxlet/Bergamot and Breez bindings both ship libc++_shared.so; retain the first (Foxlet) ARM64 runtime.
        jniLibs.pickFirsts += "lib/arm64-v8a/libc++_shared.so"
    }

    buildFeatures {
        // AGP 9 defaults resource value generation off; Postilla sets app_name via resValue().
        resValues = true
        compose = true
        buildConfig = true
    }
}

val FOXLET_AAR_URL = "https://github.com/yinvoke/foxlet-translate/releases/download/v0.5.0/foxlet-v0.5.0.aar"
val FOXLET_AAR_SHA256 = "5dbb384907d69c2aba129fd15dba30dda94ede0fa556dc6a167d041ee479ec0e"
private val foxletAarFile = layout.projectDirectory.file("libs/foxlet-v0.5.0.aar")

val downloadFoxletAar by tasks.registering {
    outputs.file(foxletAarFile)
    outputs.upToDateWhen { false }
    doLast {
        val file = foxletAarFile.asFile
        file.parentFile.mkdirs()
        fun sha256(): String = MessageDigest.getInstance("SHA-256")
            .digest(file.readBytes())
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

        if (file.exists() && sha256() != FOXLET_AAR_SHA256) file.delete()
        if (!file.exists()) {
            val connection = URI(FOXLET_AAR_URL).toURL().openConnection().apply {
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Pragma", "no-cache")
                connectTimeout = 30_000
                readTimeout = 180_000
            }
            try {
                connection.getInputStream().use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                }
            } catch (error: Exception) {
                file.delete()
                throw error
            }
        }
        val actual = sha256()
        check(actual == FOXLET_AAR_SHA256) {
            "Foxlet Translate 0.5.0 SHA-256 mismatch: expected $FOXLET_AAR_SHA256, got $actual"
        }
    }
}

tasks.matching {
    it.name in setOf("preBuild", "dependencies", "testStagingUnitTest", "assembleStaging", "lintStaging")
}.configureEach {
    dependsOn(downloadFoxletAar)
}

dependencies {

    implementation("io.github.erweixin:ratex-android:0.1.16")

    testImplementation(libs.kotlinx.serialization.json)
    testImplementation("junit:junit:4.13.2")
    // Unit tests execute on the desktop JVM, not Android; keep the JNI implementation test-only.
    testRuntimeOnly("fr.acinq.secp256k1:secp256k1-kmp-jni-jvm:0.16.0")

    
    // Desktop unit tests run on the Linux JVM. Keep the Android JNI artifact
    // out of the unit-test runtime so it cannot compete with the JVM JNI loader.
    configurations.configureEach {
        if (name.endsWith("UnitTestRuntimeClasspath")) {
            exclude(group = "fr.acinq.secp256k1", module = "secp256k1-kmp-jni-android")
        }
    }

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.extended)
    implementation(libs.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.work.runtime.ktx)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(files(foxletAarFile.asFile))
    implementation(libs.quartz) {
        exclude(group = "fr.acinq.secp256k1")
    }
    implementation(libs.secp256k1.kmp)
    implementation(libs.secp256k1.kmp.jni.android)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.network.okhttp)
    implementation("io.coil-kt.coil3:coil-network-cache-control:${libs.versions.coil.get()}")
    implementation(libs.coil.video)
    implementation(libs.security.crypto)
    implementation(libs.bouncycastle)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.ui)
    implementation(libs.media3.session)
    implementation(libs.biometric)
    implementation(libs.splashscreen)
    implementation(libs.profileinstaller)
    implementation(libs.zxing.core)
    implementation(libs.objectbox.android)
    implementation(libs.objectbox.kotlin)
    // Spark uses the mnemonic flow; Postilla does not use Breez passkey authentication.
    // Exclude the optional Credential Manager bridge that pulls Google Play Services FIDO.
    implementation(libs.breez.sdk.spark) {
        exclude(
            group = "androidx.credentials",
            module = "credentials-play-services-auth"
        )
    }
    implementation(libs.kmp.tor.runtime)
    implementation(libs.kmp.tor.runtime.service.ui)
    implementation(libs.kmp.tor.resource.exec)
    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
}
