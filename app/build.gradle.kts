import java.net.URI
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.kotlin.serialization)
}

// CI sets these from the git tag (v1.2.3) and the workflow run number.
// Local builds use the defaults.
val appVersionName = (System.getenv("VERSION_NAME") ?: "0.1.0-dev").removePrefix("v")
val appVersionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()

// The release signing key is passed in by CI. Without it the release APK is unsigned.
val keystorePath: String? = System.getenv("ANDROID_KEYSTORE_PATH")

// Native speech recognition comes from sherpa-onnx's GitHub releases (not JitPack, which the
// cloud container can't reach). The files are downloaded during the build and never committed.
val sherpaOnnxVersion = "2.0.3"

val downloadSherpaOnnxAar = tasks.register<VerifiedDownload>("downloadSherpaOnnxAar") {
    url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$sherpaOnnxVersion/sherpa-onnx-$sherpaOnnxVersion.aar"
    sha256 = "4c766e2e74c9d33d595338c21fe3b305c73ba45d47e96a235675c33142a2ec50"
    fileName = "sherpa-onnx-$sherpaOnnxVersion.aar"
    outputDirectory = layout.buildDirectory.dir("downloads/sherpa-onnx")
}

// Silero VAD, which splits speech into phrases. It ships inside the APK as an asset.
val downloadVadModel = tasks.register<VerifiedDownload>("downloadVadModel") {
    url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx"
    sha256 = "9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6"
    fileName = "silero_vad.onnx"
    outputDirectory = layout.buildDirectory.dir("downloads/vad-assets")
}

android {
    namespace = "com.tttt.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.tttt.app"
        minSdk = 26
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        // The owner's phone is arm64; x86_64 is for the emulator. Other ABIs would only add
        // sherpa-onnx's native libraries (~25 MB each) to the APK.
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    // Logging (android.util.Log) in code under test does nothing instead of throwing.
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(downloadVadModel, VerifiedDownload::outputDirectory)
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(files(downloadSherpaOnnxAar.flatMap { it.outputFile }))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.core)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.commons.compress)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

/**
 * Downloads one file into [outputDirectory] and fails the build if its SHA-256 doesn't match.
 * The result is cacheable, so `clean` doesn't force a new download when the build cache is on.
 */
@CacheableTask
abstract class VerifiedDownload : DefaultTask() {
    @get:Input
    abstract val url: Property<String>

    @get:Input
    abstract val sha256: Property<String>

    @get:Input
    abstract val fileName: Property<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @get:Internal
    val outputFile: Provider<RegularFile>
        get() = outputDirectory.file(fileName)

    @TaskAction
    fun download() {
        val target = outputFile.get().asFile
        val partial = File(target.parentFile, "${target.name}.part")
        target.parentFile.mkdirs()

        logger.lifecycle("Downloading ${url.get()}")
        URI(url.get()).toURL().openStream().use { input ->
            partial.outputStream().use { output -> input.copyTo(output) }
        }

        val actual = sha256Of(partial)
        if (!actual.equals(sha256.get(), ignoreCase = true)) {
            partial.delete()
            throw GradleException("SHA-256 mismatch for ${url.get()}: expected ${sha256.get()}, got $actual")
        }
        target.delete()
        if (!partial.renameTo(target)) {
            throw GradleException("Could not move $partial to $target")
        }
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
