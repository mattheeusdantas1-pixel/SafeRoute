import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21"
    id("com.google.gms.google-services")
    // KSP: o Room usa ele para gerar o código do banco na hora de compilar
    id("com.google.devtools.ksp") version "2.3.4"
    // Tem que ser o último plugin da lista
    id("com.google.android.libraries.mapsplatform.secrets-gradle-plugin")
}

android {
    namespace = "com.example.saferoute"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.saferoute"
        minSdk = 25
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // A chave da WeatherAPI vem do local.properties, que não vai para o Git
        val props = Properties()
        val arquivoChaves = rootProject.file("local.properties")
        if (arquivoChaves.exists()) {
            arquivoChaves.inputStream().use { props.load(it) }
        }
        buildConfigField(
            "String",
            "WEATHER_API_KEY",
            props.getProperty("WEATHER_API_KEY") ?: "\"\""
        )
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        // 21 porque o Room (com o KSP) pede Java 21 ou mais. Antes era 17, por causa da biblioteca do mapa
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation("androidx.navigation:navigation-compose:2.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    // Prática 12: collectAsStateWithLifecycle, para a tela ler os flows
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")

    // Prática 04: Google Maps
    implementation("com.google.android.gms:play-services-maps:20.0.0")
    implementation("com.google.android.gms:play-services-location:21.4.0")
    // Deixa usar await() nas respostas do Google, como a da localização
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")
    implementation("com.google.maps.android:maps-compose:9.0.0")

    // Prática 05: Firebase Auth
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")

    // Prática 06: Firestore
    implementation("com.google.firebase:firebase-firestore")

    // Prática 07: Retrofit
    implementation("com.squareup.retrofit2:retrofit:3.0.0")
    implementation("com.squareup.retrofit2:converter-gson:3.0.0")

    // Prática 09: imagens da rede
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Prática 10: trabalho em background (lembrete do trajeto) e notificação
    implementation("androidx.work:work-runtime-ktx:2.12.0")

    // Prática 11: banco de dados local (Room)
    val room_version = "2.8.4"
    implementation("androidx.room:room-runtime:$room_version")
    implementation("androidx.room:room-ktx:$room_version")
    // ksp (e não implementation): o compilador do Room só é usado na hora de compilar
    ksp("androidx.room:room-compiler:$room_version")

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}