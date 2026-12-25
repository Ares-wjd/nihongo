plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
}

// 버전: CI에서 -PversionName=1.2.3 -PversionCode=42 로 주입. 미지정 시 기본값.
val appVersionName = (findProperty("versionName") as String?)?.takeIf { it.isNotBlank() } ?: "0.0.0-dev"
val appVersionCode = (findProperty("versionCode") as String?)?.toIntOrNull() ?: 1

// 서명: 환경변수 4개가 모두 있을 때만 release 서명. 없으면 무서명 release 빌드.
val keystorePath: String? = System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
val keystorePassword: String? = System.getenv("KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
val signingKeyAlias: String? = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() }
val signingKeyPassword: String? = System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() }
val hasReleaseSigning = listOf(keystorePath, keystorePassword, signingKeyAlias, signingKeyPassword).all { it != null }

android {
    namespace = "io.github.ares_wjd.nihongo"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.ares_wjd.nihongo"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName

        // 휴대폰용만 넣는다. 손글씨 인식 라이브러리가 커서 에뮬레이터용(x86)까지 넣으면 두 배가 된다.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(keystorePath!!)
                storePassword = keystorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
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
    }
    // 그림 묶음에서 필요한 그림만 바로 읽을 수 있게 압축하지 않는다(WordPack.PICTURES).
    androidResources {
        noCompress += "pak"
    }
    testOptions {
        // Robolectric(Room 테스트)이 리소스를 읽을 수 있게 함.
        unitTests.isIncludeAndroidResources = true
    }
}

// 디버그와 릴리스의 앱 코드는 같다. 화면 시험 도구가 디버그에만 들어가므로 단위 테스트는 디버그에서 한 번만 돌린다.
androidComponents {
    beforeVariants(selector().withBuildType("release")) { it.enableUnitTest = false }
}

// DB 구조를 파일로 남겨 이후 마이그레이션의 기준으로 씀.
room {
    schemaDirectory("$projectDir/schemas")
}

// 출처 화면이 단어 자료의 출처(words/data/sources.txt)와 THIRD_PARTY_NOTICES.md를 그대로 보여 준다. 같은 내용을 두 곳에 적지 않는다.
val copyNotices by tasks.registering(Copy::class) {
    from(rootProject.file("THIRD_PARTY_NOTICES.md"), rootProject.file("words/data/sources.txt"))
    into(layout.buildDirectory.dir("generated/notices"))
    rename("THIRD_PARTY_NOTICES.md", "notices.md")
}
android.sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/notices"))
// 단어는 words/data의 JSON이 아니라 빨리 열리는 묶음으로 넣는다(docs/words.md).
android.sourceSets["main"].assets.srcDir(project(":words").layout.buildDirectory.dir("pack"))
tasks.named("preBuild") { dependsOn(copyNotices, ":words:packWords") }

// 모든 화면의 사진을 docs/screens.png로, 네 테마의 사진을 docs/themes.png로, 앱 아이콘을 docs/icons.png로 옮긴다. 화면을 고친 뒤 실행:
// ./gradlew :app:testDebugUnitTest --tests '*ScreensTest' --tests '*AppIconTest' :app:screenSheet
tasks.register<Copy>("screenSheet") {
    from(layout.buildDirectory.file("screens/screens.png"), layout.buildDirectory.file("screens/themes.png"), layout.buildDirectory.file("screens/icons.png"))
    into(rootProject.file("docs"))
    mustRunAfter("testDebugUnitTest")
}

// Robolectric은 테스트 중에 Android 이미지를 직접 내려받아 네트워크가 흔들리면 실패한다.
// Gradle이 미리 받아(캐시됨) 폴더에 두고, 테스트는 오프라인으로 돌린다.
val robolectricSdk: Configuration by configurations.creating { isTransitive = false }
val prepareRobolectricSdk by tasks.registering(Sync::class) {
    from(robolectricSdk)
    into(layout.buildDirectory.dir("robolectric-sdk"))
}
tasks.withType<Test>().configureEach {
    maxParallelForks = 3
    dependsOn(prepareRobolectricSdk)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("robolectric-sdk").get().asFile.path)
}

dependencies {
    implementation(project(":words"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.mlkit.digital.ink)
    implementation(libs.play.services.auth)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    debugImplementation(libs.androidx.ui.tooling)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.test.manifest)
    testImplementation(libs.robolectric)
    robolectricSdk(libs.robolectric.sdk35)
    testImplementation(libs.androidx.test.core)
}
