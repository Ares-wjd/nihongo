package io.github.ares_wjd.nihongo.data

import io.github.ares_wjd.nihongo.words.ArtFile
import io.github.ares_wjd.nihongo.words.ConfusableGroup
import io.github.ares_wjd.nihongo.words.WordBundle
import io.github.ares_wjd.nihongo.words.WordFile
import io.github.ares_wjd.nihongo.words.WordJson
import io.github.ares_wjd.nihongo.words.WordManifest
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** 안내표와 단어 파일을 올려 두는 작은 서버. */
class WordServer : AutoCloseable {
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    val address = "http://127.0.0.1:${server.localPort}"
    val files = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
    val asked: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf<String>())

    /** 단어 파일을 이만큼만 보내고 끊는다. */
    @Volatile var cutAt: Int? = null

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) runCatching {
                server.accept().use { socket ->
                    val name = generateSequence(socket.getInputStream().bufferedReader()::readLine).takeWhile { it.isNotEmpty() }.first().split(" ")[1].drop(1)
                    asked += name
                    val content = files[name]
                    val out = socket.getOutputStream()
                    out.write("HTTP/1.1 ${if (content == null) 404 else 200} X\r\nContent-Length: ${content?.size ?: 0}\r\nConnection: close\r\n\r\n".toByteArray())
                    val sent = if (name.endsWith(".zip")) cutAt?.let { content?.copyOf(it) } ?: content else content
                    sent?.let(out::write)
                    out.flush()
                }
            }
        }
    }

    /** [keep]은 지우지 않을 다른 파일. */
    fun publish(file: WordFile, keep: String? = null, art: Map<String, ByteArray> = ART, change: (WordManifest) -> WordManifest = { it }): WordManifest {
        val bytes = WordBundle.write(file, GROUPS, art)
        val manifest = change(WordManifest.of(bytes))
        files.keys.removeAll { it != keep }
        files[manifest.file] = bytes
        files[WordManifest.NAME] = WordManifest.write(manifest).toByteArray()
        return manifest
    }

    override fun close() = server.close()

    companion object {
        /** 지금 저장소의 단어 자료. */
        val FILE: WordFile by lazy { WordJson.readWords(File("../words/data/words.json").readText()) }
        val ART: Map<String, ByteArray> by lazy { ArtFile.read(File("../pictures/build/art/pictures.bin").readBytes()) }
        val GROUPS: List<ConfusableGroup> by lazy { WordJson.readGroups(File("../words/data/groups.json").readText()) }
    }
}
