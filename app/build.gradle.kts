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

android {
    namespace = "com.example.simpleauthentication"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.simpleauthentication"
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField(
            "String",
            "USDA_API_KEY",
            "\"${localProps.getProperty("USDA_API_KEY", "DEMO_KEY").trim()}\""
        )
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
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
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}