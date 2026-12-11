import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.file.Files
import java.util.Properties
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.paparazzi)
}

// Real Firebase backend only when the config is present; without it the app builds against the in-memory
// fake backend (see USE_FAKE_BACKEND below).
if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
}

// Version from git. The name is `git describe` of the latest `vX.Y.Z` tag ("0.1.0", "0.1.0-3-gabc1234"), plus
// "-dirty" when `git status` reports anything, untracked files included. The code is the commit count: it grows
// with every commit only while history stays linear, so a build of an older commit, or of a branch that was
// squashed or rebased to fewer commits, gets a lower code and Android refuses to install it over a newer one
// (uninstall first). Both need the full history with tags (CI: `fetch-depth: 0`); without it each falls back
// to a placeholder and the build warns why.
abstract class GitVersion : ValueSource<String, GitVersion.Params> {
    interface Params : ValueSourceParameters {
        val rootDir: DirectoryProperty
    }

    @get:Inject
    abstract val execOperations: ExecOperations

    /**
     * Three lines: the version name, the version code, and why any of the two is missing (each may be empty).
     * Never throws: a value source that fails is recorded as a failure by the configuration cache and breaks
     * the build, so a missing git binary must come out as a value, like any other reason to fall back.
     */
    override fun obtain(): String {
        val (name, code, problem) = describe()
        return "$name\n$code\n$problem"
    }

    private fun describe(): Triple<String, String, String> {
        val root = parameters.rootDir.get().asFile
        val topLevel = git("rev-parse", "--show-toplevel")
        if (topLevel.isEmpty()) return Triple("", "", "git is not available or this is not a git checkout")
        // A copy of the sources inside some other repository must not take that repository's tags and count.
        val ownRepository = runCatching { Files.isSameFile(File(topLevel).toPath(), root.toPath()) }.getOrDefault(false)
        if (!ownRepository) return Triple("", "", "the enclosing git repository ($topLevel) is not this project")
        if (git("rev-parse", "--is-shallow-repository") == "true") {
            return Triple("", "", "this is a shallow clone, fetch the full history with tags")
        }
        val code = git("rev-list", "--count", "HEAD")
        val tag = git("describe", "--tags", "--match", "v[0-9]*")
        if (tag.isEmpty()) return Triple("", code, "no vX.Y.Z tag is reachable from HEAD")
        val dirty = git("--no-optional-locks", "status", "--porcelain").isNotEmpty()
        return Triple(tag.removePrefix("v") + if (dirty) "-dirty" else "", code, "")
    }

    /** Trimmed stdout of a git command run in the root directory, or "" when it fails in any way. */
    private fun git(vararg args: String): String = try {
        val stdout = ByteArrayOutputStream()
        val result = execOperations.exec {
            commandLine("git", *args)
            workingDir = parameters.rootDir.get().asFile
            standardOutput = stdout
            errorOutput = OutputStream.nullOutputStream()
            isIgnoreExitValue = true
        }
        if (result.exitValue == 0) stdout.toString(Charsets.UTF_8).trim() else ""
    } catch (_: Exception) {
        ""
    }
}

val gitVersion = providers.of(GitVersion::class) { parameters.rootDir = layout.settingsDirectory }.get().split("\n")
val gitVersionName = gitVersion[0].ifEmpty { "0.0.0-dev" }
val gitVersionCode = gitVersion[1].toIntOrNull() ?: 1
if (gitVersion[2].isNotEmpty()) {
    logger.warn("Version falls back to $gitVersionName ($gitVersionCode): ${gitVersion[2]}.")
}

android {
    namespace = "dev.podhod.app"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "dev.podhod.app"
        minSdk = 26
        targetSdk = 35
        versionCode = gitVersionCode
        versionName = gitVersionName
        buildConfigField("boolean", "USE_FAKE_BACKEND", (!file("google-services.json").exists()).toString())
    }

    // Release signing key lives outside the repository. The properties file (storeFile, storePassword, keyAlias,
    // keyPassword) is found through the PODHOD_KEYSTORE_PROPERTIES environment variable, else at
    // ~/.config/podhod/keystore.properties. Without it the release build is left unsigned and the build warns.
    val keystoreProperties = (System.getenv("PODHOD_KEYSTORE_PROPERTIES")
        ?: "${System.getProperty("user.home")}/.config/podhod/keystore.properties").let(::File)
    val releaseSigning = if (keystoreProperties.isFile) {
        val props = Properties().apply { keystoreProperties.inputStream().use { load(it) } }
        signingConfigs.create("release") {
            storeFile = File(props.getProperty("storeFile"))
            storePassword = props.getProperty("storePassword")
            keyAlias = props.getProperty("keyAlias")
            keyPassword = props.getProperty("keyPassword")
        }
    } else {
        logger.warn("Release build is unsigned: no keystore properties at $keystoreProperties.")
        null
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = releaseSigning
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
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.play.services)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
