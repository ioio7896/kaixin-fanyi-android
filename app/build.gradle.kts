import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.kapt")
}

val modelFile = rootProject.file("Hy-MT2-1.8B-2Bit.gguf")
val modelLicense = rootProject.file("LICENSE-2Bit.txt")
val modelDir = layout.buildDirectory.dir("generated/hymtAssets")
val buildInstant = providers.gradleProperty("buildEpoch").orNull?.let { Instant.ofEpochSecond(it.toLong()) } ?: Instant.now()
val buildTimestamp = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
    .withZone(ZoneId.of("Asia/Shanghai"))
    .format(buildInstant)

val validateBundledModel by tasks.registering {
    group = "distribution"
    inputs.files(modelFile, modelLicense)
    val marker = layout.buildDirectory.file("checks/model.sha256")
    outputs.file(marker)
    doLast {
        check(modelFile.length() == 600_534_880L && modelLicense.length() > 0) { "Missing 2Bit model or license." }
        val digest = MessageDigest.getInstance("SHA-256")
        modelFile.inputStream().buffered().use { input ->
            val block = ByteArray(1024 * 1024)
            while (true) {
                val n = input.read(block)
                if (n < 0) break
                digest.update(block, 0, n)
            }
        }
        val value = digest.digest().joinToString("") { "%02x".format(it) }
        check(value == "dcc33bbae9b28d923c8c76a64f6157840841d26f8774f3dfd770d5fabeeb1cd7") {
            "Unexpected 2Bit model. This engine requires the original Q2_0C file."
        }
        marker.get().asFile.apply { parentFile.mkdirs(); writeText(value) }
    }
}

val stageModel by tasks.registering(Sync::class) {
    dependsOn(validateBundledModel)
    from(modelFile)
    from(modelLicense) { rename { "LICENSE.txt" } }
    from(rootProject.file("LICENSE")) { rename { "GPL-3.0-only.txt" } }
    into(modelDir)
}

android {
    namespace = "com.localtranslate.hymt2"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.localtranslate.hymt2"
        minSdk = 28
        targetSdk = 36
        versionCode = (buildInstant.epochSecond - 1_577_836_800L).toInt()
        versionName = buildTimestamp

        ndkVersion = "27.2.12479018"

        ndk {
            abiFilters += "arm64-v8a"
        }

        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++17", "-fexceptions", "-frtti")
                arguments += listOf(
                    "-DANDROID_STL=c++_shared",
                    "-DGGML_NATIVE=OFF",
                    "-DGGML_OPENMP=OFF",
                    "-DGGML_LLAMAFILE=OFF",
                    "-DLLAMA_OPENSSL=OFF",
                    "-DLLAMA_BUILD_TESTS=OFF",
                    "-DLLAMA_BUILD_EXAMPLES=OFF",
                    "-DLLAMA_BUILD_SERVER=OFF",
                )
            }
        }
    }

    // Opt-in for a locally installable optimized package using the existing development certificate.
    buildTypes.getByName("release") {
        if (providers.gradleProperty("localSigning").orNull == "true") {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    // The GGUF is stored directly in the APK so first use needs only one streamed copy.
    androidResources {
        noCompress += listOf("gguf", "bz2")
    }

    sourceSets.getByName("main").assets.srcDir(modelDir)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

tasks.named("preBuild").configure {
    dependsOn(stageModel)
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    implementation(
        files(
            "libs/commons-compress-1.27.1.jar",
            "libs/commons-io-2.16.1.jar",
            "libs/commons-lang3-3.16.0.jar",
            "libs/commons-codec-1.17.1.jar",
            "libs/sherpa-onnx-static-link-onnxruntime-1.13.4.aar",
        ),
    )
    kapt("androidx.room:room-compiler:2.7.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
    // Align the test/lint classpath with the app's cached AndroidX Core version.
    androidTestImplementation("androidx.core:core-ktx:1.13.1")
}

kapt {
    correctErrorTypes = true
}
