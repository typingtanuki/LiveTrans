plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.detekt)
}

kotlin {
    androidTarget()
    jvmToolchain(21)

    sourceSets {
        commonMain.dependencies {
            implementation(libs.coroutines.core)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
        }
        androidMain.dependencies {
            implementation(libs.activity.compose)
            implementation(libs.litertlm.android)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

android {
    namespace = "org.livetrans"
    compileSdk = 37

    defaultConfig {
        applicationId = "org.livetrans"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
    }

    ndkVersion = "30.0.16248370"

    lint {
        abortOnError = true
        warningsAsErrors = true
        checkReleaseBuilds = true
        baseline = file("lint-baseline.xml")
    }
}

detekt {
    buildUponDefaultConfig = true
    allRules = true
    config.setFrom(files("$rootDir/config/detekt.yml"))
    source.setFrom(files("src/commonMain/kotlin", "src/androidMain/kotlin", "src/commonTest/kotlin"))
}

val nativeBuildDir = layout.buildDirectory.dir("native")
val generatedNativeJni = layout.buildDirectory.dir("generated/jniLibs")
val nativeProjectDir = rootProject.file("native/tinyasr-jni")
val hostTag = when {
    System.getProperty("os.name").startsWith("Linux", ignoreCase = true) -> "linux-x86_64"
    System.getProperty("os.name").startsWith("Mac", ignoreCase = true) && System.getProperty("os.arch") == "aarch64" -> "darwin-arm64"
    System.getProperty("os.name").startsWith("Mac", ignoreCase = true) -> "darwin-x86_64"
    System.getProperty("os.name").startsWith("Windows", ignoreCase = true) -> "windows-x86_64"
    else -> error("Unsupported Android NDK host: ${System.getProperty("os.name")} ${System.getProperty("os.arch")}")
}
val ndkBin = android.ndkDirectory.resolve("toolchains/llvm/prebuilt/$hostTag/bin")
val windowsHost = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
val nativeTargets = mapOf(
    "arm64-v8a" to ("aarch64-linux-android" to "aarch64-linux-android21-clang"),
    "x86_64" to ("x86_64-linux-android" to "x86_64-linux-android21-clang"),
)
val nativeTasks = nativeTargets.map { (abi, target) ->
    val (rustTarget, linker) = target
    val outputFile = generatedNativeJni.map { it.file("$abi/liblivetrans_native.so") }
    tasks.register<Exec>("buildTinyAsrNative${abi.replace("-", "")}") {
        group = "build"
        description = "Builds the pinned tinyasr/tinylid JNI runtime for $abi."
        inputs.files(fileTree(nativeProjectDir) { include("Cargo.toml", "Cargo.lock", "src/**") })
        outputs.file(outputFile)
        workingDir = nativeProjectDir
        val linkerName = if (windowsHost) "$linker.cmd" else linker
        environment("CARGO_TARGET_${rustTarget.replace("-", "_").uppercase()}_LINKER", ndkBin.resolve(linkerName).absolutePath)
        commandLine(
            "cargo",
            "build",
            "--locked",
            "--release",
            "--target",
            rustTarget,
            "--target-dir",
            nativeBuildDir.get().asFile.absolutePath,
        )
        doLast {
            val library = nativeBuildDir.get().file("$rustTarget/release/liblivetrans_native.so").asFile
            val destination = outputFile.get().asFile
            destination.parentFile.mkdirs()
            library.copyTo(destination, overwrite = true)
        }
    }
}
android.sourceSets.getByName("main").jniLibs.srcDir(generatedNativeJni)
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("JniLibFolders") }.configureEach {
    dependsOn(nativeTasks)
}
