package io.github.ares_wjd.nihongo.data

import io.github.ares_wjd.nihongo.words.ArtFile
import io.github.ares_wjd.nihongo.words.ChunkKind
import io.github.ares_wjd.nihongo.words.ConfusableGroup
import io.github.ares_wjd.nihongo.words.WordBundle
import io.github.ares_wjd.nihongo.words.WordFile
import io.github.ares_wjd.nihongo.words.WordJson
import io.github.ares_wjd.nihongo.words.WordManifest
import io.github.ares_wjd.nihongo.words.WordPack
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** 안내표와 단어 조각을 올려 두는 작은 서버. */
class WordServer : AutoCloseable {
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    val address = "http://127.0.0.1:${server.localPort}"
    val files = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
    val asked: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf<String>())

    /** 지금부터 몇 번째 조각을 몇 바이트만 보내고 끊을지. */
    @Volatile var cutAt: Pair<Int, Int>? = null
        set(value) { field = value; since = 0 }
    @Volatile private var since = 0

    /** 받아 간 조각의 이름. */
    val chunks: List<String> get() = synchronized(asked) { asked.filter { it.endsWith(".pak") } }

    /** 받아 간 조각의 크기를 더한 것. */
    val sent: Int get() = chunks.sumOf { files.getValue(it).size }

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) runCatching {
                server.accept().use { socket ->
                    val name = generateSequence(socket.getInputStream().bufferedReader()::readLine).takeWhile { it.isNotEmpty() }.first().split(" ")[1].drop(1)
                    asked += name
                    val isChunk = name.endsWith(".pak")
                    if (isChunk) since++
                    val content = files[name]
                    val out = socket.getOutputStream()
                    out.write("HTTP/1.1 ${if (content == null) 404 else 200} X\r\nContent-Length: ${content?.size ?: 0}\r\nConnection: close\r\n\r\n".toByteArray())
                    val sent = cutAt?.takeIf { isChunk && it.first == since }?.let { content?.copyOf(it.second) } ?: content
                    sent?.let(out::write)
                    out.flush()
                }
            }
        }
    }

    /** 마지막 [kind] 조각의 내용을 [change]한다. 안내표는 그대로다. */
    fun damage(kind: ChunkKind, change: (ByteArray) -> ByteArray) {
        val name = WordManifest.read(files.getValue(WordManifest.NAME).decodeToString()).of(kind).last().file
        files[name] = change(files.getValue(name))
    }

    /** [keep]은 지우지 않을 다른 파일. */
    fun publish(file: WordFile, keep: String? = null, art: Map<String, ByteArray> = ART, groups: List<ConfusableGroup> = GROUPS, chunkWords: Int = WordPack.CHUNK_WORDS, change: (WordManifest) -> WordManifest = { it }): WordManifest {
        val built = WordPack.build(file, groups, art, chunkWords)
        val manifest = change(WordManifest.read(built.getValue(WordManifest.NAME).decodeToString()))
        files.keys.removeAll { it != keep }
        files += built
        files[WordManifest.NAME] = WordManifest.write(manifest).toByteArray()
        return manifest
    }

    override fun close() = server.close()

    companion object {
        /** 지금 저장소의 단어 자료. */
        val FILE: WordFile by lazy { WordJson.readWords(File("../words/data/words.json").readText()) }

        /** 단어가 쓰는 그림의 수. 여러 단어가 한 그림을 쓰기도 한다. */
        val PICTURES: Int by lazy { FILE.words.mapNotNull { it.image }.distinct().size }
        val ART: Map<String, ByteArray> by lazy { ArtFile.read(File("../pictures/build/art/pictures.bin").readBytes()) }
        val GROUPS: List<ConfusableGroup> by lazy { WordJson.readGroups(File("../words/data/groups.json").readText()) }
    }
}

/** 확인을 거치지 않고, 받은 것처럼 안내표와 조각을 모두 놓는다. 안내표의 이름은 [name]으로 바꿀 수 있다. */
fun placeWords(folder: File, file: WordFile, art: Map<String, ByteArray> = WordServer.ART, name: (String) -> String = { it }): File {
    folder.mkdirs()
    val files = WordPack.build(file, WordServer.GROUPS, art)
    for ((chunk, bytes) in files - WordManifest.NAME) File(folder, chunk.removeSuffix(".pak") + "-${WordBundle.sha256(bytes)}.pak").writeBytes(bytes)
    val manifest = files.getValue(WordManifest.NAME)
    return File(folder, name("${file.dataVersion}-${WordBundle.sha256(manifest)}.json")).apply { writeBytes(manifest) }
}
