package io.github.ares_wjd.nihongo.words

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.time.LocalDate
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

/** 조각에 든 것. */
@Serializable
enum class ChunkKind(val label: String) {
    @SerialName("groups") GROUPS("groups"),
    @SerialName("words") WORDS("words"),
    @SerialName("pictures") PICTURES("pictures"),
}

/** 묶음의 한 조각. 번호 구간마다 단어 조각과 그림 조각이 하나씩이고, 헷갈리는 묶음은 모두 한 조각이다. */
@Serializable
data class WordChunk(
    val kind: ChunkKind,
    /** 구간의 첫 고유 번호 */
    val first: Int,
    /** 파일의 크기(바이트). 압축한 크기다. */
    val size: Int,
    /** 압축을 푼 내용의 SHA-256. 압축 프로그램이 달라져도 내용이 같으면 같은 조각이다. */
    val sha256: String,
) {
    /** 이름에 내용의 해시가 있어, 안내표와 조각이 잠깐 어긋나도 다른 때의 조각을 받는 일이 없다. */
    val file: String get() = "${kind.label}-${"$first".padStart(5, '0')}-$sha256.pak"
}

/** 묶음의 안내표. 앱에 넣는 묶음과 저장소에 올려 두는 묶음(words/dist)에 모두 있다. 앱은 올려 둔 것을 먼저 읽고 번호가 클 때만 다른 조각을 받는다. */
@Serializable
data class WordManifest(
    /** [WordPack.FORMAT]. 앱이 모르는 번호면 앱부터 업데이트해야 한다. */
    val format: Int,
    val dataVersion: Int,
    val edition: Edition,
    val words: Int,
    val date: String,
    val chunks: List<WordChunk>,
) {
    companion object {
        const val NAME = "manifest.json"

        /** 0.5.2까지의 앱은 안내표를 이만큼까지만 읽는다. 넘으면 앱 업데이트를 안내하지 못하고 실패로 끝난다. */
        const val OLD_APP_LIMIT = 20_000

        /** 읽을 안내표의 가장 큰 크기. */
        const val LARGEST = 200_000
        private const val MOST_WORDS = 1_000_000

        // 나중에 항목이 늘어도 지금 앱이 읽을 수 있게 모르는 항목은 넘긴다.
        private val json = Json { ignoreUnknownKeys = true }

        /** 형식이 다르거나 값이 이상하면 예외. */
        fun read(text: String): WordManifest = json.decodeFromString<WordManifest>(text).also { manifest ->
            require(manifest.format == WordPack.FORMAT) { "모르는 단어 형식: ${manifest.format}" }
            require(manifest.dataVersion >= 0 && manifest.words in 1..MOST_WORDS) { "안내표가 이상함" }
            require(manifest.chunks.all { it.first >= 1 && it.size in 1..WordBundle.LARGEST && it.sha256.matches("[0-9a-f]{64}".toRegex()) }) { "조각이 이상함" }
            for (kind in ChunkKind.entries) manifest.of(kind).zipWithNext { a, b -> require(a.first < b.first) { "조각의 순서가 이상함" } }
            require(manifest.of(ChunkKind.GROUPS).size == 1) { "헷갈리는 묶음의 조각이 하나가 아님" }
            LocalDate.parse(manifest.date)
        }

        /** 조각 하나를 한 줄에 적는다. */
        fun write(manifest: WordManifest): String = json.encodeToString(manifest).replace("[{", "[\n{").replace("},{", "},\n{").replace("}]", "}\n]") + "\n"
    }

    fun of(kind: ChunkKind): List<WordChunk> = chunks.filter { it.kind == kind }
}

/** 조각으로 나누기 전(형식 1, 2)의 안내표. 파일 하나를 가리킨다. 올려 둔 것이 온전한지 볼 때만 쓴다. */
@Serializable
internal data class OldManifest(val format: Int, val dataVersion: Int, val edition: Edition, val size: Int = 0, val sha256: String = "") {
    val file: String get() = "words-$dataVersion.zip"

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun read(text: String): OldManifest = json.decodeFromString(text)
    }
}

/** 조각을 싸고 풀고 확인하는 것. */
object WordBundle {
    /** 조각 하나의 가장 큰 크기. 풀었을 때도 같다. */
    const val LARGEST = 20_000_000

    /** 조각의 내용을 압축한다. */
    fun pack(content: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        return ByteArrayOutputStream().also { out -> DeflaterOutputStream(out, deflater).use { it.write(content) } }.toByteArray().also { deflater.end() }
    }

    /** 조각 파일을 읽으면서 푼다. */
    fun unpack(file: InputStream): InputStream = InflaterInputStream(file.buffered(32 * 1024))

    /** 받은 조각이 안내표와 같으면 null. */
    fun problem(chunk: WordChunk, file: ByteArray): String? {
        if (file.size != chunk.size) return "크기가 다름"
        val sha256 = runCatching { sha256(unpack(file.inputStream()), LARGEST) }.getOrElse { return "풀 수 없음" }
        return if (sha256 == chunk.sha256) null else "해시가 다름"
    }

    /** 묶음에 든 단어를 단어 파일의 모양으로. */
    fun toFile(pack: WordPack) = WordFile(pack.edition, pack.words.toList(), pack.dataVersion, "${pack.date}")

    /** 단어마다 그림의 내용. 그림이 바뀌었는지 볼 때 쓴다. */
    fun artOf(pack: WordPack): Map<Int, ByteArray> = pack.words.mapNotNull { word -> pack.pictureBytes(word.id)?.let { word.id to it } }.toMap()

    fun sha256(bytes: ByteArray): String = sha256(bytes.inputStream())

    /** [limit]바이트를 넘으면 예외. */
    fun sha256(input: InputStream, limit: Int = Int.MAX_VALUE): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var left = limit.toLong()
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            left -= read
            require(left >= 0) { "너무 큼" }
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * [next]로 바꿔도 되는지. 문제가 없으면 null.
     * 학습 기록은 고유 번호에 연결되므로 있던 번호와 표기가 그대로여야 하고, 정정을 이미 처리했으므로 정정 수가 줄면 안 된다.
     */
    fun problem(now: WordPack, next: WordPack): String? {
        if (now.edition != next.edition) return "시험판과 정식판은 섞지 않음"
        for (old in now.words) {
            val word = next[old.id] ?: return "${old.id}번이 없음"
            if (word.word != old.word) return "${old.id}번의 표기가 다름"
            if (word.corrections.size < old.corrections.size) return "${old.id}번의 정정이 줄어듦"
        }
        // 나머지 단어와 모든 그림도 읽히는지. 읽을 수 없으면 예외다.
        val seen = now.ids.toSet()
        for (id in next.ids) if (id !in seen && next[id]!!.word.isEmpty()) return "${id}번이 비어 있음"
        next.readAllPictures()
        return null
    }
}
