import java.net.HttpURLConnection
import java.net.URL

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.example.kanjiwidget"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.kanjiwidget"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "0.5"
    }

    // Immer derselbe Schlüssel -> neue Versionen lassen sich über die alte installieren
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            storeType = "pkcs12"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
}

// ---------- Schriftarten beim Bauen laden (Google Fonts, Open Font License) ----------
val fontDir = layout.projectDirectory.dir("src/main/assets/fonts").asFile

val downloadFonts by tasks.registering {
    doLast {
        val base = "https://raw.githubusercontent.com/google/fonts/main/ofl"
        val fonts = mapOf(
            "sans.ttf" to listOf(
                "$base/zenkakugothicnew/ZenKakuGothicNew-Regular.ttf",
                "$base/mplus1p/MPLUS1p-Regular.ttf"
            ),
            "serif.ttf" to listOf(
                "$base/shipporimincho/ShipporiMincho-Regular.ttf",
                "$base/sawarabimincho/SawarabiMincho-Regular.ttf"
            ),
            "traditional.ttf" to listOf(
                "$base/yujisyuku/YujiSyuku-Regular.ttf",
                "$base/yujimai/YujiMai-Regular.ttf",
                "$base/yujiboku/YujiBoku-Regular.ttf"
            )
        )
        fontDir.mkdirs()
        for ((name, urls) in fonts) {
            val target = File(fontDir, name)
            if (target.exists() && target.length() > 100_000) continue
            var ok = false
            for (u in urls) {
                try {
                    val conn = URL(u).openConnection() as HttpURLConnection
                    conn.connectTimeout = 20_000
                    conn.readTimeout = 120_000
                    conn.instanceFollowRedirects = true
                    conn.inputStream.use { input ->
                        target.outputStream().use { out -> input.copyTo(out) }
                    }
                    if (target.length() > 100_000) {
                        println("Schrift $name geladen von $u")
                        ok = true
                        break
                    }
                } catch (e: Exception) {
                    println("Schrift $name: Fehler bei $u: ${e.message}")
                }
            }
            if (!ok) {
                target.delete()
                println("WARNUNG: Schrift $name konnte nicht geladen werden")
            }
        }
    }
}

tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(downloadFonts) }
