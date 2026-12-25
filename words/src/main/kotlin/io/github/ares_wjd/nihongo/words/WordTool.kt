package io.github.ares_wjd.nihongo.words

import java.io.File
import kotlin.system.exitProcess

/**
 * 사용법: forms <단어 폴더> | pack <단어 폴더> <그림 파일> <앱에 넣을 폴더> | publish <단어 폴더> <그림 파일> <올릴 폴더> |
 * check <단어 폴더> <그림 파일> <올린 폴더> [이전 배포의 words.json 또는 -] [이전 배포의 그림 파일 또는 -] [전에 올린 폴더]
 */
fun main(args: Array<String>) {
    val folder = File(args[1])
    val file = WordJson.readWords(folder.resolve("words.json").readText())
    val groups = WordJson.readGroups(folder.resolve("groups.json").readText())
    val formsFile = folder.resolve("forms.json")
    // 없는 그림이 있으면 멈춘다. 그림이 빠진 묶음을 만들지 않는다.
    val art by lazy { ArtFile.read(File(args[2]).readBytes()).also { art -> file.words.firstOrNull { it.image != null && it.image !in art }?.let { error("${it.image}: 그림이 없음") } } }

    when (args[0]) {
        "forms" -> {
            val forms = FormBuilder.build(file.words)
            formsFile.writeText(WordJson.write(forms))
            println("단어 ${forms.size}개의 다른 형태를 만듦")
        }

        "check" -> {
            val dist = File(args[3])
            val previous = args.getOrNull(4)?.takeIf { it != "-" }?.let { WordJson.readWords(File(it).readText()) }
            val previousArt = args.getOrNull(5)?.takeIf { it != "-" }?.let { ArtFile.read(File(it).readBytes()) }
            val problems = WordCheck.check(file, groups, previous, art, previousArt) + WordCheck.checkForms(file, WordJson.readForms(formsFile.readText())) +
                WordCheck.checkPublished(file, groups, dist.resolve(WordManifest.NAME).readText(), art) { name -> dist.resolve(name).takeIf { it.exists() }?.readBytes() } +
                args.getOrNull(6)?.let { published(File(it)) }?.let { WordCheck.checkAgainstPublished(WordBundle.toFile(it), file, art, WordBundle.artOf(it)) }.orEmpty()
            problems.forEach { System.err.println("틀림: $it") }
            if (problems.isNotEmpty()) exitProcess(1)
            println("단어 ${file.words.size}개 검사 통과(이전 배포 ${previous?.let { "${it.words.size}개와 비교" } ?: "없음"})")
        }

        "publish" -> {
            val dist = File(args[3]).apply { mkdirs() }
            val result = WordDist.publish(dist, WordPack.build(file, groups, art))
            println("단어 자료 ${file.dataVersion}번(${file.words.size}개)을 올릴 폴더에 만듦. 조각 ${result.chunks}개 중 새것 ${result.added}개, ${result.addedBytes}바이트")
        }

        "pack" -> {
            val out = File(args[3]).apply { mkdirs() }
            // 이름에 해시가 있어 옛 조각이 저절로 덮이지 않는다.
            out.listFiles().orEmpty().forEach { it.delete() }
            WordPack.build(file, groups, art).forEach { (name, bytes) -> out.resolve(name).writeBytes(bytes) }
        }

        else -> error("모르는 명령: ${args[0]}")
    }
}

/** 올려 둔 폴더의 단어. 옛 형식이면 null(견줄 수 있는지는 [WordCheck.checkPublished]가 본다). */
private fun published(folder: File): WordPack? {
    val text = folder.resolve(WordManifest.NAME).takeIf { it.exists() }?.readText() ?: return null
    return if (OldManifest.read(text).format < WordPack.FORMAT) null else WordPack { folder.resolve(it).inputStream() }
}
