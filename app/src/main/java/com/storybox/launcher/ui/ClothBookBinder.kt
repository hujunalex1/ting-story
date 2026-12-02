package com.storybox.launcher.ui

import android.view.View
import android.widget.ImageView
import androidx.core.content.ContextCompat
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

        b.vStackEdge.visibility = if (album.isCollection) View.VISIBLE else View.GONE

        // 优先级：用户手选相册图 > 用户手选内置拼贴图 > 本地 cover.jpg > 防碰撞自动分配拼贴图
        val effectiveFile = ClothBookStyle.resolveEffectiveCoverFile(album.dirPath, album.coverFilePath)
        val realCover = ClothBookStyle.loadLocalCover(effectiveFile, maxDimPx = 480)
        b.ivCoverArt.clearColorFilter()
        b.ivCoverArt.scaleType = ImageView.ScaleType.CENTER_CROP
        if (realCover != null) {
            b.ivCoverArt.setImageBitmap(realCover)
        } else {
            b.ivCoverArt.setImageResource(palette.coverSceneRes)
        }

        b.playingBadge.visibility = if (isPlayingBook) View.VISIBLE else View.GONE

        b.tvAlbumName.text = StoryRepository.cleanAlbumDisplayName(album.name)

        // 底部柔和色胶囊（与绘本插画色调呼应，承载最核心的集数/合集/收藏信息）
        b.tvAlbumPill.background = ClothBookStyle.buildPillDrawable(ctx, palette)
        b.tvAlbumPill.setTextColor(ContextCompat.getColor(ctx, palette.pillInkColorRes))
        b.tvAlbumPill.text = when {
            isFavorites -> "收藏 · ${album.tracks.size}集"
            album.isCollection -> "${album.subAlbums.size} 部合集"
            album.completedCount > 0 -> "已听 ${album.completedCount}/${album.tracks.size}"
            else -> "共 ${album.tracks.size} 集"
        }

        // 右侧极轻弱化元信息：仅合集分册序号或网盘来源时显示，本地专辑保持纯白留白
        val metaText = when {
            isFavorites -> null
            collectionOrderNumber != null -> String.format("NO.%02d", collectionOrderNumber)
            album.sourceType != SourceType.LOCAL -> album.sourceType.shortLabel
            else -> null
        }
        if (metaText != null) {
            b.tvAlbumSource.visibility = View.VISIBLE
            b.tvAlbumSource.text = metaText
        } else {
            b.tvAlbumSource.visibility = View.GONE
        }
    }

    /**
     * 统一绑定专辑页、合集页与全屏播放器的绘本大封面（本地实图优先，缺省展示对应北欧几何插画）。
     */
    fun bindHeroCover(
        container: View,
        coverView: ImageView,
        rawAlbumName: String,
        coverFilePath: String? = null,
        isFavorites: Boolean = false,
        isCollection: Boolean = false,
        cornerRadiusDp: Float = 18f,
        maxDimPx: Int = 680,
        albumPath: String? = null
    ) {
        val ctx = container.context
        val palette = ClothBookStyle.forAlbumName(rawAlbumName, isFavorites, isCollection, albumPath)
        container.background = ClothBookStyle.buildRoundedContainerDrawable(ctx, palette, cornerRadiusDp)
        container.clipToOutline = true

        coverView.visibility = View.VISIBLE
        coverView.clearColorFilter()
        coverView.scaleType = ImageView.ScaleType.CENTER_CROP
        val effectiveFile = ClothBookStyle.resolveEffectiveCoverFile(albumPath, coverFilePath)
        val realCover = ClothBookStyle.loadLocalCover(effectiveFile, maxDimPx = maxDimPx)
        if (realCover != null) {
            coverView.setImageBitmap(realCover)
        } else {
            coverView.setImageResource(palette.coverSceneRes)
        }
    }

    /**
     * 统一绑定首页续播条与底部迷你播放器的圆角绘本缩略图。
     */
    fun bindMiniThumb(
        container: View,
        imageView: ImageView,
        rawAlbumName: String,
        coverFilePath: String? = null,
        isFavorites: Boolean = false,
        isCollection: Boolean = false,
        albumPath: String? = null
    ) {
        bindHeroCover(
            container = container,
            coverView = imageView,
            rawAlbumName = rawAlbumName,
            coverFilePath = coverFilePath,
            isFavorites = isFavorites,
            isCollection = isCollection,
            cornerRadiusDp = 12f,
            maxDimPx = 200,
            albumPath = albumPath
        )
    }
}
