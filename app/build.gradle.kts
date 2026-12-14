plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// CI stamps every build with its run number as the versionCode, so each APK
// installs over the previous one as an update. The versionName shown to people
// is worked out by the workflow (1.0.X on main, 1.0.X-RUN on other branches).
// Local builds stay at 1.
val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
val buildVersionName = System.getenv("VERSION_NAME") ?: "0-local"

// The repo is public, so the signing key isn't in it. CI decodes the
// SIGNING_KEYSTORE_BASE64 secret to this path and passes SIGNING_PASSWORD; a
// build without them (local, or a fork) falls back to the debug key, which
// installs fine but won't update an APK signed with the real one.
val sideloadKeystore = rootProject.file("signing/sideload.keystore")
val signingPassword: String? = System.getenv("SIGNING_PASSWORD")

// Robolectric fetches its Android runtime (a 240 MB jar) from Maven Central by
// itself, into ~/.m2, when the tests start: on every CI run, since nothing
// caches ~/.m2, and often refused with 429 Too Many Requests. Resolving it as
// a Gradle dependency puts it in Gradle's cache (which CI keeps) and through
// the same repositories as everything else; the tests then run offline.
val robolectricRuntime: Configuration = configurations.create("robolectricRuntime")
val robolectricJarsDir = layout.buildDirectory.dir("robolectric-jars")
val robolectricJars = tasks.register<Sync>("robolectricJars") {
    from(robolectricRuntime)
    into(robolectricJarsDir)
}

// Push notifications (notify/Push.kt) come through Firebase Cloud Messaging,
// configured by the Firebase project's google-services.json: committed at
// app/google-services.json, or written there by CI from the
// GOOGLE_SERVICES_JSON secret. Its values aren't secret (they ship inside
// every APK). Rather than the Google Services Gradle plugin, which would fail
// every build without the file, this reads the few values Firebase needs into
// the string resources that plugin would have written. Without the file the
// app builds as before and falls back to checking every couple of hours.
//
// Each build type takes the file's client for its own application id
// (fyi.mergers.app.dev for the dev copy), falling back to fyi.mergers.app's,
// then to the first: a client only appears once that id is added as an
// Android app in the Firebase project.
val appId = "fyi.mergers.app"
fun firebaseConfigFor(applicationId: String): Map<String, String> = rootProject.file("app/google-services.json")
    .takeIf { it.isFile }
    ?.let { file ->
        val json = groovy.json.JsonSlurper().parse(file) as Map<*, *>
        val project = json["project_info"] as Map<*, *>
        val clients = (json["client"] as List<*>).map { it as Map<*, *> }
        fun packageOf(c: Map<*, *>) =
            ((c["client_info"] as Map<*, *>)["android_client_info"] as Map<*, *>)["package_name"]
        val client = clients.firstOrNull { packageOf(it) == applicationId }
            ?: clients.firstOrNull { packageOf(it) == appId }
            ?: clients.first()
        val apiKey = ((client["api_key"] as List<*>).first() as Map<*, *>)["current_key"] as String
        buildMap {
            put("google_app_id", (client["client_info"] as Map<*, *>)["mobilesdk_app_id"] as String)
            put("gcm_defaultSenderId", project["project_number"] as String)
            put("project_id", project["project_id"] as String)
            put("google_api_key", apiKey)
            (project["storage_bucket"] as String?)?.let { put("google_storage_bucket", it) }
        }
    }
    .orEmpty()

android {
    namespace = appId
    compileSdk = 37
    // For the native debug symbols in the Play bundle (debugSymbolLevel,
    // below): without an NDK, AGP quietly leaves them out. The build
    // workflow installs this version when the runner hasn't got it.
    ndkVersion = "30.0.16248370"

    defaultConfig {
        applicationId = appId
        // Android 12 (API 31) and later: the Coming up widget's list
        // (RemoteCollectionItems) and the app's own light/dark setting
        // (UiModeManager.setApplicationNightMode) start there. Anything newer is
        // checked for in code, and lint fails the release build if it isn't.
        minSdk = 31
        targetSdk = 37
        versionCode = buildNumber
        versionName = buildVersionName
    }

    signingConfigs {
        if (sideloadKeystore.exists() && signingPassword != null) {
            create("sideload") {
                storeFile = sideloadKeystore
                storePassword = signingPassword
                keyAlias = "mergers"
                keyPassword = signingPassword
            }
        }
    }

    buildTypes {
        val signing = signingConfigs.findByName("sideload") ?: signingConfigs.getByName("debug")
        debug {
            signingConfig = signing
            applicationIdSuffix = ".debug"
            firebaseConfigFor("$appId.debug").forEach { (name, value) -> resValue("string", name, value) }
        }
        // What Google Play gets, as the bundle (bundleRelease): fyi.mergers.app.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signing
            firebaseConfigFor(appId).forEach { (name, value) -> resValue("string", name, value) }
            // The AndroidX native libraries' symbols go in the bundle
            // (BUNDLE-METADATA/com.android.tools.build.debugsymbols), so Play
            // can read a native crash and doesn't warn that they're missing.
            ndk { debugSymbolLevel = "SYMBOL_TABLE" }
        }
        // The sideloaded APK from GitHub (assembleDev): the release build under
        // its own id, so it installs beside the Play copy. src/dev/res names it
        // "mergers.fyi dev" and gives it a red, upside-down launcher icon.
        create("dev") {
            initWith(getByName("release"))
            applicationIdSuffix = ".dev"
            firebaseConfigFor("$appId.dev").forEach { (name, value) -> resValue("string", name, value) }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        // minSdk is below compileSdk, so a call to anything newer has to be
        // checked for (Build.VERSION.SDK_INT) or it crashes older phones.
        // Fatal, so the release build's lint check fails on one.
        fatal += "NewApi"
    }

    buildFeatures {
        compose = true
        // The Firebase config (google-services.json) arrives as resValues.
        resValues = true
    }

    packaging {
        // Two AndroidX native libraries AGP can't strip without an NDK; they
        // ship as they come either way, so don't try (or warn about it).
        jniLibs.keepDebugSymbols += setOf(
            "**/libandroidx.graphics.path.so",
            "**/libdatastore_shared_counter.so",
        )
    }

    testOptions {
        // Robolectric needs the merged resources.
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // Robolectric's Android sandbox reaches into JDK internals.
            it.dependsOn(robolectricJars)
            it.systemProperty("robolectric.offline", "true")
            // The app's singletons (Graph) outlive one Application, so each
            // class that drives the app (AppTest, AdaptiveTest) gets its own JVM.
            it.forkEvery = 1
            it.systemProperty("robolectric.dependency.dir", robolectricJarsDir.get().asFile.path)
            it.jvmArgs(
                "--add-exports=java.base/jdk.internal.access=ALL-UNNAMED",
                "--add-opens=java.base/java.io=ALL-UNNAMED",
            )
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.browser)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    robolectricRuntime(libs.robolectric.android.all)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    // Newer than the Compose test library pulls in: 3.5 can't idle on Android 17.
    testImplementation(libs.androidx.test.espresso.core)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.work.testing)
}
