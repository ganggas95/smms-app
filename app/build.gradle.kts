import java.util.Properties
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.testing.Test

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Release signing is supplied locally through keystore.properties (git-ignored). Without the
// file the release build still runs but produces an unsigned APK, which cannot be sideloaded.
val releaseKeystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.isFile) {
        file.inputStream().use { load(it) }
    }
}
val releaseSigningKeys = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
val hasReleaseSigning = releaseSigningKeys.all {
    !releaseKeystoreProperties.getProperty(it).isNullOrBlank()
}
if (!hasReleaseSigning) {
    logger.warn(
        "keystore.properties is missing: the release APK will be UNSIGNED and cannot be " +
            "installed on a device. See docs/PRE_PRODUCTION.md.",
    )
}

android {
    namespace = "com.alhikmah.smms"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.alhikmah.smms"
        minSdk = 28
        targetSdk = 37
        versionCode = 14
        versionName = "1.4.0-pre"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("int", "DEFAULT_SERVER_PORT", "8080")
        buildConfigField("String", "DEFAULT_TIMEZONE", "\"Asia/Makassar\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseKeystoreProperties.getProperty("storeFile"))
                storePassword = releaseKeystoreProperties.getProperty("storePassword")
                keyAlias = releaseKeystoreProperties.getProperty("keyAlias")
                keyPassword = releaseKeystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            optimization {
                enable = true
            }
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/INDEX.LIST"
            excludes += "/META-INF/DEPENDENCIES"
            excludes += "/META-INF/LICENSE*"
            excludes += "/META-INF/NOTICE*"
            excludes += "/META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        }
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xjvm-default=all")
    }
}

ksp {
    arg("room.schemaLocation", file("schemas").absolutePath)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.tv.material)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.server.default.headers)
    implementation(libs.ktor.server.compression)
    implementation(libs.ktor.serialization.kotlinx.json)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.exoplayer.dash)
    implementation(libs.androidx.media3.ui)
    implementation(libs.zxing.core)
    implementation(libs.slf4j.simple)
    implementation(libs.bcrypt)

    testImplementation(libs.kotlin.test.junit5)
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.kotlin.test.junit)
    androidTestImplementation(libs.junit4)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// ---------------------------------------------------------------------------
// Dashboard web build and asset packaging
// ---------------------------------------------------------------------------
val dashboardProjectDir = rootProject.layout.projectDirectory.dir("dashboard-web")
val dashboardNodeModules = dashboardProjectDir.dir("node_modules")
val dashboardDist = dashboardProjectDir.dir("dist")
val dashboardAssets = layout.projectDirectory.dir("src/main/assets/dashboard")
val skipDashboard = providers.gradleProperty("skipDashboard")
    .orElse("false")
    .map(String::toBoolean)

fun resolvePnpmBin(): File? {
    val pathDirs = System.getenv("PATH").orEmpty()
        .split(File.pathSeparator)
        .filter { it.isNotBlank() }
        .map { File(it) }
    val home = File(System.getProperty("user.home"))
    val nvmDirs = File(home, ".nvm/versions/node")
        .listFiles { file -> file.isDirectory }
        ?.sortedByDescending { it.name }
        ?.map { File(it, "bin") }
        .orEmpty()
    val commonDirs = listOf(
        File(home, ".local/share/pnpm"),
        File(home, "Library/pnpm"),
        File("/opt/homebrew/bin"),
        File("/usr/local/bin"),
    )
    return (pathDirs + nvmDirs + commonDirs)
        .map { File(it, "pnpm") }
        .firstOrNull { it.isFile && it.canExecute() }
}

val resolvedPnpm = resolvePnpmBin()
val pnpmExecutable = resolvedPnpm?.absolutePath ?: "pnpm"
val pnpmPathEnv = listOfNotNull(
    resolvedPnpm?.parentFile?.absolutePath,
    System.getenv("PATH"),
).joinToString(File.pathSeparator)

val pnpmInstall = tasks.register<Exec>("pnpmInstall") {
    group = "dashboard"
    description = "Install dashboard-web dependencies with pnpm."
    workingDir = dashboardProjectDir.asFile
    environment("PATH", pnpmPathEnv)
    commandLine(pnpmExecutable, "install", "--frozen-lockfile")
    inputs.file(dashboardProjectDir.file("package.json"))
    inputs.file(dashboardProjectDir.file("pnpm-lock.yaml"))
    inputs.file(dashboardProjectDir.file("pnpm-workspace.yaml"))
    outputs.dir(dashboardNodeModules)
    enabled = !skipDashboard.get()
}

val pnpmBuild = tasks.register<Exec>("pnpmBuild") {
    group = "dashboard"
    description = "Build the React dashboard with Vite."
    dependsOn(pnpmInstall)
    workingDir = dashboardProjectDir.asFile
    environment("PATH", pnpmPathEnv)
    commandLine(pnpmExecutable, "run", "build")
    inputs.dir(dashboardProjectDir.dir("src"))
    inputs.dir(dashboardProjectDir.dir("public"))
    inputs.file(dashboardProjectDir.file("index.html"))
    inputs.file(dashboardProjectDir.file("package.json"))
    inputs.file(dashboardProjectDir.file("vite.config.ts"))
    inputs.file(dashboardProjectDir.file("tsconfig.json"))
    inputs.file(dashboardProjectDir.file("pnpm-lock.yaml"))
    outputs.dir(dashboardDist)
    enabled = !skipDashboard.get()
}

val copyDashboardAssets = tasks.register<org.gradle.api.tasks.Sync>("copyDashboardAssets") {
    group = "dashboard"
    description = "Sync the built dashboard into the app assets."
    dependsOn(pnpmBuild)
    from(dashboardDist)
    into(dashboardAssets)
    enabled = !skipDashboard.get()
}

tasks.named("preBuild") {
    dependsOn(copyDashboardAssets)
}
