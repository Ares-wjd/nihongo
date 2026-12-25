package io.github.ares_wjd.nihongo.data

import android.content.Context
import android.content.res.AssetManager
import io.github.ares_wjd.nihongo.words.WordBundle
import io.github.ares_wjd.nihongo.words.WordFiles
import io.github.ares_wjd.nihongo.words.WordManifest
import io.github.ares_wjd.nihongo.words.WordPack
import io.github.ares_wjd.nihongo.words.readPart
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipException

/**
 * 앱에 든 단어와 받은 단어 중 번호가 큰 것을 연다. 받은 것이 깨졌거나 낡았으면 앱에 든 것을 쓴다.
 * 받은 파일의 이름은 `<번호>-<SHA-256>.zip`이다. 다 쓴 임시 파일의 이름을 바꾸는 순간에만 생기므로 반쯤 쓴 파일은 있을 수 없다.
 */
class WordStore(private val builtIn: () -> WordPack, private val folder: File) {
    constructor(context: Context) : this({ WordPack(AssetWords(context.assets)) }, File(context.filesDir, "words"))

    /** 쓸 단어를 열고, 쓰지 않을 파일을 지운다. */
    fun open(): WordPack {
        val own = builtIn()
        val found = folder.listFiles().orEmpty().map { it to read(it) }
        val best = found.mapNotNull { (file, result) -> (result as? Found.Good)?.opened?.takeIf { it.pack.edition == own.edition && it.pack.dataVersion > own.dataVersion }?.let { file to it } }.maxByOrNull { it.second.pack.dataVersion }
        for ((file, result) in found) if (file != best?.first) {
            (result as? Found.Good)?.opened?.close()
            if (result != Found.Unread) file.delete()
        }
        return best?.second?.pack ?: own
    }

    private sealed interface Found {
        class Good(val opened: WordBundle.Opened) : Found
        data object Broken : Found

        /** 파일은 온전할 수 있는데 이번에 읽지 못했다(메모리 부족, 저장 장치 오류). 지우지 않고 다음에 다시 본다. */
        data object Unread : Found
    }

    private fun read(file: File): Found {
        try {
            if (!file.name.endsWith("-${file.inputStream().use(WordBundle::sha256)}.zip")) return Found.Broken
            val opened = WordBundle.open(file)
            if (file.name.startsWith("${opened.pack.dataVersion}-")) return Found.Good(opened)
            opened.close()
            return Found.Broken
        } catch (e: ZipException) {
            return Found.Broken
        } catch (e: IOException) {
            return Found.Unread
        } catch (e: OutOfMemoryError) {
            return Found.Unread
        } catch (e: RuntimeException) {
            return Found.Broken // 이 앱이 모르는 형식
        }
    }

    /** 받은 [bytes]를 [manifest], 지금 단어 [now]와 견주어 확인하고 한 번에 넣는다. 다음에 [open]할 때부터 쓴다. 틀리면 예외이고 아무것도 바뀌지 않는다. */
    fun install(bytes: ByteArray, manifest: WordManifest, now: WordPack) {
        if (bytes.size != manifest.size || WordBundle.sha256(bytes) != manifest.sha256) throw IOException("안내표와 다른 파일")
        folder.mkdirs()
        val part = File(folder, "download.tmp")
        try {
            FileOutputStream(part).use {
                it.write(bytes)
                it.fd.sync()
            }
            WordBundle.open(part).use { opened ->
                val next = opened.pack
                if (next.dataVersion != manifest.dataVersion || next.size != manifest.words || next.edition != manifest.edition) throw IOException("안내표와 다른 내용")
                WordBundle.problem(now, next)?.let { throw IOException(it) }
            }
            if (!part.renameTo(File(folder, nameOf(manifest.dataVersion, manifest.sha256)))) throw IOException("파일을 넣지 못함")
        } finally {
            part.delete() // 확인하지 못했거나 저장 공간이 모자라 쓰다 만 것
        }
    }

    private fun nameOf(dataVersion: Int, sha256: String) = "$dataVersion-$sha256.zip"
}

/** 앱에 든 단어 묶음. */
private class AssetWords(private val assets: AssetManager) : WordFiles {
    override fun read(name: String) = assets.open("words/$name").use { it.readBytes() }

    // 압축하지 않은 파일이라 앞부분을 읽지 않고 건너뛴다.
    override fun read(name: String, from: Int, length: Int) = assets.open("words/$name", AssetManager.ACCESS_RANDOM).use { it.readPart(from, length) }
}
