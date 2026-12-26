import com.iremindme.app.build.GenerateCaptionStringsAssetTask
import com.iremindme.app.build.GenerateChangelogAssetTask
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

val versionPropsFile = rootProject.file("version.properties")
val versionProps = Properties().apply {
    if (versionPropsFile.exists()) {
        versionPropsFile.inputStream().use { load(it) }
    }
}
val appMajor = versionProps.getProperty("MAJOR", "1").trim().toInt()
val appMinor = versionProps.getProperty("MINOR", "0").trim().toInt()
val appPatch = versionProps.getProperty("PATCH", "0").trim().toInt()
val appBuildCode = versionProps.getProperty("BUILD", "100").trim().toInt()
val appChannel = versionProps.getProperty("CHANNEL", "").trim()
val computedVersionName = if (appChannel.isNotEmpty()) {
    "$appMajor.$appMinor.$appPatch-$appChannel"
} else {
    "$appMajor.$appMinor.$appPatch"
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.devtools.ksp)
}

android {
    namespace = "com.iremindme.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.iremindme.app"
        minSdk = 24
        targetSdk = 37
        versionCode = appBuildCode
        versionName = computedVersionName
        buildConfigField("String", "VERSION_NAME", "\"$versionName\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    flavorDimensions.add("distribution")

    productFlavors {
        create("github") {
            dimension = "distribution"
            buildConfigField("Boolean", "IS_FDROID", "false")
        }
        create("fdroid") {
            dimension = "distribution"
            buildConfigField("Boolean", "IS_FDROID", "true")
        }
    }

    signingConfigs {
        val storeFilePath = System.getenv("IREMINDME_STORE_FILE")
        val storePass = System.getenv("IREMINDME_STORE_PASSWORD")
        val keyAliasVal = System.getenv("IREMINDME_KEY_ALIAS")
        val keyPass = System.getenv("IREMINDME_KEY_PASSWORD")
        if (!storeFilePath.isNullOrBlank() &&
            !storePass.isNullOrBlank() &&
            !keyAliasVal.isNullOrBlank() &&
            !keyPass.isNullOrBlank()
        ) {
            val keystoreFile = file(storeFilePath)
            if (keystoreFile.exists()) {
                create("release") {
                    storeFile = keystoreFile
                    storePassword = storePass
                    keyAlias = keyAliasVal
                    keyPassword = keyPass
                }
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            isDebuggable = true
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }

        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfigs.findByName("release")?.let { signingConfig = it }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        // Debug-only diagnostics call android.util.Log, and a JVM test has no logcat to write to.
        unitTests.isReturnDefaultValues = true
        // The appearance tests draw documents with Robolectric, which needs the merged resources, the real
        // theme and enough heap for a framework jar to run Compose against.
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "2g"
            // Robolectric reaches into JDK internals to hand the instrumented framework its own file
            // descriptors, and a modern JDK refuses it from an unnamed module without this.
            it.jvmArgs(
                "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED",
                "--add-opens=java.base/java.lang=ALL-UNNAMED",
                "--add-opens=java.base/java.lang.reflect=ALL-UNNAMED",
                "--add-opens=java.base/java.io=ALL-UNNAMED",
                "--add-opens=java.base/java.nio=ALL-UNNAMED",
                "--add-opens=java.base/java.util=ALL-UNNAMED",
                "--add-opens=java.base/sun.nio.ch=ALL-UNNAMED",
                "--add-opens=java.base/java.util.concurrent=ALL-UNNAMED"
            )
        }
    }

    sourceSets {
        getByName("debug") {
            assets.directories.add(file("$projectDir/schemas").absolutePath)
        }
        getByName("androidTest") {
            assets.directories.add(file("$projectDir/schemas").absolutePath)
        }
        getByName("github") {
            assets.directories.add(layout.buildDirectory.dir("generated/changelogAssets/github").get().asFile.absolutePath)
        }
        getByName("main") {
            assets.directories.add(layout.buildDirectory.dir("generated/legalAssets").get().asFile.absolutePath)
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.compose.material3.adaptive.layout)
    implementation(libs.androidx.compose.material3.adaptive.navigation)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.core)
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.sqlite)
    ksp(libs.room.compiler)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.exifinterface)
    implementation(libs.kotlinx.collections.immutable)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.concurrent.futures)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.coil.compose)
    implementation(libs.coil.svg)
    implementation(libs.coil.gif)
    implementation(libs.gau)

    testImplementation(libs.junit)
    testImplementation(libs.mockito.core)
    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    testImplementation(libs.koin.test)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

val generateCaptionStringsAssetTask =
    tasks.register<GenerateCaptionStringsAssetTask>("generateCaptionStringsAsset") {
        group = "build"
        description = "Generates the caption strings asset file."
    }

val generateChangelogAssetTask =
    tasks.register<GenerateChangelogAssetTask>("generateChangelogAsset") {
        group = "build"
        description = "Generates the changelog asset file."
        outputDir.set(layout.buildDirectory.dir("generated/changelogAssets/github"))
    }

val syncLegalAssetsTask = tasks.register<Copy>("syncLegalAssets") {
    group = "build"
    description = "Copies PRIVACY.md, TERMS_OF_USE.md, and LICENSE into generated app assets."
    from(rootProject.file("PRIVACY.md")) { rename { "privacy_policy.md" } }
    from(rootProject.file("TERMS_OF_USE.md")) { rename { "terms_of_use.md" } }
    from(rootProject.file("LICENSE")) { rename { "LICENSE.txt" } }
    into(layout.buildDirectory.dir("generated/legalAssets/legal"))
}

tasks.matching { it.name.startsWith("preBuild") }.configureEach {
    dependsOn(generateChangelogAssetTask)
    dependsOn(generateCaptionStringsAssetTask)
    dependsOn(syncLegalAssetsTask)
}