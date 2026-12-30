import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.isFile) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

val releaseStorePath = System.getenv("ONLYCHAT_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
    ?: keystoreProps.getProperty("storeFile")?.takeIf { it.isNotBlank() }
val releaseStorePassword = System.getenv("ONLYCHAT_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
    ?: keystoreProps.getProperty("storePassword")?.takeIf { it.isNotBlank() }
val releaseKeyAlias = System.getenv("ONLYCHAT_KEY_ALIAS")?.takeIf { it.isNotBlank() }
    ?: keystoreProps.getProperty("keyAlias")?.takeIf { it.isNotBlank() }
val releaseKeyPassword = System.getenv("ONLYCHAT_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
    ?: keystoreProps.getProperty("keyPassword")?.takeIf { it.isNotBlank() }

val releaseStoreFile = releaseStorePath?.let { path ->
    val direct = File(path)
    if (direct.isAbsolute) direct else rootProject.file(path)
}
val hasReleaseSigning = releaseStoreFile != null &&
    releaseStoreFile.isFile &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

val migrationDebugSign = (project.findProperty("onlychatMigrationDebugSign") as? String)?.toBoolean() == true

if (System.getenv("ONLYCHAT_REQUIRE_RELEASE_SIGNING") == "true" && !hasReleaseSigning && !migrationDebugSign) {
    throw GradleException(
        "Release signing is required (ONLYCHAT_REQUIRE_RELEASE_SIGNING=true) but keystore configuration is missing or invalid."
    )
}

android {
    namespace = "dev.onlychat.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.onlychat.app"
        minSdk = 29
        targetSdk = 35
        versionCode = 160
        versionName = "1.6.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = when {
                migrationDebugSign -> signingConfigs.getByName("debug")
                hasReleaseSigning -> signingConfigs.getByName("release")
                else -> null
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            // Argon2id + Blake2b need zero BouncyCastle classpath resources (~1.3 MB saved)
            excludes += "/org/bouncycastle/**"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.profileinstaller)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.sqlite.bundled)
    ksp(libs.androidx.room.compiler)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.okhttp)
    implementation(libs.okhttp.sse)

    implementation(libs.commonmark)
    implementation(libs.commonmark.ext.gfm.tables)
    implementation(libs.commonmark.ext.gfm.strikethrough)
    implementation(libs.commonmark.ext.autolink)

    implementation(libs.commons.compress)
    implementation(libs.tukaani.xz)
    implementation(libs.bcprov)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.jlatexmath.android)
    implementation(libs.material.color.utilities)
    implementation(libs.androidx.palette.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.sqlite.bundled.jvm)
}

tasks.register<Copy>("exportDebugApk") {
    dependsOn("assembleDebug")
    from(layout.buildDirectory.file("outputs/apk/debug/app-debug.apk"))
    into(rootProject.layout.projectDirectory.dir("releases"))
    rename { "OnlyChat-v${android.defaultConfig.versionName}-debug.apk" }
}

tasks.register<Copy>("exportReleaseApk") {
    dependsOn("assembleRelease")
    from(
        layout.buildDirectory.file(
            if (hasReleaseSigning || migrationDebugSign) "outputs/apk/release/app-release.apk"
            else "outputs/apk/release/app-release-unsigned.apk"
        )
    )
    into(rootProject.layout.projectDirectory.dir("releases"))
    rename {
        when {
            migrationDebugSign -> "OnlyChat-v${android.defaultConfig.versionName}-migration-debugsigned.apk"
            hasReleaseSigning -> "OnlyChat-v${android.defaultConfig.versionName}-release.apk"
            else -> "OnlyChat-v${android.defaultConfig.versionName}-release-unsigned.apk"
        }
    }
}
