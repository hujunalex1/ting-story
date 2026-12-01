package com.storybox.launcher.ui

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.ImageView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.storybox.launcher.data.StoryRepository
import com.storybox.launcher.databinding.ItemAlbumCardBinding
import com.storybox.launcher.model.SourceType
import com.storybox.launcher.model.StoryAlbum

object ClothBookBinder {

    fun bindCard(
        b: ItemAlbumCardBinding,
        album: StoryAlbum,
        collectionOrderNumber: Int? = null,
        isPlayingBook: Boolean = false
    ) {
        val ctx = b.root.context
        val isFavorites = album.dirPath == StoryRepository.FAVORITES_ALBUM_PATH
        val palette = ClothBookStyle.forAlbum(album)
        val inkColor = ContextCompat.getColor(ctx, palette.inkColorRes)
        val emblemTint = ContextCompat.getColor(ctx, palette.emblemTintRes)

        b.vStackEdge.visibility = if (album.isCollection) View.VISIBLE else View.GONE

        b.bookCoverRoot.background = ClothBookStyle.buildBookDrawable(ctx, palette, 8f, 16f)
        b.bookCoverRoot.clipToOutline = true

        val realCover = ClothBookStyle.loadLocalCover(album.coverFilePath, maxDimPx = 440)
        if (realCover != null) {
            b.ivRealCover.visibility = View.VISIBLE
            b.ivRealCover.setImageBitmap(realCover)
            b.vRealCoverScrim.visibility = View.VISIBLE
            b.vRealCoverScrim.background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.TRANSPARENT, 0xCC182232.toInt())
            )
            b.vInsetFrame.visibility = View.GONE
            b.emblemBadge.visibility = View.GONE

            val lightInk = 0xFFFAF7F0.toInt()
            b.tvAlbumName.setTextColor(lightInk)
            b.tvAlbumCount.setTextColor(ColorUtils.setAlphaComponent(lightInk, 215))
            b.tvAlbumTag.setTextColor(lightInk)
            b.vClothRule.setBackgroundColor(ColorUtils.setAlphaComponent(lightInk, 96))
        } else {
            b.ivRealCover.visibility = View.GONE
            b.vRealCoverScrim.visibility = View.GONE
            b.vInsetFrame.visibility = View.VISIBLE
            b.vInsetFrame.background = ClothBookStyle.buildInsetBorderDrawable(ctx, palette, 4f, 10f)
            b.emblemBadge.visibility = View.VISIBLE
            b.emblemBadge.background = ClothBookStyle.buildEmblemBadgeDrawable(ctx)
            b.ivEmblem.setImageResource(palette.emblemRes)
            b.ivEmblem.setColorFilter(emblemTint)

            b.tvAlbumName.setTextColor(inkColor)
            b.tvAlbumCount.setTextColor(ColorUtils.setAlphaComponent(inkColor, 200))
            b.tvAlbumTag.setTextColor(ColorUtils.setAlphaComponent(inkColor, 195))
            b.vClothRule.setBackgroundColor(ColorUtils.setAlphaComponent(inkColor, 72))
        }

        b.tvAlbumName.text = StoryRepository.cleanAlbumDisplayName(album.name)

        if (isPlayingBook) {
            b.playingBadge.visibility = View.VISIBLE
            b.tvAlbumTag.visibility = View.GONE
        } else {
            b.playingBadge.visibility = View.GONE
            val tagText = when {
                isFavorites -> "收藏夹"
                album.isCollection -> "${album.subAlbums.size} 部合集"
                collectionOrderNumber != null -> String.format("NO.%02d", collectionOrderNumber)
                album.sourceType != SourceType.LOCAL -> album.sourceType.shortLabel
                else -> "本地"
            }
            b.tvAlbumTag.visibility = View.VISIBLE
            b.tvAlbumTag.text = tagText
        }

        b.tvAlbumCount.text = when {
            isFavorites -> "${album.tracks.size} 个喜欢的故事"
            album.isCollection -> {
                if (album.totalCompletedCount > 0) {
                    "${album.sourceType.shortLabel} · 已听 ${album.totalCompletedCount} 集"
                } else {
                    "${album.sourceType.shortLabel} · 合集"
                }
            }
            album.completedCount > 0 -> "${album.tracks.size} 集 · 已听 ${album.completedCount} 集"
            else -> "${album.tracks.size} 集"
        }
    }

    fun bindMiniThumb(
        container: View,
        emblemView: ImageView,
        rawAlbumName: String,
        isFavorites: Boolean = false,
        isCollection: Boolean = false
    ) {
        val ctx = container.context
        val palette = ClothBookStyle.forAlbumName(rawAlbumName, isFavorites, isCollection)
        container.background = ClothBookStyle.buildBookDrawable(ctx, palette, 6f, 10f)
        container.clipToOutline = true
        emblemView.setImageResource(palette.emblemRes)
        emblemView.setColorFilter(ContextCompat.getColor(ctx, palette.emblemTintRes))
    }
}
