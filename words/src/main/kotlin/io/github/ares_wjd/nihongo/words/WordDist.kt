package io.github.ares_wjd.nihongo.words

import java.io.File

/** 저장소에 올릴 폴더(words/dist). */
object WordDist {
    class Result(val chunks: Int, val added: Int, val addedBytes: Int)

    /**
     * [files]는 [WordPack.build]. 이미 있는 조각은 다시 쓰지 않아, 압축 프로그램이 다른 컴퓨터에서 만들어도 바뀌지 않은 조각은 저장소에서 그대로다.
     * 옛 안내표가 잠시 캐시에 남으므로 바로 앞 안내표의 조각은 남기고 그보다 오래된 것만 지운다. 같은 번호로 다시 만들 때는 이미 내보낸 것이 무엇인지 모르므로 지우지 않는다.
     */
    fun publish(folder: File, files: Map<String, ByteArray>): Result {
        folder.mkdirs()
        val next = WordPack(WordFiles.of(files)).manifest
        val manifestFile = folder.resolve(WordManifest.NAME)
        val before = manifestFile.takeIf { it.exists() }?.readText()
        val old = before?.let(OldManifest::read)
        val oldNames = when {
            old == null -> emptySet()
            old.format < WordPack.FORMAT -> setOf(old.file)
            else -> WordManifest.read(before).chunks.map { it.file }.toSet()
        }
        val added = next.chunks.filter { chunk ->
            val file = folder.resolve(chunk.file)
            // 있던 조각이 깨져 있으면 새로 쓴다.
            val kept = file.exists() && WordBundle.problem(chunk.copy(size = file.length().toInt()), file.readBytes()) == null
            if (!kept) file.writeBytes(files.getValue(chunk.file))
            !kept
        }
        val manifest = next.copy(chunks = next.chunks.map { it.copy(size = folder.resolve(it.file).length().toInt()) })
        if (old == null || old.dataVersion != next.dataVersion || old.edition != next.edition) {
            val names = manifest.chunks.map { it.file }.toSet() + oldNames
            folder.listFiles().orEmpty().filter { it.name != WordManifest.NAME && it.name !in names }.forEach { it.delete() }
        }
        manifestFile.writeText(WordManifest.write(manifest))
        return Result(manifest.chunks.size, added.size, added.sumOf { files.getValue(it.file).size })
    }
}
