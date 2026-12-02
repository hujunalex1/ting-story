package com.storybox.launcher.data

import android.os.Environment
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import com.storybox.launcher.R
import com.storybox.launcher.cloud.CloudStore
import com.storybox.launcher.model.SourceType
import com.storybox.launcher.model.StoryAlbum
import com.storybox.launcher.model.StoryTrack
import com.storybox.launcher.ui.ClothBookStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs

object StoryRepository {

    const val FAVORITES_ALBUM_PATH = "storybox://favorites"

    val STORIES_ROOT: File
        get() = File(Environment.getExternalStorageDirectory(), "Music/Stories")

    private val AUDIO_EXTS = setOf("mp3", "m4a", "wav", "ogg", "flac", "aac")
    private val COVER_FILE_NAMES = listOf("cover.jpg", "cover.jpeg", "cover.png", "cover.webp", "folder.jpg", "folder.png")

    private fun findLocalCoverFile(dir: File): String? {
        for (candidate in COVER_FILE_NAMES) {
            val f = File(dir, candidate)
            if (f.isFile && f.length() > 100L) return f.absolutePath
        }
        return null
    }

    data class CoverStyle(
        @DrawableRes val artResId: Int,
        @ColorRes val startColorRes: Int,
        @ColorRes val endColorRes: Int,
        @ColorRes val accentColorRes: Int
    )

    @Volatile
    private var cachedAlbums: List<StoryAlbum> = emptyList()

    @Volatile
    private var cachedFavoritesAlbum: StoryAlbum? = null

    @Volatile
    private var cachedFavoriteBooks: List<StoryAlbum> = emptyList()

    fun getCachedAlbums(): List<StoryAlbum> = cachedAlbums

    fun getCachedFavoritesAlbum(): StoryAlbum? = cachedFavoritesAlbum

    fun getCachedFavoriteBooks(): List<StoryAlbum> = cachedFavoriteBooks

    fun findCachedAlbum(albumPath: String?): StoryAlbum? {
        if (albumPath.isNullOrEmpty()) return null
        if (albumPath == FAVORITES_ALBUM_PATH) return cachedFavoritesAlbum
        for (album in cachedAlbums) {
            if (album.dirPath == albumPath) return album
            if (album.subAlbums.isNotEmpty()) {
                album.subAlbums.firstOrNull { it.dirPath == albumPath }?.let { return it }
            }
        }
        return null
    }

    fun rebuildFavoritesFromCache(prefs: StoryPrefs): StoryAlbum? {
        val favAlbum = buildFavoritesAlbum(cachedAlbums, prefs)
        cachedFavoritesAlbum = favAlbum
        cachedFavoriteBooks = buildFavoriteBooks(cachedAlbums, prefs)
        return favAlbum
    }

    suspend fun scanAlbumsAsync(prefs: StoryPrefs, cloudStore: CloudStore? = null): List<StoryAlbum> =
        withContext(Dispatchers.IO) {
            scanAlbums(prefs, cloudStore)
        }

    fun scanAlbums(prefs: StoryPrefs, cloudStore: CloudStore? = null): List<StoryAlbum> {
        val albums = mutableListOf<StoryAlbum>()
        var slotIdx = 0

        // 1. 扫描本地存储 /sdcard/Music/Stories/（支持单专辑与二级合集目录）
        val root = STORIES_ROOT
        if (root.exists() && root.isDirectory) {
            val dirs = root.listFiles { f -> f.isDirectory && !f.name.startsWith(".") }
                ?.sortedWith(compareBy({ sortPriority(it.name) }, { it.name }))
                ?: emptyList()

            dirs.forEach { dir ->
                val files = listAudioFiles(dir)
                if (files.isNotEmpty()) {
                    val tracks = buildLocalTracks(files, dir, prefs)
                    val doneCount = tracks.count { prefs.isTrackCompleted(it.filePath) }
                    val style = pickCoverStyle(dir.name, slotIdx++)
                    albums.add(
                        StoryAlbum(
                            name = dir.name,
                            dirPath = dir.absolutePath,
                            tracks = tracks,
                            artResId = style.artResId,
                            cardColorStartRes = style.startColorRes,
                            cardColorEndRes = style.endColorRes,
                            accentColorRes = style.accentColorRes,
                            completedCount = doneCount,
                            sourceType = SourceType.LOCAL,
                            coverFilePath = findLocalCoverFile(dir)
                        )
                    )
                } else {
                    val subDirs = dir.listFiles { f -> f.isDirectory && !f.name.startsWith(".") }
                        ?.sortedWith(NaturalFileComparator)
                        ?: emptyList()
                    val subAlbums = mutableListOf<StoryAlbum>()
                    var subIdx = 0
                    subDirs.forEach { subDir ->
                        val subFiles = listAudioFiles(subDir)
                        if (subFiles.isNotEmpty()) {
                            val tracks = buildLocalTracks(subFiles, subDir, prefs)
                            val doneCount = tracks.count { prefs.isTrackCompleted(it.filePath) }
                            val subStyle = pickCoverStyle(subDir.name, subIdx++)
                            subAlbums.add(
                                StoryAlbum(
                                    name = subDir.name,
                                    dirPath = subDir.absolutePath,
                                    tracks = tracks,
                                    artResId = subStyle.artResId,
                                    cardColorStartRes = subStyle.startColorRes,
                                    cardColorEndRes = subStyle.endColorRes,
                                    accentColorRes = subStyle.accentColorRes,
                                    completedCount = doneCount,
                                    sourceType = SourceType.LOCAL,
                                    coverFilePath = findLocalCoverFile(subDir)
                                )
                            )
                        }
                    }
                    if (subAlbums.isNotEmpty()) {
                        val style = pickCoverStyle(dir.name, slotIdx++)
                        albums.add(
                            StoryAlbum(
                                name = dir.name,
                                dirPath = dir.absolutePath,
                                tracks = emptyList(),
                                artResId = style.artResId,
                                cardColorStartRes = style.startColorRes,
                                cardColorEndRes = style.endColorRes,
                                accentColorRes = style.accentColorRes,
                                completedCount = subAlbums.sumOf { it.completedCount },
                                sourceType = SourceType.LOCAL,
                                subAlbums = subAlbums,
                                coverFilePath = findLocalCoverFile(dir)
                            )
                        )
                    }
                }
            }
        }

        // 2. 合并已挂载的网盘故事专辑与二级合集（夸克 / WebDAV / 百度 / 阿里）
        cloudStore?.getMountedAlbums()?.forEach { mounted ->
            if (mounted.subAlbums.isNotEmpty()) {
                val collectionKey = "cloud_collection://${mounted.sourceId}/${mounted.remoteFolderId}"
                val subAlbums = mounted.subAlbums.mapIndexedNotNull { bIdx, book ->
                    if (book.tracks.isEmpty()) return@mapIndexedNotNull null
                    val bookKey = "cloud_album://${mounted.sourceId}/${book.remoteFolderId}"
                    val tracks = book.tracks.mapIndexed { tIdx, ct ->
                        val trackKey = "cloud://${mounted.sourceId}/${ct.remoteFileId}"
                        StoryTrack(
                            id = trackKey,
                            title = ct.title,
                            filePath = trackKey,
                            albumName = book.name,
                            albumPath = bookKey,
                            index = tIdx,
                            durationMs = prefs.getTrackDuration(trackKey),
                            sourceType = mounted.sourceType,
                            sourceId = mounted.sourceId,
                            remoteFileId = ct.remoteFileId
                        )
                    }
                    val doneCount = tracks.count { prefs.isTrackCompleted(it.filePath) }
                    val subStyle = pickCoverStyle(book.name, bIdx)
                    StoryAlbum(
                        name = book.name,
                        dirPath = bookKey,
                        tracks = tracks,
                        artResId = subStyle.artResId,
                        cardColorStartRes = subStyle.startColorRes,
                        cardColorEndRes = subStyle.endColorRes,
                        accentColorRes = subStyle.accentColorRes,
                        completedCount = doneCount,
                        sourceType = mounted.sourceType,
                        sourceId = mounted.sourceId,
                        remoteFolderId = book.remoteFolderId
                    )
                }
                if (subAlbums.isNotEmpty()) {
                    val style = pickCoverStyle(mounted.name, slotIdx++)
                    albums.add(
                        StoryAlbum(
                            name = mounted.name,
                            dirPath = collectionKey,
                            tracks = emptyList(),
                            artResId = style.artResId,
                            cardColorStartRes = style.startColorRes,
                            cardColorEndRes = style.endColorRes,
                            accentColorRes = style.accentColorRes,
                            completedCount = subAlbums.sumOf { it.completedCount },
                            sourceType = mounted.sourceType,
                            sourceId = mounted.sourceId,
                            remoteFolderId = mounted.remoteFolderId,
                            subAlbums = subAlbums
                        )
                    )
                }
            } else if (mounted.tracks.isNotEmpty()) {
                val albumKey = "cloud_album://${mounted.sourceId}/${mounted.remoteFolderId}"
                val tracks = mounted.tracks.mapIndexed { tIdx, ct ->
                    val trackKey = "cloud://${mounted.sourceId}/${ct.remoteFileId}"
                    StoryTrack(
                        id = trackKey,
                        title = ct.title,
                        filePath = trackKey,
                        albumName = mounted.name,
                        albumPath = albumKey,
                        index = tIdx,
                        durationMs = prefs.getTrackDuration(trackKey),
                        sourceType = mounted.sourceType,
                        sourceId = mounted.sourceId,
                        remoteFileId = ct.remoteFileId
                    )
                }
                val doneCount = tracks.count { prefs.isTrackCompleted(it.filePath) }
                val style = pickCoverStyle(mounted.name, slotIdx++)
                albums.add(
                    StoryAlbum(
                        name = mounted.name,
                        dirPath = albumKey,
                        tracks = tracks,
                        artResId = style.artResId,
                        cardColorStartRes = style.startColorRes,
                        cardColorEndRes = style.endColorRes,
                        accentColorRes = style.accentColorRes,
                        completedCount = doneCount,
                        sourceType = mounted.sourceType,
                        sourceId = mounted.sourceId,
                        remoteFolderId = mounted.remoteFolderId
                    )
                )
            }
        }

        // 3. 同步用户手动自定义封面，并按当前书架与各合集的展示顺序统一计算防碰撞封面映射
        ClothBookStyle.syncCustomCovers(prefs)
        ClothBookStyle.assignCoversForShelves(albums)

        // 4. 单独构建并缓存「宝贝最爱」单集精选与整本故事书收藏（由首页底部「宝贝最爱」Tab 专属展示）
        cachedAlbums = albums
        cachedFavoritesAlbum = buildFavoritesAlbum(albums, prefs)
        cachedFavoriteBooks = buildFavoriteBooks(albums, prefs)
        return albums
    }

    private fun buildFavoriteBooks(albums: List<StoryAlbum>, prefs: StoryPrefs): List<StoryAlbum> {
        val favPaths = prefs.getFavoriteAlbumPaths()
        if (favPaths.isEmpty()) return emptyList()
        val albumMap = HashMap<String, StoryAlbum>()
        albums.forEach { album ->
            albumMap[album.dirPath] = album
            album.subAlbums.forEach { sub ->
                albumMap[sub.dirPath] = sub
            }
        }
        return favPaths.mapNotNull { path -> albumMap[path] }
    }

    private fun buildFavoritesAlbum(albums: List<StoryAlbum>, prefs: StoryPrefs): StoryAlbum? {
        val favoritePaths = prefs.getFavoriteTrackPaths()
        if (favoritePaths.isEmpty()) return null
        val trackMap = HashMap<String, StoryTrack>()
        albums.forEach { album ->
            album.tracks.forEach { trackMap[it.filePath] = it }
            album.subAlbums.forEach { sub ->
                sub.tracks.forEach { trackMap[it.filePath] = it }
            }
        }
        val favTracks = favoritePaths.mapNotNull { path -> trackMap[path] }
            .mapIndexed { idx, t ->
                t.copy(
                    index = idx,
                    albumPath = FAVORITES_ALBUM_PATH
                )
            }
        if (favTracks.isEmpty()) return null
        val doneCount = favTracks.count { prefs.isTrackCompleted(it.filePath) }
        return StoryAlbum(
            name = "宝贝最爱",
            dirPath = FAVORITES_ALBUM_PATH,
            tracks = favTracks,
            artResId = R.drawable.ic_heart_filled,
            cardColorStartRes = R.color.cloth_rose_start,
            cardColorEndRes = R.color.cloth_rose_end,
            accentColorRes = R.color.cloth_rose_ink,
            completedCount = doneCount,
            sourceType = SourceType.LOCAL
        )
    }

    /**
     * 清洗网盘/本地文件夹的杂乱编号与后缀，让书架封面像真实绘本一样清爽：
     * - "27[长袜子皮皮]" -> "长袜子皮皮"
     * - "1爱德华的奇妙之旅.中央人民广播电台" -> "爱德华的奇妙之旅"
     * - "6帅狗杜明尼克24集" -> "帅狗杜明尼克"
     * - "当代世界儿童故事257个" -> "当代世界儿童故事"
     */
    fun cleanAlbumDisplayName(raw: String): String {
        var s = raw.trim()
        // 去掉开头的序号与分隔符（如 "27[...]"、"01_"、"1."、"6 "）
        s = s.replaceFirst(Regex("^\\d+[\\s._\\-、]*"), "")
        // 若整个书名被方括号/书名号包裹，去掉外层括号
        if ((s.startsWith("[") && s.endsWith("]")) ||
            (s.startsWith("【") && s.endsWith("】")) ||
            (s.startsWith("《") && s.endsWith("》"))
        ) {
            s = s.substring(1, s.length - 1).trim()
        }
        // 去掉 ".中央人民广播电台" / ".佚名" 等演播后缀（保留主体书名）
        val dotIdx = s.indexOf('.')
        if (dotIdx >= 2) {
            s = s.substring(0, dotIdx).trim()
        }
        // 去掉末尾的 "257个" / "24集" / "60部" 冗余数字标签（底部元数据行已有精确集数）
        s = s.replaceFirst(Regex("\\d+\\s*[个集部期讲]$"), "").trim()
        return s.ifEmpty { raw.trim() }
    }

    fun pickCoverStyle(name: String, @Suppress("UNUSED_PARAMETER") slotIndex: Int = 0): CoverStyle {
        val p = ClothBookStyle.forAlbumName(name)
        return CoverStyle(
            artResId = p.emblemRes,
            startColorRes = p.startColorRes,
            endColorRes = p.endColorRes,
            accentColorRes = p.inkColorRes
        )
    }

    @DrawableRes
    fun pickArtworkRes(name: String): Int = ClothBookStyle.forAlbumName(name).emblemRes

    private fun listAudioFiles(dir: File): List<File> =
        dir.listFiles { f ->
            f.isFile && !f.name.startsWith(".") &&
                AUDIO_EXTS.contains(f.extension.lowercase(Locale.ROOT))
        }?.sortedWith(NaturalFileComparator) ?: emptyList()

    private fun buildLocalTracks(files: List<File>, dir: File, prefs: StoryPrefs): List<StoryTrack> =
        files.mapIndexed { tIdx, file ->
            StoryTrack(
                id = file.absolutePath,
                title = cleanTrackTitle(file.nameWithoutExtension),
                filePath = file.absolutePath,
                albumName = dir.name,
                albumPath = dir.absolutePath,
                index = tIdx,
                durationMs = prefs.getTrackDuration(file.absolutePath),
                sourceType = SourceType.LOCAL
            )
        }

    private fun sortPriority(name: String): Int = when {
        name.contains("西游") -> 0
        name.contains("睡前") -> 1
        name.contains("童话") -> 2
        name.contains("儿歌") -> 3
        name.contains("成语") -> 4
        else -> 10
    }

    fun cleanTrackTitle(raw: String): String {
        val trimmed = raw.trim()
        val dupPrefix = Regex("^(\\d+)\\s+\\1\\s*")
        return if (dupPrefix.containsMatchIn(trimmed)) {
            trimmed.replaceFirst(dupPrefix, "$1 ")
        } else {
            trimmed
        }
    }

    private object NaturalFileComparator : Comparator<File> {
        private val chunkRegex = Regex("(\\d+|\\D+)")
        override fun compare(a: File, b: File): Int {
            val c1 = chunkRegex.findAll(a.name).map { it.value }.toList()
            val c2 = chunkRegex.findAll(b.name).map { it.value }.toList()
            val len = minOf(c1.size, c2.size)
            for (i in 0 until len) {
                val s1 = c1[i]
                val s2 = c2[i]
                val n1 = s1.toLongOrNull()
                val n2 = s2.toLongOrNull()
                val cmp = if (n1 != null && n2 != null) n1.compareTo(n2) else s1.compareTo(s2)
                if (cmp != 0) return cmp
            }
            return c1.size.compareTo(c2.size)
        }
    }
}
