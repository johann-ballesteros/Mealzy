import java.io.StringReader
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.gms.google.services)
}

// Read local.properties through Gradle's providers so the configuration cache
// notices when the file changes.
val localProps = Properties().apply {
    val text = providers.fileContents(
        rootProject.layout.projectDirectory.file("local.properties")
    ).asText
    if (text.isPresent) load(StringReader(text.get()))
}

// Release builds are signed when these are set (see .github/workflows/release.yml).
fun env(name: String): String? = providers.environmentVariable(name).orNull?.takeIf { it.isNotBlank() }
val keystorePath = env("MEALZY_KEYSTORE_FILE")

android {
    namespace = "com.mealzy.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.mealzy.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "2.0.0"

        buildConfigField(
            "String",
            "USDA_API_KEY",
            "\"${(env("USDA_API_KEY") ?: localProps.getProperty("USDA_API_KEY", "DEMO_KEY")).trim()}\""
        )
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = env("MEALZY_KEYSTORE_PASSWORD")
                keyAlias = env("MEALZY_KEY_ALIAS")
                keyPassword = env("MEALZY_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Shrinks the code and drops unused resources (R8).
            optimization {
                enable = true
            }
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.material)
    testImplementation(libs.json) // the Android stubs of org.json throw in unit tests
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
}

// FirestoreRulesLimitsTest reads the rules, so changing them must rerun the unit tests.
tasks.withType<Test>().configureEach {
    inputs.file(rootProject.file("firebase/firestore.rules"))
}
