import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val catalogoRepo = providers.gradleProperty("catalogo.repo").get()
val catalogoBranch = providers.gradleProperty("catalogo.branch").get()
val supabaseUrl = providers.gradleProperty("supabase.url").get()
val supabaseKey = providers.gradleProperty("supabase.key").get()

// Chiave di firma vera: firma/firma.properties + firma/hookgang.jks, fuori dal repository.
// Senza quei file (per esempio su un altro computer) la release si firma con la chiave di debug.
val fileFirma = rootProject.file("firma/firma.properties")
val firma = Properties().apply { if (fileFirma.isFile) fileFirma.inputStream().use { load(it) } }

android {
    namespace = "it.hookgang.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "it.hookgang.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 49
        versionName = "0.26.4"
        val raw = "https://raw.githubusercontent.com/$catalogoRepo/$catalogoBranch"
        buildConfigField("String", "CATALOGO_URL", "\"$raw/catalogo/\"")
        buildConfigField("String", "CONFIG_URL", "\"$raw/config/\"")
        buildConfigField("String", "VERSIONE_APP_URL", "\"$raw/download/versione-app.json\"")
        buildConfigField("String", "APK_URL", "\"https://github.com/$catalogoRepo/raw/$catalogoBranch/download/HookGang.apk\"")
        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_KEY", "\"$supabaseKey\"")
    }

    signingConfigs {
        if (fileFirma.isFile) {
            create("release") {
                storeFile = rootProject.file("firma/" + firma.getProperty("storeFile"))
                storePassword = firma.getProperty("storePassword")
                keyAlias = firma.getProperty("keyAlias")
                keyPassword = firma.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // APK piccolo da passare agli amici: R8 toglie il codice e le icone non usate.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

/**
 * Copia una cartella del repository (catalogo/, config/) negli asset dell'app:
 * è la copia usata offline al primo avvio, finché non arriva quella da GitHub.
 */
abstract class CopiaCatalogo : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sorgente: DirectoryProperty

    @get:OutputDirectory
    abstract val destinazione: DirectoryProperty

    @TaskAction
    fun copia() {
        val out = destinazione.get().asFile
        out.deleteRecursively()
        val cartella = sorgente.get().asFile
        cartella.copyRecursively(File(out, cartella.name))
    }
}

val copiaCatalogo = tasks.register<CopiaCatalogo>("copiaCatalogo") {
    sorgente.set(rootProject.layout.projectDirectory.dir("catalogo"))
}
val copiaConfig = tasks.register<CopiaCatalogo>("copiaConfig") {
    sorgente.set(rootProject.layout.projectDirectory.dir("config"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copiaCatalogo, CopiaCatalogo::destinazione)
        variant.sources.assets?.addGeneratedSourceDirectory(copiaConfig, CopiaCatalogo::destinazione)
    }
}

// Pubblica l'APK di release in download/ insieme a versione-app.json, che l'app legge per avvisare
// chi ha una versione vecchia. Uso: ./gradlew :androidApp:pubblicaApk, poi commit e push.
// Oltre a HookGang.apk (il link fisso del README) scrive HookGang-<versionCode>.apk: GitHub tiene
// i file in cache per 5 minuti e ignora i parametri dell'indirizzo, quindi solo un nome nuovo per
// ogni versione garantisce che chi aggiorna scarichi davvero quella appena pubblicata.
// I due file sono identici: git li salva una volta sola.
tasks.register("pubblicaApk") {
    dependsOn("assembleRelease")
    val apk = layout.buildDirectory.file("outputs/apk/release/androidApp-release.apk")
    val cartella = rootProject.layout.projectDirectory.dir("download")
    val codice = android.defaultConfig.versionCode
    val nome = android.defaultConfig.versionName
    doLast {
        val dest = cartella.asFile
        val versionato = "HookGang-$codice.apk"
        dest.listFiles { f -> f.name.matches(Regex("HookGang-\\d+\\.apk")) && f.name != versionato }?.forEach { it.delete() }
        apk.get().asFile.copyTo(File(dest, "HookGang.apk"), overwrite = true)
        apk.get().asFile.copyTo(File(dest, versionato), overwrite = true)
        File(dest, "versione-app.json").writeText(
            "{\"versionCode\": $codice, \"versionName\": \"$nome\", \"apk\": \"download/$versionato\"}\n",
        )
    }
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.exifinterface)

    implementation(libs.osmdroid)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
}
