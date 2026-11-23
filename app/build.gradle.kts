import java.io.File
import java.util.Properties
import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.BuiltArtifactsLoader

abstract class ExportNamedApk : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val apkDirectory: DirectoryProperty

    @get:Internal
    abstract val artifactsLoader: Property<BuiltArtifactsLoader>

    @get:OutputFile
    abstract val destination: RegularFileProperty

    @TaskAction
    fun export() {
        val artifacts = requireNotNull(artifactsLoader.get().load(apkDirectory.get()))
        require(artifacts.elements.size == 1) { "Expected one universal APK" }
        val target = destination.get().asFile
        target.parentFile.mkdirs()
        File(artifacts.elements.single().outputFile).copyTo(target, overwrite = true)
        logger.lifecycle("APK: ${target.absolutePath}")
    }
}

plugins {
    alias(libs.plugins.ksp)
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val releaseSigningFile = rootProject.file(".android-local/release-signing.properties")
val releaseSigning = Properties().apply {
    if (releaseSigningFile.exists()) releaseSigningFile.inputStream().use { load(it) }
}

android {
    namespace = "com.hipeteam.autoledger"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.hipeteam.autoledger"
        minSdk = 33
        targetSdk = 37
        versionCode = 18
        versionName = "1.0.17"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (releaseSigningFile.exists()) {
                storeFile = rootProject.file(releaseSigning.getProperty("storeFile"))
                storePassword = releaseSigning.getProperty("storePassword")
                keyAlias = releaseSigning.getProperty("keyAlias")
                keyPassword = releaseSigning.getProperty("keyPassword")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            optimization {
                enable = true
            }
        }
    }
    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    sourceSets {
        getByName("test").kotlin.directories.add("src/sharedTest/java")
        getByName("androidTest").kotlin.directories.add("src/sharedTest/java")
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    bundle { language { enableSplit = false } }
}

tasks.matching { it.name == "validateSigningRelease" }.configureEach {
    val signingPropertiesPath = releaseSigningFile.absolutePath
    doFirst {
        check(File(signingPropertiesPath).exists()) {
            "Release signing is missing. Run python scripts/setup-release-signing.py first."
        }
    }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

// Unit and Android tests do not use KSP processors; disabling them saves CI build time and avoids headless worker issues.
tasks.matching { it.name.startsWith("ksp") && (it.name.contains("UnitTest") || it.name.contains("AndroidTest")) }.configureEach {
    enabled = false
}

androidComponents {
    onVariants(selector().all()) { variant ->
        val buildTypeSuffix = android.buildTypes.getByName(requireNotNull(variant.buildType)).versionNameSuffix.orEmpty()
        val version = variant.outputs.single().versionName.map {
            if (buildTypeSuffix.isEmpty()) it else it.removeSuffix(buildTypeSuffix)
        }
        val capitalized = variant.name.replaceFirstChar { it.uppercaseChar() }
        val apkName = version.map { "AutoLedger-v$it-${variant.buildType}.apk" }
        variant.outputs.single().outputFileName.set(apkName)
        val exportApk = tasks.register<ExportNamedApk>("export${capitalized}Apk") {
            apkDirectory.set(variant.artifacts.get(SingleArtifact.APK))
            artifactsLoader.set(variant.artifacts.getBuiltArtifactsLoader())
            destination.set(layout.buildDirectory.file(apkName.map {
                "outputs/distribution/apk/${variant.name}/$it"
            }))
        }
        tasks.matching { it.name == "assemble$capitalized" }.configureEach {
            finalizedBy(exportApk)
        }
        if (variant.buildType == "release") {
            val bundleName = version.map { "AutoLedger-v$it-release.aab" }.get()
            val exportBundle = tasks.register<Copy>("export${capitalized}Bundle") {
                from(variant.artifacts.get(SingleArtifact.BUNDLE))
                into(layout.buildDirectory.dir("outputs/distribution/bundle/${variant.name}"))
                rename { bundleName }
                doLast { logger.lifecycle("AAB: ${destinationDir.resolve(bundleName).absolutePath}") }
            }
            tasks.matching { it.name == "bundle$capitalized" }.configureEach {
                finalizedBy(exportBundle)
            }
        }
    }
}

dependencies {
    implementation(libs.sqlcipher)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
// Resolve simulated Android through Gradle, so test workers can run without network access.
val robolectricSdk = configurations.create("robolectricSdk")
dependencies { add(robolectricSdk.name, libs.robolectric.sdk33) }
val prepareRobolectricSdk = tasks.register<Copy>("prepareRobolectricSdk") {
    from(robolectricSdk)
    into(layout.buildDirectory.dir("robolectric-sdk"))
}
tasks.withType<Test>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    dependsOn(prepareRobolectricSdk)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("robolectric-sdk").get().asFile.absolutePath)
}
