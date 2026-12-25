package io.github.ares_wjd.nihongo.words

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** 저장소 main에 올려 두는 안내표(words/dist/manifest.json). 앱은 이것을 먼저 읽고 번호가 클 때만 단어를 받는다. */
@Serializable
data class WordManifest(
    /** [WordPack.FORMAT]. 앱이 모르는 번호면 앱부터 업데이트해야 한다. */
    val format: Int,
    val dataVersion: Int,
    val edition: Edition,
    /** 단어 파일의 크기(바이트)와 SHA-256 */
    val size: Int,
    val sha256: String,
    val words: Int,
    val date: String,
) {
    val file: String get() = fileName(dataVersion)

    companion object {
        const val NAME = "manifest.json"

        /** 번호마다 이름이 달라 안내표와 다른 때의 파일을 받는 일이 없다. */
        fun fileName(dataVersion: Int) = "words-$dataVersion.zip"

        // 나중에 항목이 늘어도 지금 앱이 읽을 수 있게 모르는 항목은 넘긴다.
        private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

        /** 형식이 다르거나 값이 이상하면 예외. */
        fun read(text: String): WordManifest = json.decodeFromString<WordManifest>(text).also {
            require(it.dataVersion >= 0 && it.size in 1..WordBundle.LARGEST && it.words > 0 && it.sha256.matches("[0-9a-f]{64}".toRegex())) { "안내표가 이상함" }
            LocalDate.parse(it.date)
        }

        fun write(manifest: WordManifest): String = json.encodeToString(manifest) + "\n"

        /** [bundle]에 대한 안내표. */
        fun of(bundle: ByteArray): WordManifest = WordBundle.open(bundle).let {
            WordManifest(WordPack.FORMAT, it.dataVersion, it.edition, bundle.size, WordBundle.sha256(bundle), it.size, "${it.date}")
        }
    }
}

/** 앱에 넣는 묶음([WordPack])을 파일 하나로 만든 것. 앱에 넣는 단어와 받는 단어가 같은 코드에서 나온다. */
object WordBundle {
    /** 받을 때와 풀었을 때의 가장 큰 크기. 24,000개면 각각 약 5MB, 25MB다. */
    const val LARGEST = 60_000_000
    private const val LARGEST_UNPACKED = 200_000_000L

    fun write(file: WordFile, groups: List<ConfusableGroup>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            zip.setLevel(9)
            for ((name, bytes) in WordPack.build(file, groups)) {
                // 같은 단어면 언제 만들어도 같은 파일이 되게 한다.
                zip.putNextEntry(ZipEntry(name).apply { time = 315_532_800_000 + 86_400_000 })
                zip.write(bytes)
            }
        }
    }.toByteArray()

    /** 온전하지 않거나 모르는 형식이면 예외. */
    fun open(bytes: ByteArray): WordPack {
        val files = unpack(bytes)
        return WordPack(files::getValue)
    }

    fun unpack(bytes: ByteArray): Map<String, ByteArray> {
        val files = HashMap<String, ByteArray>()
        var left = LARGEST_UNPACKED
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name !in WordPack.FILES) continue
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = zip.read(buffer)
                    if (read < 0) break
                    left -= read
                    require(left >= 0) { "너무 큼" }
                    out.write(buffer, 0, read)
                }
                files[entry.name] = out.toByteArray()
            }
        }
        require(files.keys == WordPack.FILES.toSet()) { "빠진 파일이 있음: ${files.keys}" }
        return files
    }

    /** 묶음에 든 단어를 단어 파일의 모양으로. */
    fun toFile(pack: WordPack) = WordFile(pack.edition, pack.words.toList(), pack.dataVersion, "${pack.date}")

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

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
        // 모든 단어가 읽히는지. 읽을 수 없으면 예외다.
        for (word in next.words) if (word.word.isEmpty()) return "${word.id}번이 비어 있음"
        return null
    }
}
