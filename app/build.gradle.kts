import java.security.SecureRandom
import java.util.Base64
import java.time.LocalDate
import java.time.ZoneId

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Versionsnummern kommen aus dem CI (GitHub Actions run_number), lokal gibt es Standardwerte.
val ciVersionCode = providers.environmentVariable("VERSION_CODE").orNull?.toIntOrNull() ?: 1
val ciVersionName = providers.environmentVariable("VERSION_NAME").orNull ?: "1.0.0-dev"
val updateRepo = providers.environmentVariable("GITHUB_REPOSITORY").orNull
    ?: providers.gradleProperty("updateRepo").orNull
    ?: ""
val keystoreFile = providers.environmentVariable("KEYSTORE_FILE").orNull
// Optionale E-Mail für Meldungen von KI-Inhalten (Play-Store-Pflicht). In gradle.properties: reportEmail=…
val reportEmail = providers.gradleProperty("reportEmail").orNull ?: ""
// Vorausgefüllter Google-Formular-Link für Meldungen direkt aus der App (Felder: Grund, Details, Art, Version, Ausschnitt)
val reportForm = providers.gradleProperty("reportForm").orNull ?: ""
// Testversion: Ablaufdatum und Prüfsummen der Zugangscodes
val betaExpiresMillis = LocalDate.parse(providers.gradleProperty("betaExpires").orNull ?: "2026-12-05")
    .atTime(23, 59, 59).atZone(ZoneId.of("Europe/Berlin")).toInstant().toEpochMilli()
val betaCodeHashes = providers.gradleProperty("betaCodeHashes").orNull ?: ""
val betaKeyBlobs = providers.gradleProperty("betaKeyBlobs").orNull ?: ""
// Black-Forest-Labs-Schlüssel der Testversion, ebenfalls je Zugangscode verschlüsselt (optional)
val betaBflBlobs = providers.gradleProperty("betaBflBlobs").orNull ?: ""
// Play-Version: Tester können sich bis zu diesem Datum per Zugangscode freischalten (gemeinsamer Test-Schlüssel)
val playCodeExpiresMillis = LocalDate.parse(providers.gradleProperty("playCodeExpires").orNull ?: "2027-01-31")
    .atTime(23, 59, 59).atZone(ZoneId.of("Europe/Berlin")).toInstant().toEpochMilli()
// Play-Test: Test-Schlüssel automatisch freischalten (ohne Code-Eingabe), solange CODE_EXPIRES nicht erreicht ist.
// Der Code steht NICHT im Repository: er kommt beim Build aus dem GitHub-Secret PLAY_AUTO_CODE.
val playAutoCode = providers.environmentVariable("PLAY_AUTO_CODE").orNull?.trim() ?: ""
// Schlüsselwechsel ohne Klartext im Repository: Der neue Mistral-Test-Schlüssel kommt beim Build aus dem
// GitHub-Secret MISTRAL_TEST_KEY und wird hier mit dem Freischalt-Code verschlüsselt (PBKDF2 + AES-GCM, wie die übrigen Blobs).
// Hat Vorrang vor den älteren Blobs in gradle.properties. Ohne Secret: leer, alles wie bisher.
val rotatedKeyBlob: String = run {
    val key = providers.environmentVariable("MISTRAL_TEST_KEY").orNull?.trim().orEmpty()
    if (key.isEmpty() || !Regex("^KIG-[A-Z0-9]{4}-[A-Z0-9]{4}$").matches(playAutoCode)) "" else {
        val spec = javax.crypto.spec.PBEKeySpec(playAutoCode.toCharArray(), "kigenc-beta-key-v1".toByteArray(), 120_000, 256)
        val aesKey = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, javax.crypto.spec.SecretKeySpec(aesKey, "AES"), javax.crypto.spec.GCMParameterSpec(128, iv))
        Base64.getEncoder().encodeToString(iv + cipher.doFinal(key.toByteArray()))
    }
}

android {
    namespace = "eu.kigenc.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "eu.kigenc.app"
        minSdk = 26
        targetSdk = 37
        versionCode = ciVersionCode
        versionName = ciVersionName
        buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
        buildConfigField("String", "REPORT_EMAIL", "\"$reportEmail\"")
        buildConfigField("String", "REPORT_FORM", "\"$reportForm\"")
    }

    // Zwei Varianten: „github“ (mit Selbst-Update) und „play“ (Updates über Google Play, ohne Installationsrecht)
    flavorDimensions += "store"
    productFlavors {
        create("github") {
            dimension = "store"
            buildConfigField("boolean", "SELF_UPDATE", "true")
            buildConfigField("boolean", "BETA", "false")
            buildConfigField("long", "BETA_EXPIRES", "0L")
            buildConfigField("String", "BETA_CODE_HASHES", "\"\"")
            buildConfigField("String", "BETA_KEY_BLOBS", "\"\"")
            buildConfigField("String", "BETA_BFL_BLOBS", "\"\"")
            buildConfigField("boolean", "CODE_UNLOCK", "false")
            buildConfigField("long", "CODE_EXPIRES", "0L")
            buildConfigField("String", "PLAY_AUTO_CODE", "\"\"")
            buildConfigField("String", "KEY_ROTATED_BLOB", "\"\"")
            buildConfigField("String", "KEY_ROTATION_CODE", "\"\"")
        }
        create("play") {
            dimension = "store"
            buildConfigField("boolean", "SELF_UPDATE", "false")
            buildConfigField("boolean", "BETA", "false")
            buildConfigField("long", "BETA_EXPIRES", "0L")
            // Play-Test: Zugangscode optional unter Optionen (kein Sperrbildschirm) – schaltet den Test-Schlüssel frei
            buildConfigField("String", "BETA_CODE_HASHES", "\"$betaCodeHashes\"")
            buildConfigField("String", "BETA_KEY_BLOBS", "\"$betaKeyBlobs\"")
            buildConfigField("String", "BETA_BFL_BLOBS", "\"$betaBflBlobs\"")
            buildConfigField("boolean", "CODE_UNLOCK", "true")
            buildConfigField("long", "CODE_EXPIRES", "${playCodeExpiresMillis}L")
            buildConfigField("String", "PLAY_AUTO_CODE", "\"$playAutoCode\"")
            buildConfigField("String", "KEY_ROTATED_BLOB", "\"$rotatedKeyBlob\"")
            buildConfigField("String", "KEY_ROTATION_CODE", "\"${if (rotatedKeyBlob.isEmpty()) "" else playAutoCode}\"")
        }
        // Testversion für 12 Personen, 30 Tage gültig – eigene App neben der normalen Version
        create("beta") {
            dimension = "store"
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
            // Updates kommen aus dem Vorab-Release „testversion“ auf GitHub
            buildConfigField("boolean", "SELF_UPDATE", "true")
            buildConfigField("boolean", "BETA", "true")
            buildConfigField("long", "BETA_EXPIRES", "${betaExpiresMillis}L")
            buildConfigField("String", "BETA_CODE_HASHES", "\"$betaCodeHashes\"")
            buildConfigField("String", "BETA_KEY_BLOBS", "\"$betaKeyBlobs\"")
            buildConfigField("String", "BETA_BFL_BLOBS", "\"$betaBflBlobs\"")
            buildConfigField("boolean", "CODE_UNLOCK", "false")
            buildConfigField("long", "CODE_EXPIRES", "0L")
            buildConfigField("String", "PLAY_AUTO_CODE", "\"\"")
            buildConfigField("String", "KEY_ROTATED_BLOB", "\"$rotatedKeyBlob\"")
            buildConfigField("String", "KEY_ROTATION_CODE", "\"${if (rotatedKeyBlob.isEmpty()) "" else playAutoCode}\"")
        }
    }

    signingConfigs {
        create("release") {
            if (keystoreFile != null) {
                storeFile = file(keystoreFile)
                storePassword = providers.environmentVariable("KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("KEY_PASSWORD").orNull
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (keystoreFile != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Abo „KI-GenC Plus“: Kauf über Google Play – nur in der Play-Store-Variante (bringt die Berechtigung BILLING mit)
    "playImplementation"(libs.play.billing)
}
