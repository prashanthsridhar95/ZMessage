plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

// Optional watch support: -PwithWear=true compiles the Wear OS Data Layer link (needs play-services-wearable).
val withWear = providers.gradleProperty("withWear").orNull == "true"

// Compose compiler: every composable may skip when its inputs are equal, and the :domain models (immutable data
// classes in another module, which the compiler cannot see into) count as stable. Without this, a single new state
// object recomposes every card on the screen.
composeCompiler {
    enableStrongSkippingMode = true
    stabilityConfigurationFile = layout.projectDirectory.file("compose_compiler_config.txt")
}

android {
    namespace = "com.zyke.message"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.zyke.message"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The suite is three apps built from this one module (docs/SUITE.md): each flavor has its own application id, launcher icons and
    // manifest (src/<flavor>/AndroidManifest.xml removes what the app does not hold; FlavorPolicyTest keeps the three in step). They
    // share one signing key, which is what lets them open each other's link door (a "signature" permission). `messages` keeps the
    // original id, so an installed copy updates in place. The ids are SuitePackages in :domain.
    flavorDimensions += "app"
    productFlavors {
        create("messages") {
            dimension = "app"
            applicationId = "com.zyke.message"
        }
        create("phone") {
            dimension = "app"
            applicationId = "com.zyke.phone"
        }
        create("contacts") {
            dimension = "app"
            applicationId = "com.zyke.contacts"
        }
        create("calendar") {
            dimension = "app"
            applicationId = "com.zyke.calendar"
        }
    }

    // Release signing comes from the environment (CI secrets); without it the build is unsigned.
    signingConfigs {
        // One debug key shared by every build, CI and local alike. Without it each machine signs with its own key and
        // Android refuses to update an installed build with one signed by another. It protects nothing: debug only.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        System.getenv("RELEASE_KEYSTORE_PATH")?.let { keystore ->
            create("release") {
                storeFile = file(keystore)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // The release key when CI has it; otherwise the shared debug key, so the shrunk builds (R8 drops the code and resources
            // an app never reaches, which is what makes each app carry only its own screens) install and update over a debug build.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
        // The ML Kit GenAI library may be built with a newer Kotlin than this project's compiler reads; this lets the compiler open its
        // metadata anyway (the code it generates is the same). Remove it when the project's Kotlin catches up.
        freeCompilerArgs += "-Xskip-metadata-version-check"
    }
    sourceSets.getByName("main").java.srcDir(if (withWear) "src/wearOn/java" else "src/wearOff/java")
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests {
            // Screen renders (app/src/test/.../screens) need the app's resources; they run only with -PzykeScreens=true.
            isIncludeAndroidResources = true
            all {
                val screens = providers.gradleProperty("zykeScreens").orNull ?: "false"
                it.systemProperty("zyke.screens", screens)
                // Robolectric fetches its Android jar before a test can skip itself, so the renders stay out of ordinary runs.
                if (screens != "true") it.filter.excludeTestsMatching("com.zyke.message.screens.*")
            }
        }
    }
    lint {
        // Reports are uploaded by CI. Flip abortOnError once the first run is clean.
        abortOnError = false
        checkDependencies = true
        htmlReport = true
        sarifReport = true
    }
}

dependencies {
    implementation(project(":domain"))
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    // Optional backup to the person's own Google Drive private app folder: only the sign-in/consent step (Authorization API).
    implementation(libs.play.services.auth)
    // On-device AI (optional, off by default): ML Kit GenAI Prompt API, which asks Gemini Nano in the phone's AI Core service. minSdk 26.
    // Used from one file only (data/ai/GeminiNanoEngine.kt; AiPolicyTest). Ships its own consumer R8 rules; none are added here.
    implementation(libs.mlkit.genai.prompt)
    if (withWear) implementation("com.google.android.gms:play-services-wearable:18.2.0")
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // Screen renders for design review (screens/ScreenRenders.kt): drawn on the build machine, saved as pictures.
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}