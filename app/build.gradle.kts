plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.android)
}

android {
  namespace = "com.auratv.browser"
  compileSdk = 34

  defaultConfig {
    applicationId = "com.auratv.browser"
    minSdk = 26
    targetSdk = 34
    versionCode = 7
    versionName = "1.3.0"

    buildConfigField(
      "String",
      "DEFAULT_UPDATE_URL",
      "\"https://raw.githubusercontent.com/badrinath8/Bit-Browser/main/version.json\""
    )
  }

  signingConfigs {
    create("release") {
      storeFile = file("../keystore/auratv-release.jks")
      storePassword = "auratv1234"
      keyAlias = "auratv"
      keyPassword = "auratv1234"
    }
  }

  buildTypes {
    debug {
      signingConfig = signingConfigs.getByName("release")
    }
    release {
      signingConfig = signingConfigs.getByName("release")
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = false
    aidl = false
    buildConfig = true
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }

  kotlinOptions {
    jvmTarget = "17"
  }

  lint {
    checkReleaseBuilds = false
  }
}

dependencies {
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.appcompat)
  implementation(libs.google.material)
  implementation(libs.androidx.constraintlayout)
  implementation(libs.androidx.recyclerview)
  implementation(libs.kotlinx.coroutines.android)
}

configurations.all {
  resolutionStrategy.eachDependency {
    if (requested.group == "androidx.lifecycle") {
      useVersion("2.7.0")
    }
  }
}
