plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val catalogoRepo = providers.gradleProperty("catalogo.repo").get()
val catalogoBranch = providers.gradleProperty("catalogo.branch").get()

android {
    namespace = "it.hookgang.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "it.hookgang.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.3-diario"
        buildConfigField(
            "String",
            "CATALOGO_URL",
            "\"https://raw.githubusercontent.com/$catalogoRepo/$catalogoBranch/catalogo/\"",
        )
    }

    buildTypes {
        release {
            // APK piccolo da passare agli amici: R8 toglie il codice e le icone non usate.
            // Per ora firmato con la chiave di debug; una chiave vera servirà prima di distribuirla.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug")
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

/** Copia la cartella catalogo/ del repository negli asset dell'app: è la copia usata offline al primo avvio. */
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
        sorgente.get().asFile.copyRecursively(File(out, "catalogo"))
    }
}

val copiaCatalogo = tasks.register<CopiaCatalogo>("copiaCatalogo") {
    sorgente.set(rootProject.layout.projectDirectory.dir("catalogo"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copiaCatalogo, CopiaCatalogo::destinazione)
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

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
}
