package com.clarklevis.dsh.desktop.platform

import com.clarklevis.dsh.shared.facade.SharedFileUploadStore
import com.clarklevis.dsh.shared.i18n.UiMessage
import com.clarklevis.dsh.shared.i18n.UiMessageException
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Base64

/**
 * 桌面端上传文件 I/O：复制草稿、计算 SHA-256、逐块读取为 Base64。
 * 元数据、状态机与协议全部由共享层 SharedFileUploadStore 负责。
 */
class DesktopUploadFiles(homeDir: File) {
    private val directory = File(homeDir, "upload-drafts").apply { mkdirs() }
    private val files = mutableMapOf<String, File>()

    data class Prepared(val name: String, val size: Long, val sha256: String)

    fun prepare(source: File, id: String): Prepared {
        val name = source.name
        if (!(name.isNotBlank() && name.length <= 255 && name !in setOf(".", "..") &&
                name.none { it == '/' || it == '\\' || it.isISOControl() })) {
            throw UiMessageException(UiMessage("upload.invalidName"), "Invalid file name")
        }
        if (!source.isFile) throw IllegalArgumentException("无法读取所选文件")
        if (source.length() > SharedFileUploadStore.MAX_BYTES) {
            throw UiMessageException(UiMessage("upload.tooLarge"), "File exceeds 512 MiB")
        }
        val target = File(directory, id)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var size = 0L
            source.inputStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        size += count
                        if (size > SharedFileUploadStore.MAX_BYTES) {
                            throw UiMessageException(UiMessage("upload.tooLarge"), "File exceeds 512 MiB")
                        }
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                }
            }
            files[id] = target
            return Prepared(name, size, digest.digest().joinToString("") { "%02x".format(it) })
        } catch (failure: Throwable) {
            target.delete()
            throw failure
        }
    }

    fun readChunk(id: String, offset: Long, length: Int): String {
        val file = files[id] ?: throw IllegalStateException("上传文件已失效")
        return RandomAccessFile(file, "r").use { input ->
            input.seek(offset)
            val bytes = ByteArray(length)
            input.readFully(bytes)
            Base64.getEncoder().encodeToString(bytes)
        }
    }

    fun delete(id: String) {
        files.remove(id)?.delete()
    }

    fun clear() {
        files.values.forEach(File::delete)
        files.clear()
    }
}
