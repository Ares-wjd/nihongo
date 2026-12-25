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
// 그림은 pictures 모듈이 원본 SVG를 바꿔 파일 하나로 준다.
val artFolder = project(":pictures").layout.buildDirectory.dir("art").get().asFile
val artFile = artFolder.resolve("pictures.bin").path
wordTool("publishWords", "앱이 받을 단어 파일과 안내표를 words/dist에 만든다.", "publish", wordFolder, artFile, distFolder).configure { dependsOn(":pictures:convertPictures") }

// 이전 배포의 단어 파일은 -PpreviousWords=<경로>, 그림은 -PpreviousPictures=<폴더>, 전에 내보낸 단어는 -PpreviousDist=<폴더>로 넘긴다(tools/check-words.sh가 찾아 줌).
val hasPreviousPictures = hasProperty("previousPictures")
val checkWords = wordTool(
    "checkWords",
    "단어 파일을 검사한다. 하나라도 틀리면 실패.",
    *listOfNotNull(
        "check", wordFolder, artFile, distFolder, findProperty("previousWords") as String? ?: "-",
        if (hasPreviousPictures) artFolder.resolve("previous.bin").path else "-", findProperty("previousDist") as String?,
    ).toTypedArray(),
)
checkWords.configure {
    dependsOn(":pictures:convertPictures")
    if (hasPreviousPictures) dependsOn(":pictures:convertPreviousPictures")
}
tasks.named("test") { dependsOn(checkWords) }

// 앱에 넣는 단어 묶음. app 모듈이 빌드할 때마다 부르고, 단어 파일과 그림이 그대로면 건너뛴다.
val packFolder = layout.buildDirectory.dir("pack")
val packWords = wordTool("packWords", "단어 파일과 그림으로 앱에 넣을 묶음을 만든다. 앱을 빌드하면 저절로 실행된다.", "pack", wordFolder, artFile, packFolder.get().dir("words").asFile.path)
packWords.configure {
    dependsOn(":pictures:convertPictures")
    inputs.dir(wordFolder)
    inputs.file(artFile)
    outputs.dir(packFolder)
}
