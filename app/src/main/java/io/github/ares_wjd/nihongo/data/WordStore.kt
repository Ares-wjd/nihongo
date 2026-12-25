package io.github.ares_wjd.nihongo.data

import android.content.Context
import io.github.ares_wjd.nihongo.words.WordBundle
import io.github.ares_wjd.nihongo.words.WordChunk
import io.github.ares_wjd.nihongo.words.WordManifest
import io.github.ares_wjd.nihongo.words.WordPack
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile

/**
 * 앱에 든 단어와 받은 단어 중 번호가 큰 것을 연다. 받은 것이 온전하지 않거나 낡았으면 앱에 든 것을 쓴다.
 *
 * 받은 단어는 안내표 하나(`<번호>-<안내표의 SHA-256>.json`)와 앱에 없는 조각들(`<조각 이름>-<파일의 SHA-256>.pak`)이다. 나머지 조각은 앱에 든 것을 함께 쓴다.
 * 모든 파일은 다 쓴 임시 파일의 이름을 바꾸는 순간에만 생기고, 안내표는 조각을 모두 확인한 뒤 마지막에 생긴다. 그래서 반쯤 바뀐 단어는 있을 수 없다.
 */
class WordStore(private val builtIn: () -> WordPack, private val folder: File) {
    constructor(context: Context) : this({ WordPack { context.assets.open("words/$it") } }, File(context.filesDir, "words"))

    /** 쓸 단어를 열고, 쓰지 않을 파일을 지운다. */
    fun open(): WordPack {
        val own = builtIn()
        val held = Held(own)
        // 이번에 읽지 못한 것이 있으면(메모리 부족, 저장 장치 오류) 아무것도 지우지 않고 다음에 다시 본다.
        var unread = false
        var keep: Set<File>? = null
        var best: WordPack? = null
        for ((file, text, manifest) in received(own) { unread = true }) {
            try {
                val complete = manifest.chunks.all(held::has)
                // 빠진 조각이 있어도 온전한 것은 두고, 다음에 받을 때 빠진 것만 받는다.
                if (complete || keep == null) keep = held.filesOf(manifest) + file
                if (complete) { best = held.open(text, manifest); break }
            } catch (e: IOException) {
                unread = true
            } catch (e: OutOfMemoryError) {
                unread = true
            } catch (e: RuntimeException) {
                keep = null // 이 앱이 읽을 수 없는 내용
            }
        }
        held.close(except = best?.manifest)
        if (!unread) folder.listFiles().orEmpty().forEach { if (it !in keep.orEmpty()) it.delete() }
        return best ?: own
    }

    /** 온전한 안내표 중 앱에 든 단어보다 새로운 것. 새것부터. */
    private fun received(own: WordPack, onUnread: () -> Unit): List<Triple<File, String, WordManifest>> = folder.listFiles().orEmpty().filter { it.name.endsWith(MANIFEST) }.mapNotNull { file ->
        try {
            val text = file.inputStream().use { it.readBytes() }
            val manifest = if (file.name.endsWith("-${WordBundle.sha256(text)}$MANIFEST")) WordManifest.read(text.decodeToString()) else null
            manifest?.takeIf { it.edition == own.edition && it.dataVersion > own.dataVersion }?.let { Triple(file, text.decodeToString(), it) }
        } catch (e: IOException) {
            onUnread()
            null
        } catch (e: RuntimeException) {
            null // 이 앱이 모르는 형식
        }
    }.sortedByDescending { it.third.dataVersion }

    /**
     * 받은 안내표 [text]의 단어로 바꾼다. 앱에 든 것과 이미 받아 둔 것에 없는 조각만 [fetch]로 받는다([fetch]에는 받을 크기의 합도 준다).
     * 지금 단어 [now]와 견주어 모두 확인한 뒤 한 번에 넣고, 다음에 [open]할 때부터 쓴다. 틀리면 예외이고 아무것도 바뀌지 않는다.
     */
    fun install(text: String, manifest: WordManifest, now: WordPack, fetch: (chunk: WordChunk, total: Long) -> ByteArray) {
        val own = builtIn()
        folder.mkdirs()
        val held = Held(own)
        val added = mutableListOf<File>()
        try {
            val missing = manifest.chunks.filter { !held.has(it) }
            val total = missing.sumOf { it.size.toLong() }
            for (chunk in missing) {
                val bytes = fetch(chunk, total)
                WordBundle.problem(chunk, bytes)?.let { throw IOException("${chunk.file}: $it") }
                val file = File(folder, nameOf(chunk, WordBundle.sha256(bytes)))
                write(file, bytes)
                added += file
                held.add(chunk, file)
            }
            WordBundle.problem(now, held.open(text, manifest))?.let { throw IOException(it) }
            val bytes = text.toByteArray()
            write(File(folder, "${manifest.dataVersion}-${WordBundle.sha256(bytes)}$MANIFEST"), bytes)
        } catch (e: Throwable) {
            added.forEach { it.delete() }
            throw e
        } finally {
            held.close(except = null)
        }
    }

    /** 다 쓴 뒤에만 [file]이 생긴다. */
    private fun write(file: File, bytes: ByteArray) {
        val part = File(folder, "download.tmp")
        try {
            FileOutputStream(part).use {
                it.write(bytes)
                it.fd.sync()
            }
            if (!part.renameTo(file)) throw IOException("파일을 넣지 못함")
        } finally {
            part.delete() // 저장 공간이 모자라 쓰다 만 것
        }
    }

    /** 지금 가진 조각: 앱에 든 것([own])과 받아 둔 것. */
    private inner class Held(private val own: WordPack) {
        private val ownNames = own.manifest.chunks.map { it.file }.toSet()
        private val files = folder.listFiles().orEmpty().filter { it.name.endsWith(CHUNK) }.groupByTo(HashMap()) { it.name.substringBeforeLast('-') + CHUNK }

        /** 확인을 마치고 열어 둔 것. */
        private val opened = HashMap<String, ChunkFile>()

        fun add(chunk: WordChunk, file: File) { files[chunk.file] = mutableListOf(file) }

        fun has(chunk: WordChunk) = chunk.file in ownNames || received(chunk.file) != null

        /** 받아 둔 조각. 이름에 적힌 파일의 해시와 다르면 깨진 것이라 없는 것으로 친다. */
        private fun received(name: String): ChunkFile? = opened[name] ?: files[name].orEmpty().firstNotNullOfOrNull { file ->
            val chunk = ChunkFile(file)
            val sound = try {
                file.name == name.removeSuffix(CHUNK) + "-${WordBundle.sha256(chunk.stream())}$CHUNK"
            } catch (e: Throwable) {
                chunk.close()
                throw e
            }
            if (sound) chunk.also { opened[name] = it } else { chunk.close(); null }
        }

        /** [text]의 단어. 조각을 모두 가지고 있을 때 부른다. */
        fun open(text: String, manifest: WordManifest): WordPack {
            val received = manifest.chunks.filter { it.file !in ownNames }.associate { it.file to (received(it.file) ?: throw IOException("없는 조각: ${it.file}")) }
            return WordPack { name -> if (name == WordManifest.NAME) text.byteInputStream() else received[name]?.stream() ?: own.files.open(name) }
        }

        /** [manifest]의 조각 중 받아 둔 온전한 파일. */
        fun filesOf(manifest: WordManifest): Set<File> = manifest.chunks.filter { it.file !in ownNames }.mapNotNull { received(it.file)?.file }.toSet()

        /** [except]가 쓰는 조각은 열어 둔다. 단어를 쓰는 동안 읽어야 하고, 그사이 파일을 지워도 읽을 수 있다. */
        fun close(except: WordManifest?) {
            val used = except?.chunks.orEmpty().map { it.file }.toSet()
            for ((name, file) in opened) if (name !in used) file.close()
        }
    }

    private fun nameOf(chunk: WordChunk, sha256: String) = chunk.file.removeSuffix(CHUNK) + "-$sha256$CHUNK"

    private companion object {
        const val MANIFEST = ".json"
        const val CHUNK = ".pak"
    }
}

/** 열어 둔 조각 파일. 통째로 메모리에 올리지 않고 쓸 때마다 필요한 만큼 읽는다. */
private class ChunkFile(val file: File) : AutoCloseable {
    private val access = RandomAccessFile(file, "r")

    fun stream(): InputStream = object : InputStream() {
        private var at = 0L

        override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) < 0) -1 else it[0].toInt() and 0xFF }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = synchronized(access) {
            access.seek(at)
            access.read(buffer, offset, length).also { if (it > 0) at += it }
        }
        override fun skip(count: Long): Long = synchronized(access) { count.coerceIn(0, access.length() - at) }.also { at += it }
    }

    override fun close() = access.close()
}
