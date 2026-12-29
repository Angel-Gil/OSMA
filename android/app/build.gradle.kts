import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

val rustWorkspaceDir: File = rootProject.projectDir.parentFile
val ndkToolchainBin = File(
    "P:/tools/android-sdk/ndk/28.2.13676358/toolchains/llvm/prebuilt/windows-x86_64/bin"
)
val rustcExecutable = "C:/Users/AngelGil/.cargo/bin/rustc.exe"
val cargoExecutable = "C:/Users/AngelGil/.cargo/bin/cargo.exe"
val selfContainedDlltool =
    "C:/Users/AngelGil/.rustup/toolchains/stable-x86_64-pc-windows-gnu/lib/rustlib/x86_64-pc-windows-gnu/bin/self-contained/dlltool.exe"
val hostShimsSrcDir = layout.buildDirectory.dir("rust-host-shims/src")
val hostShimsBinDir = layout.buildDirectory.dir("rust-host-shims/bin")
val rustArm64Lib = File(rustWorkspaceDir, "target/aarch64-linux-android/release/libytm_ffi.so")
val uniffiOutputDir = layout.buildDirectory.dir("generated/source/uniffi/main/kotlin")

val prepareRustHostShims by tasks.registering {
    val srcDir = hostShimsSrcDir.get().asFile
    val binDir = hostShimsBinDir.get().asFile
    val asExe = File(binDir, "as.exe")
    val dlltoolExe = File(binDir, "dlltool.exe")
    val clangExePath = File(ndkToolchainBin, "clang.exe").absolutePath

    outputs.files(asExe, dlltoolExe)
    doLast {
        srcDir.mkdirs()
        binDir.mkdirs()
        val asSrc = File(srcDir, "as.rs")
        val dlltoolSrc = File(srcDir, "dlltool.rs")

        if (!asExe.isFile) {
            asSrc.writeText(
                """
                use std::process::{Command, exit};
                fn main() {
                    let mut target = "x86_64-w64-mingw32";
                    let mut output_file: Option<String> = None;
                    let mut input_files: Vec<String> = Vec::new();
                    let mut args = std::env::args().skip(1);
                    while let Some(arg) = args.next() {
                        match arg.as_str() {
                            "--64" => target = "x86_64-w64-mingw32",
                            "--32" => target = "i686-w64-mingw32",
                            "-o" => output_file = args.next(),
                            other if other.starts_with("-o") && other.len() > 2 => {
                                output_file = Some(other[2..].to_owned());
                            }
                            other if other.starts_with('-') => {}
                            other => input_files.push(other.to_owned()),
                        }
                    }
                    let mut command = Command::new(r"$clangExePath");
                    command.args(["-target", target, "-c", "-x", "assembler", "-Wno-everything"]);
                    if let Some(output) = output_file {
                        command.args(["-o", &output]);
                    }
                    command.args(&input_files);
                    exit(command.status().ok().and_then(|s| s.code()).unwrap_or(1));
                }
                """.trimIndent()
            )
            exec {
                commandLine(rustcExecutable, "-O", asSrc.absolutePath, "-o", asExe.absolutePath)
            }
        }

        if (!dlltoolExe.isFile) {
            dlltoolSrc.writeText(
                """
                use std::process::{Command, exit};
                fn main() {
                    let as_exe = std::env::current_exe()
                        .ok()
                        .and_then(|path| path.parent().map(|dir| dir.join("as.exe")))
                        .expect("as.exe sibling missing");
                    let status = Command::new(r"$selfContainedDlltool")
                        .arg("-S")
                        .arg(&as_exe)
                        .args(std::env::args_os().skip(1))
                        .status();
                    exit(status.ok().and_then(|s| s.code()).unwrap_or(1));
                }
                """.trimIndent()
            )
            exec {
                commandLine(rustcExecutable, "-O", dlltoolSrc.absolutePath, "-o", dlltoolExe.absolutePath)
            }
        }
    }
}

val buildRustArm64 by tasks.registering(Exec::class) {
    dependsOn(prepareRustHostShims)
    inputs.files(
        fileTree(File(rustWorkspaceDir, "crates")) {
            include("**/*.rs", "**/Cargo.toml")
        },
        File(rustWorkspaceDir, "Cargo.toml"),
        File(rustWorkspaceDir, "Cargo.lock")
    )
    outputs.files(rustArm64Lib, file("src/main/jniLibs/arm64-v8a/libytm_ffi.so"))
    workingDir = rustWorkspaceDir
    val currentPath = System.getenv("PATH").orEmpty()
    environment("PATH", "${hostShimsBinDir.get().asFile.absolutePath};$currentPath")
    environment("CC_aarch64_linux_android", File(ndkToolchainBin, "aarch64-linux-android26-clang.cmd").absolutePath)
    environment("AR_aarch64_linux_android", File(ndkToolchainBin, "llvm-ar.exe").absolutePath)
    environment(
        "CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER",
        File(ndkToolchainBin, "aarch64-linux-android26-clang.cmd").absolutePath
    )
    commandLine(
        cargoExecutable,
        "build",
        "-p", "ytm-ffi",
        "--release",
        "--target", "aarch64-linux-android"
    )
    doLast {
        val targetJniDir = file("src/main/jniLibs/arm64-v8a")
        targetJniDir.mkdirs()
        val packagedLib = File(targetJniDir, "libytm_ffi.so")
        rustArm64Lib.copyTo(packagedLib, overwrite = true)
        val llvmStrip = File(ndkToolchainBin, "llvm-strip.exe")
        if (llvmStrip.isFile) {
            exec {
                commandLine(llvmStrip.absolutePath, "--strip-unneeded", packagedLib.absolutePath)
            }
        }
    }
}

val generateUniFFIBindings by tasks.registering(Exec::class) {
    dependsOn(prepareRustHostShims, buildRustArm64)
    workingDir = rustWorkspaceDir
    val currentPath = System.getenv("PATH").orEmpty()
    environment("PATH", "${hostShimsBinDir.get().asFile.absolutePath};$currentPath")
    inputs.file(rustArm64Lib)
    outputs.dir(uniffiOutputDir)
    commandLine(
        cargoExecutable,
        "run",
        "-p", "uniffi-bindgen",
        "--",
        "generate",
        "--library", rustArm64Lib.absolutePath,
        "--language", "kotlin",
        "--out-dir", uniffiOutputDir.get().asFile.absolutePath,
        "--no-format"
    )
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.isFile) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.osma.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.osma.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "0.3.0"

        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        if (keystorePropertiesFile.isFile) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (keystorePropertiesFile.isFile) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = false
    }

    androidResources {
        localeFilters += listOf("es", "en")
    }

    sourceSets {
        getByName("main").java.srcDir(uniffiOutputDir)
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "DebugProbesKt.bin"
            excludes += "kotlin/**.kotlin_builtins"
        }
    }
}

tasks.named("preBuild") {
    dependsOn(generateUniFFIBindings)
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.database)
    implementation(libs.androidx.media3.datasource)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.session)

    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kyant.backdrop)

    // @aar obligatorio para empaquetar libjnidispatch.so en el APK.
    implementation("net.java.dev.jna:jna:5.15.0@aar")

    testImplementation(libs.junit)
}
