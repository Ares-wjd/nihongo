package io.github.ares_wjd.nihongo.words

import java.io.File
import kotlin.system.exitProcess

/** 사용법: order <단어 폴더> | forms <단어 폴더> | pack <단어 폴더> <앱에 넣을 폴더> | check <단어 폴더> [이전 배포의 words.json] */
fun main(args: Array<String>) {
    val folder = File(args[1])
    val wordsFile = folder.resolve("words.json")
    val file = WordJson.readWords(wordsFile.readText())
    val groups = WordJson.readGroups(folder.resolve("groups.json").readText())
    val formsFile = folder.resolve("forms.json")

    when (args[0]) {
        "order" -> {
            wordsFile.writeText(WordJson.write(file.copy(words = WordOrder(groups).renumber(file.words))))
            println("단어 ${file.words.size}개의 순서를 매김")
        }

        "forms" -> {
            val forms = FormBuilder.build(file.words)
            formsFile.writeText(WordJson.write(forms))
            println("단어 ${forms.size}개의 다른 형태를 만듦")
        }

        "check" -> {
            val previous = args.getOrNull(2)?.let { WordJson.readWords(File(it).readText()) }
            val problems = WordCheck.check(file, groups, previous) + WordCheck.checkForms(file, WordJson.readForms(formsFile.readText()))
            problems.forEach { System.err.println("틀림: $it") }
            if (problems.isNotEmpty()) exitProcess(1)
            println("단어 ${file.words.size}개 검사 통과(이전 배포 ${previous?.let { "${it.words.size}개와 비교" } ?: "없음"})")
        }

        "pack" -> {
            val out = File(args[2]).apply { mkdirs() }
            WordPack.build(file, groups).forEach { (name, bytes) -> out.resolve(name).writeBytes(bytes) }
        }

        else -> error("모르는 명령: ${args[0]}")
    }
}
