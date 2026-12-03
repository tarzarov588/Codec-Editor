plugins {
id("com.android.library")
id("org.jetbrains.kotlin.android")
}

android {
namespace = "dev.coding.codec"
compileSdk = 37

defaultConfig {
    minSdk = 26
    consumerProguardFiles("consumer-rules.pro")
}

buildTypes {
    release {
        isMinifyEnabled = false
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

}

kotlin {
jvmToolchain(17)
}
