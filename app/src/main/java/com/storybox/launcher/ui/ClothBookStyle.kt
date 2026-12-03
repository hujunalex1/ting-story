package com.storybox.launcher.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.LruCache
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.storybox.launcher.R
import com.storybox.launcher.data.StoryPrefs
import com.storybox.launcher.data.StoryRepository
import com.storybox.launcher.model.StoryAlbum
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class ClothPalette(
    @ColorRes val startColorRes: Int,
    @ColorRes val endColorRes: Int,
    @ColorRes val inkColorRes: Int,
    @DrawableRes val emblemRes: Int,
    @DrawableRes val coverSceneRes: Int,
    @ColorRes val pillBgColorRes: Int = startColorRes,
    @ColorRes val pillInkColorRes: Int = inkColorRes,
    @ColorRes val emblemTintRes: Int = inkColorRes
)

object ClothBookStyle {

    val ROSE = ClothPalette(
        startColorRes = R.color.cloth_rose_start,
        endColorRes = R.color.cloth_rose_end,
        inkColorRes = R.color.cloth_rose_ink,
        emblemRes = R.drawable.ic_heart_filled,
        coverSceneRes = R.drawable.cover_carle_00_favorites,
        emblemTintRes = R.color.accent_danger
    )

    val WHALE_SUN = ClothPalette(
        startColorRes = R.color.cloth_slate_start,
        endColorRes = R.color.cloth_slate_end,
        inkColorRes = R.color.cloth_slate_ink,
        emblemRes = R.drawable.ic_emblem_star,
        coverSceneRes = R.drawable.cover_carle_01_whale_sun
    )

    val FOX_MOON = ClothPalette(
        startColorRes = R.color.cloth_indigo_start,
        endColorRes = R.color.cloth_indigo_end,
        inkColorRes = R.color.cloth_indigo_ink,
        emblemRes = R.drawable.ic_emblem_moon,
        coverSceneRes = R.drawable.cover_carle_02_fox_moon
    )

    val LION_SUN = ClothPalette(
        startColorRes = R.color.cloth_oat_start,
        endColorRes = R.color.cloth_oat_end,
        inkColorRes = R.color.cloth_oat_ink,
        emblemRes = R.drawable.ic_emblem_star,
        coverSceneRes = R.drawable.cover_carle_06_lion
    )

    val BALLOON_CLOUDS = ClothPalette(
        startColorRes = R.color.cloth_rose_start,
        endColorRes = R.color.cloth_rose_end,
        inkColorRes = R.color.cloth_rose_ink,
        emblemRes = R.drawable.ic_emblem_book,
        coverSceneRes = R.drawable.cover_carle_03_balloon_clouds
    )

    val OWL_MOON = ClothPalette(
        startColorRes = R.color.cloth_lavender_start,
        endColorRes = R.color.cloth_lavender_end,
        inkColorRes = R.color.cloth_lavender_ink,
        emblemRes = R.drawable.ic_emblem_moon,
        coverSceneRes = R.drawable.cover_carle_04_owl_moon
    )

    val BUTTERFLY = ClothPalette(
        startColorRes = R.color.cloth_apricot_start,
        endColorRes = R.color.cloth_apricot_end,
        inkColorRes = R.color.cloth_apricot_ink,
        emblemRes = R.drawable.ic_emblem_headphones,
        coverSceneRes = R.drawable.cover_carle_05_butterfly
    )

    val SAILBOAT_SEA = ClothPalette(
        startColorRes = R.color.cloth_slate_start,
        endColorRes = R.color.cloth_slate_end,
        inkColorRes = R.color.cloth_slate_ink,
        emblemRes = R.drawable.ic_emblem_book,
        coverSceneRes = R.drawable.cover_carle_08_sailboat
    )

    val GIRAFFE_STARS = ClothPalette(
        startColorRes = R.color.cloth_oat_start,
        endColorRes = R.color.cloth_oat_end,
        inkColorRes = R.color.cloth_oat_ink,
        emblemRes = R.drawable.ic_emblem_star,
        coverSceneRes = R.drawable.cover_carle_07_giraffe_stars
    )

    val ROCKET_COSMOS = ClothPalette(
        startColorRes = R.color.cloth_indigo_start,
        endColorRes = R.color.cloth_indigo_end,
        inkColorRes = R.color.cloth_indigo_ink,
        emblemRes = R.drawable.ic_emblem_star,
        coverSceneRes = R.drawable.cover_carle_10_rocket
    )

    val ELEPHANT_UMBRELLA = ClothPalette(
        startColorRes = R.color.cloth_slate_start,
        endColorRes = R.color.cloth_slate_end,
        inkColorRes = R.color.cloth_slate_ink,
        emblemRes = R.drawable.ic_emblem_headphones,
        coverSceneRes = R.drawable.cover_carle_13_elephant
    )

    val ROOSTER_MORNING = ClothPalette(
        startColorRes = R.color.cloth_rose_start,
        endColorRes = R.color.cloth_rose_end,
        inkColorRes = R.color.cloth_rose_ink,
        emblemRes = R.drawable.ic_emblem_clock,
        coverSceneRes = R.drawable.cover_carle_12_rooster
    )

    val CAT_ROOFTOP = ClothPalette(
        startColorRes = R.color.cloth_indigo_start,
        endColorRes = R.color.cloth_indigo_end,
        inkColorRes = R.color.cloth_indigo_ink,
        emblemRes = R.drawable.ic_emblem_moon,
        coverSceneRes = R.drawable.cover_carle_11_cat_rooftop
    )

    val TRAIN_HILLS = ClothPalette(
        startColorRes = R.color.cloth_apricot_start,
        endColorRes = R.color.cloth_apricot_end,
        inkColorRes = R.color.cloth_apricot_ink,
        emblemRes = R.drawable.ic_emblem_clock,
        coverSceneRes = R.drawable.cover_carle_09_train
    )

    val PENGUIN_ICE = ClothPalette(
        startColorRes = R.color.cloth_slate_start,
        endColorRes = R.color.cloth_slate_end,
        inkColorRes = R.color.cloth_slate_ink,
        emblemRes = R.drawable.ic_emblem_book,
        coverSceneRes = R.drawable.cover_carle_14_penguin
    )

    val CASTLE_RAINBOW = ClothPalette(
        startColorRes = R.color.cloth_lavender_start,
        endColorRes = R.color.cloth_lavender_end,
        inkColorRes = R.color.cloth_lavender_ink,
        emblemRes = R.drawable.ic_emblem_book,
        coverSceneRes = R.drawable.cover_carle_15_castle_rainbow
    )

    // 15 套昼夜与冷暖交错排列的艾瑞·卡尔手绘色纸拼贴通用封面池（+1 套宝贝最爱专属 = 16 套）
    private val GENERAL_PALETTES = listOf(
        WHALE_SUN,
        FOX_MOON,
        LION_SUN,
        BALLOON_CLOUDS,
        OWL_MOON,
        BUTTERFLY,
        SAILBOAT_SEA,
        GIRAFFE_STARS,
        ROCKET_COSMOS,
        ELEPHANT_UMBRELLA,
        ROOSTER_MORNING,
        CAT_ROOFTOP,
        TRAIN_HILLS,
        PENGUIN_ICE,
        CASTLE_RAINBOW
    )

    val PRESET_PALETTES: List<ClothPalette>
        get() = GENERAL_PALETTES

    private val bitmapCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    /**
     * 按专辑唯一路径 (dirPath) 缓存“列表级防碰撞”分配后的封面索引，
     * 确保同一本故事在首页、合集、专辑、续播条、迷你播放器和全屏播放器始终展示同一张封面，
     * 同时保证同一书架/合集列表内的相邻与同屏卡片绝不撞图。
     */
    private val assignedPaletteByPath = ConcurrentHashMap<String, Int>()

    /** 用户手动覆盖的内置封面索引 ("preset:<idx>") */
    private val customPresetByPath = ConcurrentHashMap<String, Int>()

    /** 用户手动从相册选择的私有封面文件路径 ("file:<path>") */
    private val customFileByPath = ConcurrentHashMap<String, String>()

    fun syncCustomCovers(prefs: StoryPrefs) {
        val nextPresets = HashMap<String, Int>()
        val nextFiles = HashMap<String, String>()
        prefs.getCustomCovers().forEach { (path, spec) ->
            when {
                spec.startsWith("preset:") -> {
                    val idx = spec.removePrefix("preset:").toIntOrNull()
                    if (idx != null && idx in GENERAL_PALETTES.indices) {
                        nextPresets[path] = idx
                    }
                }
                spec.startsWith("file:") -> {
                    val fPath = spec.removePrefix("file:")
                    if (fPath.isNotEmpty() && File(fPath).isFile) {
                        nextFiles[path] = fPath
                    }
                }
            }
        }
        customPresetByPath.clear()
        customPresetByPath.putAll(nextPresets)
        customFileByPath.clear()
        customFileByPath.putAll(nextFiles)
    }

    fun hasCustomOverride(albumPath: String?): Boolean {
        if (albumPath.isNullOrEmpty()) return false
        return customPresetByPath.containsKey(albumPath) || customFileByPath.containsKey(albumPath)
    }

    /**
     * 封面实图文件解析优先级：
     * 1. 家长手动从相册挑选的私有图片（最高优先）
     * 2. 若家长手动指定了内置拼贴画，则返回 null 让内置图生效（覆盖本地 cover.jpg）
     * 3. 否则返回专辑目录下自带的 cover.jpg / cover.png / cover.webp
     */
    fun resolveEffectiveCoverFile(albumPath: String?, localCoverFilePath: String?): String? {
        if (!albumPath.isNullOrEmpty()) {
            customFileByPath[albumPath]?.let { customPath ->
                if (File(customPath).isFile) return customPath
            }
            if (customPresetByPath.containsKey(albumPath)) {
                return null
            }
        }
        return localCoverFilePath
    }

    fun resolveCurrentPresetIndex(albumPath: String?, rawName: String): Int {
        if (!albumPath.isNullOrEmpty()) {
            if (customFileByPath.containsKey(albumPath)) return -1
            customPresetByPath[albumPath]?.takeIf { it in GENERAL_PALETTES.indices }?.let { return it }
            assignedPaletteByPath[albumPath]?.takeIf { it in GENERAL_PALETTES.indices }?.let { return it }
        }
        val clean = StoryRepository.cleanAlbumDisplayName(rawName)
        return (fnv1aHash(clean) % GENERAL_PALETTES.size.toUInt()).toInt()
    }

    fun evictLocalCover(path: String?) {
        if (path.isNullOrEmpty()) return
        val prefix = "$path@"
        bitmapCache.snapshot().keys
            .filter { it.startsWith(prefix) }
            .forEach { bitmapCache.remove(it) }
    }

    /**
     * 在扫描完所有首页专辑及每个合集的子专辑后统一执行：
     * - 保留 FNV-1a 书名哈希作为首选封面，保证稳定性；
     * - 若首选封面在最近 windowSize（最多 8 本，覆盖手机端整屏 2×4 视口）内已被邻近书目使用，
     *   则自动挑选距离上次出现最远（最久未用）且按哈希确定性打破平局的封面；
     * - 跳过「宝贝最爱」和自带本地 cover.jpg 实图的专辑，不浪费默认插画槽位。
     */
    fun assignCoversForShelves(topLevelAlbums: List<StoryAlbum>) {
        val nextMap = HashMap<String, Int>()
        assignOrderedList(topLevelAlbums, nextMap)
        topLevelAlbums.forEach { album ->
            if (album.subAlbums.isNotEmpty()) {
                assignOrderedList(album.subAlbums, nextMap, pinnedHeaderIdx = nextMap[album.dirPath])
            }
        }
        assignedPaletteByPath.clear()
        assignedPaletteByPath.putAll(nextMap)
    }

    private fun assignOrderedList(
        list: List<StoryAlbum>,
        out: MutableMap<String, Int>,
        pinnedHeaderIdx: Int? = null
    ) {
        val poolSize = GENERAL_PALETTES.size
        if (poolSize <= 0 || list.isEmpty()) return
        val windowSize = minOf(poolSize - 1, 8)
        val lastSeenAt = IntArray(poolSize) { -10000 }
        if (pinnedHeaderIdx != null && pinnedHeaderIdx in 0 until poolSize) {
            // 让合集前几屏分册也避开顶部固定展示的合集封面
            lastSeenAt[pinnedHeaderIdx] = 0
        }
        var visualSlot = 0

        for (album in list) {
            if (album.dirPath == StoryRepository.FAVORITES_ALBUM_PATH) continue
            // 本地自带 cover.jpg 等实图时无需占用默认插画的防碰撞槽位
            if (!album.coverFilePath.isNullOrEmpty()) continue

            val clean = StoryRepository.cleanAlbumDisplayName(album.name)
            val preferred = (fnv1aHash(clean) % poolSize.toUInt()).toInt()

            val chosen = if (visualSlot - lastSeenAt[preferred] > windowSize) {
                preferred
            } else {
                var bestIdx = preferred
                var bestGap = -1
                var bestOffset = Int.MAX_VALUE
                for (candidate in 0 until poolSize) {
                    val gap = visualSlot - lastSeenAt[candidate]
                    val offset = (candidate - preferred + poolSize) % poolSize
                    if (gap > bestGap || (gap == bestGap && offset < bestOffset)) {
                        bestGap = gap
                        bestIdx = candidate
                        bestOffset = offset
                    }
                }
                bestIdx
            }

            lastSeenAt[chosen] = visualSlot
            out[album.dirPath] = chosen
            visualSlot++
        }
    }

    fun forAlbum(album: StoryAlbum): ClothPalette {
        val isFav = album.dirPath == StoryRepository.FAVORITES_ALBUM_PATH
        return forAlbumName(
            rawName = album.name,
            isFavorites = isFav,
            isCollection = album.isCollection,
            albumPath = album.dirPath
        )
    }

    /**
     * 优先级：用户手选内置封面 > 列表级防重分配结果 > FNV-1a 书名稳定映射，
     * 保证同一本故事在首页、合集、专辑与播放器中始终保持一致封面。
     */
    fun forAlbumName(
        rawName: String,
        isFavorites: Boolean = false,
        isCollection: Boolean = false,
        albumPath: String? = null
    ): ClothPalette {
        if (isFavorites) return ROSE
        val customIdx = albumPath?.let { customPresetByPath[it] }
            ?.takeIf { it in GENERAL_PALETTES.indices }
        val assignedIdx = albumPath?.let { assignedPaletteByPath[it] }
            ?.takeIf { it in GENERAL_PALETTES.indices }
        val idx = customIdx ?: assignedIdx ?: run {
            val clean = StoryRepository.cleanAlbumDisplayName(rawName)
            val hash = fnv1aHash(clean)
            (hash % GENERAL_PALETTES.size.toUInt()).toInt()
        }
        val base = GENERAL_PALETTES[idx]
        return if (isCollection) base.copy(emblemRes = R.drawable.ic_emblem_book) else base
    }

    private fun fnv1aHash(input: String): UInt {
        var h = 2166136261u
        for (ch in input) {
            h = h xor ch.code.toUInt()
            h *= 16777619u
        }
        return h
    }

    fun buildRoundedContainerDrawable(
        context: Context,
        palette: ClothPalette,
        cornerRadiusDp: Float = 16f
    ): Drawable {
        val r = cornerRadiusDp * context.resources.displayMetrics.density
        val start = ContextCompat.getColor(context, palette.startColorRes)
        val end = ContextCompat.getColor(context, palette.endColorRes)
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(start, end)
        ).apply {
            cornerRadius = r
        }
    }

    fun buildPillDrawable(
        context: Context,
        palette: ClothPalette
    ): Drawable {
        val density = context.resources.displayMetrics.density
        val fill = ContextCompat.getColor(context, palette.pillBgColorRes)
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f * density
            setColor(fill)
        }
    }

    fun buildBookDrawable(
        context: Context,
        palette: ClothPalette,
        leftRadiusDp: Float = 16f,
        rightRadiusDp: Float = 16f
    ): Drawable {
        val density = context.resources.displayMetrics.density
        val l = leftRadiusDp * density
        val r = rightRadiusDp * density
        val start = ContextCompat.getColor(context, palette.startColorRes)
        val end = ContextCompat.getColor(context, palette.endColorRes)
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(start, end)
        ).apply {
            cornerRadii = floatArrayOf(l, l, r, r, r, r, l, l)
        }
    }

    fun buildInsetBorderDrawable(
        context: Context,
        palette: ClothPalette,
        leftRadiusDp: Float = 4f,
        rightRadiusDp: Float = 10f
    ): Drawable {
        val density = context.resources.displayMetrics.density
        val l = leftRadiusDp * density
        val r = rightRadiusDp * density
        val ink = ContextCompat.getColor(context, palette.inkColorRes)
        val strokeColor = ColorUtils.setAlphaComponent(ink, 42)
        return GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            setStroke((1f * density).toInt().coerceAtLeast(1), strokeColor)
            cornerRadii = floatArrayOf(l, l, r, r, r, r, l, l)
        }
    }

    fun loadLocalCover(path: String?, maxDimPx: Int = 512): Bitmap? {
        if (path.isNullOrEmpty()) return null
        val cacheKey = "$path@$maxDimPx"
        bitmapCache.get(cacheKey)?.let { return it }
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
            var sample = 1
            while (opts.outWidth / sample > maxDimPx * 2 || opts.outHeight / sample > maxDimPx * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(path, decodeOpts)?.also { bmp ->
                bitmapCache.put(cacheKey, bmp)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 按与书架/播放器完全一致的 4 级优先级加载专辑封面 Bitmap，用于锁屏媒体卡片与下拉通知栏：
     * 用户手选相册图 > 用户手选内置拼贴图 > 本地 cover.jpg > 防碰撞自动分配拼贴图。
     */
    fun loadCoverBitmap(
        context: Context,
        albumPath: String?,
        rawAlbumName: String,
        coverFilePath: String? = null,
        isFavorites: Boolean = false,
        isCollection: Boolean = false,
        maxDimPx: Int = 512
    ): Bitmap? {
        val effectiveFile = resolveEffectiveCoverFile(albumPath, coverFilePath)
        loadLocalCover(effectiveFile, maxDimPx)?.let { return it }

        val palette = forAlbumName(rawAlbumName, isFavorites, isCollection, albumPath)
        val resId = palette.coverSceneRes
        val cacheKey = "res:$resId@$maxDimPx"
        bitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }

        return try {
            val res = context.resources
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(res, resId, bounds)
            var sample = 1
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                while (bounds.outWidth / sample > maxDimPx * 2 || bounds.outHeight / sample > maxDimPx * 2) {
                    sample *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeResource(res, resId, decodeOpts)?.also { bmp ->
                bitmapCache.put(cacheKey, bmp)
            }
        } catch (_: Exception) {
            null
        }
    }
}
