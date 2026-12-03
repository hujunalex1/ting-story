package com.storybox.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import com.storybox.launcher.service.StoryPlaybackService
import com.storybox.launcher.ui.ClothBookStyle
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * 家长手动更换故事封面存储服务：
 * - 支持将手机相册选中的图片居中裁切为 640×640 方形 WebP 存入 App 私有目录；
 * - 支持切换内置 15 套拼贴插画或一键恢复自动防重分配，并自动清理过期私有图片文件。
 */
object CustomCoverStore {

    private const val COVER_DIR = "custom_covers"
    private const val TARGET_SIZE = 640

    fun saveFromGalleryUri(
        context: Context,
        prefs: StoryPrefs,
        albumPath: String,
        uri: Uri
    ): String? {
        val decoded = decodeScaledBitmap(context, uri, TARGET_SIZE) ?: return null
        val square = centerCropAndScale(decoded, TARGET_SIZE)
        if (square !== decoded) decoded.recycle()

        val dir = File(context.filesDir, COVER_DIR).apply { if (!exists()) mkdirs() }
        val outFile = File(dir, "${hashPath(albumPath)}.webp")
        return try {
            FileOutputStream(outFile).use { fos ->
                val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                square.compress(format, 86, fos)
            }
            square.recycle()
            val savedPath = outFile.absolutePath
            ClothBookStyle.evictLocalCover(savedPath)
            prefs.setCustomCoverFile(albumPath, savedPath)
            ClothBookStyle.syncCustomCovers(prefs)
            StoryPlaybackService.notifyCoverUpdated()
            savedPath
        } catch (_: Exception) {
            square.recycle()
            null
        }
    }

    fun selectBuiltinPreset(prefs: StoryPrefs, albumPath: String, presetIndex: Int) {
        deletePrivateFileIfAny(prefs, albumPath)
        prefs.setCustomCoverPreset(albumPath, presetIndex)
        ClothBookStyle.syncCustomCovers(prefs)
        StoryPlaybackService.notifyCoverUpdated()
    }

    fun resetToAuto(prefs: StoryPrefs, albumPath: String) {
        deletePrivateFileIfAny(prefs, albumPath)
        prefs.clearCustomCover(albumPath)
        ClothBookStyle.syncCustomCovers(prefs)
        StoryPlaybackService.notifyCoverUpdated()
    }

    private fun deletePrivateFileIfAny(prefs: StoryPrefs, albumPath: String) {
        val existing = prefs.getCustomCover(albumPath) ?: return
        if (existing.startsWith("file:")) {
            val filePath = existing.removePrefix("file:")
            ClothBookStyle.evictLocalCover(filePath)
            try {
                File(filePath).delete()
            } catch (_: Exception) {
            }
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, minEdge: Int): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    if (w > 0 && h > 0) {
                        val shortEdge = minOf(w, h)
                        if (shortEdge > minEdge * 2) {
                            val scale = (minEdge * 2f) / shortEdge
                            decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
                        }
                    }
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
                var sample = 1
                val shortEdge = minOf(bounds.outWidth, bounds.outHeight)
                while (shortEdge / (sample * 2) >= minEdge) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun centerCropAndScale(src: Bitmap, size: Int): Bitmap {
        val w = src.width
        val h = src.height
        val side = minOf(w, h)
        val x = (w - side) / 2
        val y = (h - side) / 2
        val cropped = if (w != h) Bitmap.createBitmap(src, x, y, side, side) else src
        val scaled = if (cropped.width != size) {
            Bitmap.createScaledBitmap(cropped, size, size, true)
        } else {
            cropped
        }
        if (cropped !== src && cropped !== scaled) cropped.recycle()
        return scaled
    }

    private fun hashPath(path: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(path.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
