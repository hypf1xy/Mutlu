import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

abstract class BuildRustJniTask : DefaultTask() {
    @get:Inject
    abstract val execOperations: ExecOperations

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val rustSrcDir: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val cargoToml: RegularFileProperty

    @get:Optional
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val cargoLock: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val cargoConfig: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val rustToolchain: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val buildScript: RegularFileProperty

    @get:Input
    abstract val rustProfile: Property<String>

    @get:Input
    abstract val abis: Property<String>

    @get:Input
    abstract val minSdkLevel: Property<Int>

    @get:Input
    abstract val ndkVersionPin: Property<String>

    @get:Input
    abstract val appVersionCode: Property<Int>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun run() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        out.mkdirs()

        val manifestDir = cargoToml.get().asFile.parentFile
        val script = buildScript.get().asFile

        execOperations.exec {
            commandLine("bash", script.absolutePath)
            workingDir(manifestDir.parentFile)
            environment.remove("RUSTFLAGS")
            environment.remove("CARGO_ENCODED_RUSTFLAGS")
            environment("RUST_PROFILE", rustProfile.get())
            environment("ABIS", abis.get())
            environment("OUT_DIR", out.absolutePath)
            environment("ANDROID_MIN_SDK", minSdkLevel.get().toString())
            environment("ANDROID_NDK_VERSION", ndkVersionPin.get())
            environment("MUTLU_VERSION_CODE", appVersionCode.get().toString())
        }
    }
}

val debugAbis: String = providers.gradleProperty("rustDebugAbis").orElse("arm64-v8a,x86_64").get()
val releaseAbis: String = providers.gradleProperty("rustReleaseAbis").orElse("arm64-v8a").get()

val ksPath = providers.environmentVariable("RELEASE_KEYSTORE_PATH").orNull
val ksPass = providers.environmentVariable("RELEASE_KEYSTORE_PASSWORD").orNull
val keyAliasEnv = providers.environmentVariable("RELEASE_KEY_ALIAS").orNull
val keyPass = providers.environmentVariable("RELEASE_KEY_PASSWORD").orNull
val hasReleaseSigning = !ksPath.isNullOrBlank() && !ksPass.isNullOrBlank() &&
    !keyAliasEnv.isNullOrBlank() && !keyPass.isNullOrBlank()
val useBaselineProfile = providers.gradleProperty("withBaselineProfile").orNull == "true"
if (useBaselineProfile) {
    apply(plugin = "androidx.baselineprofile")
}

android {
    namespace = "com.hafif.launcher"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    buildToolsVersion = libs.versions.buildTools.get()
    ndkVersion = libs.versions.ndk.get()

    defaultConfig {
        applicationId = "com.mutlu.launcher"
        minSdk = 29
        targetSdk = 37
        versionCode = 8
        versionName = "0.8.1"
    }

    flavorDimensions += "edition"
    productFlavors {
        create("offline") {
            dimension = "edition"
            isDefault = true
            applicationId = "com.mutlu.launcher"
        }
        create("extended") {
            dimension = "edition"
            applicationId = "com.mutlu.launcher.extended"
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("releaseEnv") {
                storeFile = file(ksPath!!)
                storePassword = ksPass
                keyAlias = keyAliasEnv
                keyPassword = keyPass
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            ndk {
                abiFilters += debugAbis.split(",").map(String::trim).filter(String::isNotEmpty)
            }
        }
        release {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("releaseEnv")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            ndk {
                abiFilters += releaseAbis.split(",").map(String::trim).filter(String::isNotEmpty)
            }
        }
        create("preview") {
            initWith(getByName("release"))
            applicationIdSuffix = ".preview"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
        create("fastPreview") {
            initWith(getByName("release"))
            applicationIdSuffix = ".fast"
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            isMinifyEnabled = false
            isShrinkResources = false
            matchingFallbacks += listOf("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = false
        resValues = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            excludes += setOf(
                "DebugProbesKt.bin",
                "/META-INF/{AL2.0,LGPL2.1}",
            )
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

val rootDirLayout = rootProject.layout.projectDirectory
val ndkPin = libs.versions.ndk

androidComponents {
    onVariants { variant ->
        val isRelease = variant.buildType != "debug"
        val profile = if (isRelease) "release" else "debug"
        val targetAbis = if (isRelease) releaseAbis else debugAbis
        val taskName = "buildRust${variant.name.replaceFirstChar(Char::uppercaseChar)}"

        val rustTask = tasks.register<BuildRustJniTask>(taskName) {
            rustSrcDir.set(rootDirLayout.dir("core/src"))
            cargoToml.set(rootDirLayout.file("core/Cargo.toml"))
            val lockFile = rootDirLayout.file("core/Cargo.lock")
            if (lockFile.asFile.exists()) {
                cargoLock.set(lockFile)
            }
            cargoConfig.set(rootDirLayout.file("core/.cargo/config.toml"))
            rustToolchain.set(rootDirLayout.file("core/rust-toolchain.toml"))
            buildScript.set(rootDirLayout.file("scripts/build-rust.sh"))
            rustProfile.set(profile)
            abis.set(targetAbis)
            minSdkLevel.set(29)
            ndkVersionPin.set(ndkPin)
            appVersionCode.set(android.defaultConfig.versionCode ?: 8)
            outputDir.set(layout.buildDirectory.dir("generated/rustJniLibs/${variant.name}"))
        }

        variant.sources.jniLibs?.addGeneratedSourceDirectory(
            rustTask,
            BuildRustJniTask::outputDir,
        )
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.compose.material3.adaptive)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    "extendedImplementation"(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit4)
    if (useBaselineProfile) {
        add("baselineProfile", project(":baselineprofile"))
    }
}
