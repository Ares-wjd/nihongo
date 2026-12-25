plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

// 단어 파일의 형식, 순서 매기기, 자동 검사. 안드로이드 없이 돌아간다. 설명은 docs/words.md.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin {
    compilerOptions.jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
}

dependencies {
    api(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}

val wordFolder = rootProject.layout.projectDirectory.dir("words/data").asFile.path

fun wordTool(name: String, summary: String, vararg arguments: String) = tasks.register<JavaExec>(name) {
    group = "words"
    description = summary
    classpath = sourceSets["main"].runtimeClasspath
    mainClass = "io.github.ares_wjd.nihongo.words.WordToolKt"
    jvmArgs("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
    args(*arguments)
}

wordTool("orderWords", "순서 번호를 다시 매겨 단어 파일에 쓴다. 단어 파일을 고친 뒤 실행.", "order", wordFolder)

wordTool("buildForms", "동사와 형용사의 존댓말·과거·부정을 만들어 forms.json에 쓴다. 단어 파일을 고친 뒤 실행.", "forms", wordFolder)

// main에 병합하면 이미 설치한 앱이 이 단어를 받는다. 단어 자료를 내보낼 때만 실행한다(docs/words.md).
val distFolder = rootProject.layout.projectDirectory.dir("words/dist").asFile.path
wordTool("publishWords", "앱이 받을 단어 파일과 안내표를 words/dist에 만든다.", "publish", wordFolder, distFolder)

// 이전 배포의 단어 파일은 -PpreviousWords=<경로>, 전에 내보낸 단어는 -PpreviousDist=<폴더>로 넘긴다(tools/check-words.sh가 찾아 줌).
val checkWords = wordTool(
    "checkWords",
    "단어 파일을 검사한다. 하나라도 틀리면 실패.",
    *listOfNotNull("check", wordFolder, distFolder, findProperty("previousWords") as String? ?: "-", findProperty("previousDist") as String?).toTypedArray(),
)
tasks.named("test") { dependsOn(checkWords) }

// 앱에 넣는 단어 묶음. app 모듈이 빌드할 때마다 부르고, 단어 파일이 그대로면 건너뛴다.
val packFolder = layout.buildDirectory.dir("pack")
val packWords = wordTool("packWords", "단어 파일로 앱에 넣을 묶음을 만든다. 앱을 빌드하면 저절로 실행된다.", "pack", wordFolder, packFolder.get().dir("words").asFile.path)
packWords.configure {
    inputs.dir(wordFolder)
    outputs.dir(packFolder)
}
