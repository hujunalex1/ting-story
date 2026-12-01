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
import kotlin.math.abs

data class ClothPalette(
    @ColorRes val startColorRes: Int,
    @ColorRes val endColorRes: Int,
    @ColorRes val inkColorRes: Int,
    @DrawableRes val emblemRes: Int,
    @ColorRes val emblemTintRes: Int = inkColorRes
)

object ClothBookStyle {

    val ROSE = ClothPalette(
        startColorRes = R.color.cloth_rose_start,
        endColorRes = R.color.cloth_rose_end,
        inkColorRes = R.color.cloth_rose_ink,
        emblemRes = R.drawable.ic_heart_filled,
        emblemTintRes = R.color.accent_danger
    )

    val INDIGO = ClothPalette(
        startColorRes = R.color.cloth_indigo_start,
        endColorRes = R.color.cloth_indigo_end,
        inkColorRes = R.color.cloth_indigo_ink,
        emblemRes = R.drawable.ic_emblem_book
    )

    val OAT = ClothPalette(
        startColorRes = R.color.cloth_oat_start,
        endColorRes = R.color.cloth_oat_end,
        inkColorRes = R.color.cloth_oat_ink,
        emblemRes = R.drawable.ic_emblem_headphones
    )

    val APRICOT = ClothPalette(
        startColorRes = R.color.cloth_apricot_start,
        endColorRes = R.color.cloth_apricot_end,
        inkColorRes = R.color.cloth_apricot_ink,
        emblemRes = R.drawable.ic_emblem_star
    )

    val LAVENDER = ClothPalette(
        startColorRes = R.color.cloth_lavender_start,
        endColorRes = R.color.cloth_lavender_end,
        inkColorRes = R.color.cloth_lavender_ink,
        emblemRes = R.drawable.ic_emblem_moon
    )

    val SLATE = ClothPalette(
        startColorRes = R.color.cloth_slate_start,
        endColorRes = R.color.cloth_slate_end,
        inkColorRes = R.color.cloth_slate_ink,
        emblemRes = R.drawable.ic_emblem_clock
    )

    private val GENERAL_PALETTES = listOf(INDIGO, OAT, APRICOT, LAVENDER, SLATE)

    private val bitmapCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun forAlbum(album: StoryAlbum): ClothPalette {
        val isFav = album.dirPath == StoryRepository.FAVORITES_ALBUM_PATH
        return forAlbumName(album.name, isFavorites = isFav, isCollection = album.isCollection)
    }

    /**
     * 按清洗后的书名稳定映射精装布面配色与中性徽记（重启不跳色，同一本书全站一致）。
     */
    fun forAlbumName(
        rawName: String,
        isFavorites: Boolean = false,
        isCollection: Boolean = false
    ): ClothPalette {
        if (isFavorites) return ROSE
        val clean = StoryRepository.cleanAlbumDisplayName(rawName)
        val idx = abs(clean.hashCode()) % GENERAL_PALETTES.size
        val base = GENERAL_PALETTES[idx]
        return if (isCollection) base.copy(emblemRes = R.drawable.ic_emblem_book) else base
    }

    fun buildBookDrawable(
        context: Context,
        palette: ClothPalette,
        leftRadiusDp: Float = 8f,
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

    fun buildEmblemBadgeDrawable(context: Context): Drawable {
        val isNight = (context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (isNight) 0x26FFFFFF else 0x94FFFFFF.toInt())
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
