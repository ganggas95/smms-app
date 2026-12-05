package com.alhikmah.smms.data.repository

import android.media.MediaMetadataRetriever
import com.alhikmah.smms.domain.model.MediaKind
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StoredMedia(
    val path: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMs: Long?,
)

class MediaFileException(message: String) : Exception(message)

class MediaFileStore(private val root: File) {
    fun file(path: String?): File? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        val canonical = runCatching { file.canonicalFile }.getOrNull() ?: return null
        val rootCanonical = runCatching { root.canonicalFile }.getOrNull() ?: return null
        return file.takeIf { it.isFile && canonical.path.startsWith(rootCanonical.path + File.separator) }
    }

    suspend fun store(kind: MediaKind, extension: String, bytes: ByteArray): StoredMedia =
        withContext(Dispatchers.IO) {
            val ext = extension.lowercase().removePrefix(".")
            val allowed = if (kind == MediaKind.AUDIO) AUDIO_EXTENSIONS else VIDEO_EXTENSIONS
            if (ext !in allowed) throw MediaFileException("Format file tidak didukung.")
            val limit = if (kind == MediaKind.AUDIO) MAX_AUDIO_BYTES else MAX_VIDEO_BYTES
            if (bytes.size.toLong() > limit) {
                throw MediaFileException("Ukuran file melebihi batas.")
            }
            if (bytes.isEmpty()) throw MediaFileException("File kosong.")
            val directory = File(root, kind.id.lowercase()).apply { mkdirs() }
            val temp = File(directory, ".upload-${UUID.randomUUID()}.tmp")
            temp.writeBytes(bytes)
            try {
                val metadata = probe(temp, kind)
                val target = File(directory, "${UUID.randomUUID()}.$ext")
                if (!temp.renameTo(target)) throw MediaFileException("File gagal disimpan.")
                StoredMedia(
                    path = target.absolutePath,
                    mimeType = MIME_BY_EXTENSION[ext] ?: "application/octet-stream",
                    sizeBytes = target.length(),
                    durationMs = metadata,
                )
            } finally {
                temp.delete()
            }
        }

    fun delete(path: String?) {
        file(path)?.delete()
    }

    private fun probe(file: File, kind: MediaKind): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            if (kind == MediaKind.AUDIO && !hasAudio) throw MediaFileException("File bukan audio yang valid.")
            if (kind == MediaKind.VIDEO && !hasVideo) throw MediaFileException("File bukan video yang valid.")
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (error: MediaFileException) {
            throw error
        } catch (error: Throwable) {
            throw MediaFileException("File media tidak dapat dibaca.")
        } finally {
            retriever.release()
        }
    }

    companion object {
        const val MAX_AUDIO_BYTES = 32L * 1024 * 1024
        const val MAX_VIDEO_BYTES = 128L * 1024 * 1024
        private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "ogg", "opus")
        private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "m4v")
        private val MIME_BY_EXTENSION = mapOf(
            "mp3" to "audio/mpeg",
            "m4a" to "audio/mp4",
            "aac" to "audio/aac",
            "ogg" to "audio/ogg",
            "opus" to "audio/opus",
            "mp4" to "video/mp4",
            "webm" to "video/webm",
            "m4v" to "video/x-m4v",
        )
    }
}
