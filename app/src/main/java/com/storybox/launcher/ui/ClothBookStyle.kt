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
import com.storybox.launcher.data.StoryRepository
import com.storybox.launcher.model.StoryAlbum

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
        coverSceneRes = R.drawable.cover_scene_bunny_lantern,
        emblemTintRes = R.color.accent_danger
    )

    val STARRY_BEARS = ClothPalette(
        startColorRes = R.color.cloth_indigo_start,
        endColorRes = R.color.cloth_indigo_end,
        inkColorRes = R.color.cloth_indigo_ink,
        emblemRes = R.drawable.ic_emblem_moon,
        coverSceneRes = R.drawable.cover_scene_starry_bears
    )

    val OCEAN_BOAT = ClothPalette(
        startColorRes = R.color.cloth_slate_start,
        endColorRes = R.color.cloth_slate_end,
        inkColorRes = R.color.cloth_slate_ink,
        emblemRes = R.drawable.ic_emblem_book,
        coverSceneRes = R.drawable.cover_scene_ocean_boat
    )

    val MISTY_DEER = ClothPalette(
        startColorRes = R.color.cloth_oat_start,
        endColorRes = R.color.cloth_oat_end,
        inkColorRes = R.color.cloth_oat_ink,
        emblemRes = R.drawable.ic_emblem_star,
        coverSceneRes = R.drawable.cover_scene_misty_deer
    )

    val FOREST_COTTAGE = ClothPalette(
        startColorRes = R.color.cloth_apricot_start,
        endColorRes = R.color.cloth_apricot_end,
        inkColorRes = R.color.cloth_apricot_ink,
        emblemRes = R.drawable.ic_emblem_headphones,
        coverSceneRes = R.drawable.cover_scene_forest_cottage
    )

    val OWL_MOONLIGHT = ClothPalette(
        startColorRes = R.color.cloth_lavender_start,
        endColorRes = R.color.cloth_lavender_end,
        inkColorRes = R.color.cloth_lavender_ink,
        emblemRes = R.drawable.ic_emblem_moon,
        coverSceneRes = R.drawable.cover_scene_owl_moonlight
    )

    val WHALE_CLOUDS = ClothPalette(
        startColorRes = R.color.cloth_indigo_start,
        endColorRes = R.color.cloth_indigo_end,
        inkColorRes = R.color.cloth_indigo_ink,
        emblemRes = R.drawable.ic_emblem_star,
        coverSceneRes = R.drawable.cover_scene_whale_clouds
    )

    val SQUIRREL_AUTUMN = ClothPalette(
        startColorRes = R.color.cloth_oat_start,
        endColorRes = R.color.cloth_oat_end,
        inkColorRes = R.color.cloth_oat_ink,
        emblemRes = R.drawable.ic_emblem_clock,
        coverSceneRes = R.drawable.cover_scene_squirrel_autumn
    )

    private val GENERAL_PALETTES = listOf(
        STARRY_BEARS,
        OCEAN_BOAT,
        MISTY_DEER,
        FOREST_COTTAGE,
        OWL_MOONLIGHT,
        WHALE_CLOUDS,
        SQUIRREL_AUTUMN
    )

    private val bitmapCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun forAlbum(album: StoryAlbum): ClothPalette {
        val isFav = album.dirPath == StoryRepository.FAVORITES_ALBUM_PATH
        return forAlbumName(album.name, isFavorites = isFav, isCollection = album.isCollection)
    }

    /**
     * 按清洗后的书名使用 FNV-1a 稳定映射到水彩绘本插画与柔和胶囊配色，
     * 保证同一本故事在首页、合集、专辑与播放器中始终保持一致封面。
     */
    fun forAlbumName(
        rawName: String,
        isFavorites: Boolean = false,
        isCollection: Boolean = false
    ): ClothPalette {
        if (isFavorites) return ROSE
        val clean = StoryRepository.cleanAlbumDisplayName(rawName)
        val hash = fnv1aHash(clean)
        val idx = (hash % GENERAL_PALETTES.size.toUInt()).toInt()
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
}
