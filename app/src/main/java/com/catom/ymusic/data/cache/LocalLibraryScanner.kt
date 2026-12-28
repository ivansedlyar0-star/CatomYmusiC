package com.catom.ymusic.data.cache

import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.catom.ymusic.data.api.Track
import com.catom.ymusic.data.api.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class YandexCacheStatus(
    val isOfficialAppInstalled: Boolean,
    val directDataReadable: Boolean,
    val reason: String
)

class LocalLibraryScanner(private val context: Context) {

    fun inspectYandexMusicCache(): YandexCacheStatus {
        val installed = isPackageInstalled("ru.yandex.music")
        if (!installed) {
            return YandexCacheStatus(
                isOfficialAppInstalled = false,
                directDataReadable = false,
                reason = "Официальная Яндекс Музыка не найдена на устройстве"
            )
        }
        val legacyDir = File(
            Environment.getExternalStorageDirectory(),
            "Android/data/ru.yandex.music/files"
        )
        val canReadDirectly = runCatching {
            legacyDir.exists() && legacyDir.canRead() && (legacyDir.listFiles()?.isNotEmpty() == true)
        }.getOrDefault(false)

        val reason = if (canReadDirectly) {
            "Папка доступна, но сегменты кэша *.v3.exo зашифрованы Яндекс Музыкой"
        } else {
            "Android ${Build.VERSION.RELEASE} (Scoped Storage) закрывает прямой доступ к " +
                "/Android/data/ru.yandex.music без Shizuku/root, а сам кэш хранится в сегментах *.v3.exo. " +
                "Скачанные в CatomYmusiC треки сохраняются навсегда; локальные mp3/flac можно подключить ниже."
        }
        return YandexCacheStatus(
            isOfficialAppInstalled = true,
            directDataReadable = canReadDirectly,
            reason = reason
        )
    }

    suspend fun scanMediaStoreAudio(): List<Track> = withContext(Dispatchers.IO) {
        val result = ArrayList<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.IS_MUSIC
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sort = "${MediaStore.Audio.Media.TITLE} ASC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sort
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val duration = cursor.getLong(durCol)
                    if (duration < 10_000L) continue
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val artist = cursor.getString(artistCol)
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: "Локальный трек"
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Без названия"
                    val album = cursor.getString(albumCol)
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        .orEmpty()
                    result.add(
                        Track(
                            id = "local_ms_$id",
                            title = title,
                            artist = artist,
                            albumTitle = album,
                            durationMs = duration,
                            localUri = uri.toString(),
                            isCached = true,
                            source = TrackSource.LOCAL_DEVICE
                        )
                    )
                }
            }
        }
        result
    }

    suspend fun scanSafFolders(treeUris: Set<String>): List<Track> = withContext(Dispatchers.IO) {
        val out = ArrayList<Track>()
        for (raw in treeUris) {
            val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: continue
            val root = DocumentFile.fromTreeUri(context, uri) ?: continue
            walkDocumentTree(root, out, maxItems = 400)
        }
        out
    }

    private fun walkDocumentTree(
        dir: DocumentFile,
        out: MutableList<Track>,
        maxItems: Int,
        depth: Int = 0
    ) {
        if (depth > 4 || out.size >= maxItems) return
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (file in children) {
            if (out.size >= maxItems) return
            if (file.isDirectory) {
                walkDocumentTree(file, out, maxItems, depth + 1)
            } else {
                val name = file.name.orEmpty()
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext !in AUDIO_EXTENSIONS) continue
                val meta = extractMetadata(file.uri, name.substringBeforeLast('.'))
                out.add(meta)
            }
        }
    }

    private fun extractMetadata(uri: Uri, fallbackName: String): Track {
        var title = fallbackName
        var artist = "Импортированный файл"
        var album = ""
        var duration = 0L
        runCatching {
            val mmr = MediaMetadataRetriever()
            mmr.setDataSource(context, uri)
            title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() } ?: fallbackName
            artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() } ?: artist
            album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
            duration = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            mmr.release()
        }
        return Track(
            id = "local_saf_${uri.toString().hashCode()}",
            title = title,
            artist = artist,
            albumTitle = album,
            durationMs = duration,
            localUri = uri.toString(),
            isCached = true,
            source = TrackSource.LOCAL_DEVICE
        )
    }

    private fun isPackageInstalled(pkg: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(pkg, 0)
            }
            true
        }.getOrDefault(false)
    }

    private companion object {
        val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "flac", "ogg", "opus", "wav", "aac")
    }
}
