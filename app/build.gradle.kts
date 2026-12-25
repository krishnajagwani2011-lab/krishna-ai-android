import groovy.json.JsonSlurper
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

val googleServicesFile = file("google-services.json")
var fbProjectId = ""
var fbApiKey = ""
var fbWebClientId = ""
if (googleServicesFile.exists()) {
    @Suppress("UNCHECKED_CAST")
    val parsed = JsonSlurper().parse(googleServicesFile) as Map<String, Any?>
    val projInfo = parsed["project_info"] as? Map<String, Any?>
    fbProjectId = projInfo?.get("project_id")?.toString().orEmpty()
    val clients = parsed["client"] as? List<Map<String, Any?>>
    val firstClient = clients?.firstOrNull()
    val apiKeys = firstClient?.get("api_key") as? List<Map<String, Any?>>
    fbApiKey = apiKeys?.firstOrNull()?.get("current_key")?.toString().orEmpty()
    val oauthClients = firstClient?.get("oauth_client") as? List<Map<String, Any?>>
    fbWebClientId = oauthClients?.firstOrNull { (it["client_type"] as? Number)?.toInt() == 3 }?.get("client_id")?.toString().orEmpty()
}

android {
    namespace = "com.krishna.ai"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.krishna.ai"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "4.4.0"

        resValue("string", "firebase_project_id", fbProjectId)
        resValue("string", "firebase_database_id", "krishna-ai-db")
        resValue("string", "firebase_api_key", fbApiKey)
        resValue("string", "google_web_client_id", fbWebClientId)

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        getByName("debug") {
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
        if (keystorePropsFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystorePropsFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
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
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        abortOnError = false
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("androidx.work:work-runtime-ktx:2.9.1") {
        exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib-jdk7")
        exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib-jdk8")
    }
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.google.android.gms:play-services-auth:21.2.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

configurations.all {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin" &&
            (requested.name == "kotlin-stdlib-jdk7" || requested.name == "kotlin-stdlib-jdk8")
        ) {
            useVersion("1.9.20")
            because("Matches cached stdlib-jdk artifacts and avoids Maven Central 429 on 1.8.0 POM.")
        }
    }
}
