plugins {
    alias(libs.plugins.kotlin.jvm)
}

// 단어 그림 도구: 크기 맞추기, 검사, 안드로이드 변환, 모음 이미지. 앱에는 들어가지 않는다. 설명은 docs/pictures.md.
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

fun pictureTool(name: String, summary: String, command: String) = tasks.register<JavaExec>(name) {
    group = "pictures"
    description = summary
    classpath = sourceSets["main"].runtimeClasspath
    mainClass = "io.github.ares_wjd.nihongo.pictures.PictureToolKt"
    jvmArgs("-Djava.awt.headless=true", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
    args(command, rootDir.path)
}

pictureTool("buildPictures", "그림 크기를 맞추고 앱에 넣을 파일로 바꾼다. 그림을 고친 뒤 실행.", "build")
pictureTool("pictureSheet", "모든 그림을 뜻과 함께 두 판에 모은 docs/pictures.png를 만든다.", "sheet")
val checkPictures = pictureTool("checkPictures", "그림을 검사한다. 하나라도 틀리면 실패.", "check")
tasks.named("test") { dependsOn(checkPictures) }
