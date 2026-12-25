plugins {
    alias(libs.plugins.kotlin.jvm)
}

// 단어 그림 도구: 크기 맞추기, 검사, 단어 묶음에 넣을 모양으로 바꾸기, 모음 이미지. 앱에는 들어가지 않는다. 설명은 docs/pictures.md.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin {
    compilerOptions.jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
}

dependencies {
    implementation(project(":words"))
    testImplementation(libs.junit)
}

fun pictureTool(name: String, summary: String, command: String, vararg arguments: String) = tasks.register<JavaExec>(name) {
    group = "pictures"
    description = summary
    classpath = sourceSets["main"].runtimeClasspath
    mainClass = "io.github.ares_wjd.nihongo.pictures.PictureToolKt"
    jvmArgs("-Djava.awt.headless=true", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
    args(command, *arguments)
}

pictureTool("fitPictures", "그림 크기를 맞춘다. 그림을 고친 뒤 실행.", "fit", rootDir.path)
pictureTool("pictureSheet", "모든 그림을 뜻과 함께 두 판에 모은 docs/pictures.png를 만든다.", "sheet", rootDir.path)
val checkPictures = pictureTool("checkPictures", "그림을 검사한다. 하나라도 틀리면 실패.", "check", rootDir.path)
tasks.named("test") { dependsOn(checkPictures) }

// 단어 묶음을 만들고 검사하는 words 모듈이 부른다. 그림이 그대로면 건너뛴다.
fun converter(name: String, summary: String, command: String, folder: String, out: String) {
    val file = layout.buildDirectory.file("art/$out")
    pictureTool(name, summary, command, folder, file.get().asFile.path).configure {
        inputs.dir(folder)
        outputs.file(file)
    }
}
converter("convertPictures", "그림을 단어 묶음에 넣을 모양으로 바꾼다. 앱을 빌드하면 저절로 실행된다.", "convert", rootDir.resolve("art/pictures").path, "pictures.bin")
// 이전 배포의 그림은 -PpreviousPictures=<폴더>로 넘긴다(tools/check-words.sh가 찾아 줌).
(findProperty("previousPictures") as String?)?.let { converter("convertPreviousPictures", "이전 배포의 그림을 바꾼다.", "convertPrevious", it, "previous.bin") }
