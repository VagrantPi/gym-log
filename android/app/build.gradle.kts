import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "io.github.vagrantpi.gymlog"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        // 安裝後不能改，改了會變成另一個 app
        applicationId = "io.github.vagrantpi.gymlog"
        minSdk = 33
        targetSdk = 37
        // release.sh 傳入 commit 總數，每次發佈都比前一版大
        val build = providers.gradleProperty("GYMLOG_BUILD").orNull?.toInt() ?: 0
        versionCode = 1 + build
        versionName = "1.0.$build"
    }

    // 金鑰與密碼放在 ~/.gradle/gradle.properties，不進版控；沒設定時 release 不簽章
    val keystore = providers.gradleProperty("GYMLOG_KEYSTORE").orNull
    if (keystore != null) {
        signingConfigs.create("release") {
            storeFile = file(keystore)
            storePassword = providers.gradleProperty("GYMLOG_KEYSTORE_PASSWORD").get()
            keyAlias = "gymlog"
            keyPassword = providers.gradleProperty("GYMLOG_KEYSTORE_PASSWORD").get()
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions { unitTests { isIncludeAndroidResources = true } }
}

// 給 scripts/scan.sh：列出真正包進 release APK 的套件（含間接相依）
androidComponents.onVariants(androidComponents.selector().withName("release")) { variant ->
    val root = variant.runtimeConfiguration.incoming.resolutionResult.rootComponent
    tasks.register("writeReleaseLockfile") {
        val out = layout.buildDirectory.file("scan/gradle.lockfile")
        outputs.file(out)
        outputs.upToDateWhen { false }
        doLast {
            val seen = mutableSetOf<ResolvedComponentResult>()
            fun visit(c: ResolvedComponentResult) {
                if (seen.add(c)) c.dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { visit(it.selected) }
            }
            visit(root.get())
            out.get().asFile.writeText(
                seen.mapNotNull { it.id as? ModuleComponentIdentifier }
                    .map { "${it.group}:${it.module}:${it.version}=releaseRuntimeClasspath\n" }.sorted().joinToString(""),
            )
        }
    }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.reorderable)

    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.junit)
    testImplementation(libs.test.core)
    testImplementation(libs.test.ext)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}
