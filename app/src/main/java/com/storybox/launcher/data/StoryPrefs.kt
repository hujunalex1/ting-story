package com.storybox.launcher.data

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class StoryPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("storybox_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    // --- Parent PIN (default: 1234, please change in Parent Control) ---
    var parentPin: String
        get() = prefs.getString("parent_pin", "1234") ?: "1234"
        set(value) = prefs.edit().putString("parent_pin", value).apply()

    // --- Daily Usage Limit (in minutes, 0 = unlimited) ---
    var dailyLimitEnabled: Boolean
        get() = prefs.getBoolean("daily_limit_enabled", true)
        set(value) = prefs.edit().putBoolean("daily_limit_enabled", value).apply()

    var dailyLimitMinutes: Int
        get() = prefs.getInt("daily_limit_minutes", 60)
        set(value) = prefs.edit().putInt("daily_limit_minutes", value).apply()

    // Extra bonus minutes granted today
    var todayBonusMinutes: Int
        get() {
            resetIfNewDay()
            return prefs.getInt("today_bonus_minutes", 0)
        }
        set(value) {
            resetIfNewDay()
            prefs.edit().putInt("today_bonus_minutes", value).apply()
        }

    // Used seconds today
    var todayUsedSeconds: Long
        get() {
            resetIfNewDay()
            return prefs.getLong("today_used_seconds", 0L)
        }
        set(value) {
            resetIfNewDay()
            prefs.edit().putLong("today_used_seconds", value).apply()
        }

    fun addUsedSeconds(seconds: Long) {
        resetIfNewDay()
        val current = prefs.getLong("today_used_seconds", 0L)
        prefs.edit().putLong("today_used_seconds", current + seconds).apply()
    }

    fun resetTodayUsage() {
        prefs.edit()
            .putString("usage_date", todayDateStr())
            .putLong("today_used_seconds", 0L)
            .putInt("today_bonus_minutes", 0)
            .apply()
    }

    fun getRemainingSecondsToday(): Long {
        if (!dailyLimitEnabled || dailyLimitMinutes <= 0) return Long.MAX_VALUE
        val totalAllowedSec = (dailyLimitMinutes + todayBonusMinutes) * 60L
        return (totalAllowedSec - todayUsedSeconds).coerceAtLeast(0L)
    }

    fun isDailyLimitReached(): Boolean {
        if (!dailyLimitEnabled || dailyLimitMinutes <= 0) return false
        return getRemainingSecondsToday() <= 0L
    }

    // --- Bedtime / Quiet Hours ---
    var bedtimeEnabled: Boolean
        get() = prefs.getBoolean("bedtime_enabled", false)
        set(value) = prefs.edit().putBoolean("bedtime_enabled", value).apply()

    var bedtimeStartHour: Int
        get() = prefs.getInt("bedtime_start_hour", 21)
        set(value) = prefs.edit().putInt("bedtime_start_hour", value).apply()

    var bedtimeStartMinute: Int
        get() = prefs.getInt("bedtime_start_min", 30)
        set(value) = prefs.edit().putInt("bedtime_start_min", value).apply()

    var bedtimeEndHour: Int
        get() = prefs.getInt("bedtime_end_hour", 7)
        set(value) = prefs.edit().putInt("bedtime_end_hour", value).apply()

    var bedtimeEndMinute: Int
        get() = prefs.getInt("bedtime_end_min", 0)
        set(value) = prefs.edit().putInt("bedtime_end_min", value).apply()

    fun isInBedtimeNow(): Boolean {
        if (!bedtimeEnabled) return false
        val cal = Calendar.getInstance()
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val startMin = bedtimeStartHour * 60 + bedtimeStartMinute
        val endMin = bedtimeEndHour * 60 + bedtimeEndMinute
        return if (startMin < endMin) {
            nowMin in startMin until endMin
        } else {
            nowMin >= startMin || nowMin < endMin
        }
    }

    // --- Max Volume Protection (percentage 30..100) ---
    var maxVolumeEnabled: Boolean
        get() = prefs.getBoolean("max_volume_enabled", true)
        set(value) = prefs.edit().putBoolean("max_volume_enabled", value).apply()

    var maxVolumePercent: Int
        get() = prefs.getInt("max_volume_percent", 70)
        set(value) = prefs.edit().putInt("max_volume_percent", value).apply()

    // --- Playback Progress & Last Played ---
    var lastPlayedTrackPath: String?
        get() = prefs.getString("last_track_path", null)
        set(value) = prefs.edit().putString("last_track_path", value).apply()

    var lastPlayedAlbumPath: String?
        get() = prefs.getString("last_album_path", null)
        set(value) = prefs.edit().putString("last_album_path", value).apply()

    var lastPlayedAlbumName: String?
        get() = prefs.getString("last_album_name", null)
        set(value) = prefs.edit().putString("last_album_name", value).apply()

    var lastPlayedTrackTitle: String?
        get() = prefs.getString("last_track_title", null)
        set(value) = prefs.edit().putString("last_track_title", value).apply()

    fun saveTrackPosition(filePath: String, positionMs: Long, durationMs: Long) {
        val editor = prefs.edit()
        editor.putLong("pos_$filePath", positionMs)
        if (durationMs > 0) {
            editor.putLong("dur_$filePath", durationMs)
            if (positionMs >= durationMs - 3000) {
                editor.putBoolean("done_$filePath", true)
            }
        }
        editor.apply()
    }

    fun getTrackPosition(filePath: String): Long = prefs.getLong("pos_$filePath", 0L)
    fun getTrackDuration(filePath: String): Long = prefs.getLong("dur_$filePath", 0L)
    fun isTrackCompleted(filePath: String): Boolean = prefs.getBoolean("done_$filePath", false)
    fun markTrackCompleted(filePath: String) {
        prefs.edit().putBoolean("done_$filePath", true).putLong("pos_$filePath", 0L).apply()
    }

    fun saveAlbumLastTrack(albumPath: String, trackPath: String) {
        prefs.edit().putString("album_last_$albumPath", trackPath).apply()
    }

    fun getAlbumLastTrack(albumPath: String): String? =
        prefs.getString("album_last_$albumPath", null)

    // --- Playback Speed & Loop ---
    var playbackSpeed: Float
        get() = prefs.getFloat("playback_speed", 1.0f)
        set(value) = prefs.edit().putFloat("playback_speed", value).apply()

    var repeatOne: Boolean
        get() = prefs.getBoolean("repeat_one", false)
        set(value) = prefs.edit().putBoolean("repeat_one", value).apply()

    // --- 宝贝最爱收藏列表（按收藏倒序持久化） ---
    fun getFavoriteTrackPaths(): List<String> {
        val json = prefs.getString("favorite_tracks_json", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<String>>() {}.type
            val raw: List<String>? = gson.fromJson(json, type)
            raw?.filterNotNull().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun isFavoriteTrack(filePath: String): Boolean =
        getFavoriteTrackPaths().contains(filePath)

    fun setFavoriteTrack(filePath: String, favorite: Boolean) {
        val list = getFavoriteTrackPaths().toMutableList()
        list.remove(filePath)
        if (favorite) {
            list.add(0, filePath)
        }
        prefs.edit().putString("favorite_tracks_json", gson.toJson(list)).apply()
    }

    fun toggleFavoriteTrack(filePath: String): Boolean {
        val next = !isFavoriteTrack(filePath)
        setFavoriteTrack(filePath, next)
        return next
    }

    // --- 宝贝最爱：整本故事书（专辑/合集）收藏列表（按收藏倒序持久化） ---
    fun getFavoriteAlbumPaths(): List<String> {
        val json = prefs.getString("favorite_albums_json", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<String>>() {}.type
            val raw: List<String>? = gson.fromJson(json, type)
            raw?.filterNotNull().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun isFavoriteAlbum(albumPath: String): Boolean =
        getFavoriteAlbumPaths().contains(albumPath)

    fun setFavoriteAlbum(albumPath: String, favorite: Boolean) {
        val list = getFavoriteAlbumPaths().toMutableList()
        list.remove(albumPath)
        if (favorite) {
            list.add(0, albumPath)
        }
        prefs.edit().putString("favorite_albums_json", gson.toJson(list)).apply()
    }

    fun toggleFavoriteAlbum(albumPath: String): Boolean {
        val next = !isFavoriteAlbum(albumPath)
        setFavoriteAlbum(albumPath, next)
        return next
    }

    // --- 自定义封面覆盖（"preset:<idx>" 或 "file:<path>"，按 albumPath 持久化） ---
    fun getCustomCovers(): Map<String, String> {
        val json = prefs.getString("custom_covers_json", null) ?: return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, String>>() {}.type
            val raw: Map<String, String>? = gson.fromJson(json, type)
            raw?.filterKeys { it.isNotEmpty() }?.filterValues { it.isNotEmpty() }.orEmpty()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun getCustomCover(albumPath: String): String? = getCustomCovers()[albumPath]

    fun setCustomCoverPreset(albumPath: String, presetIndex: Int) {
        val map = getCustomCovers().toMutableMap()
        map[albumPath] = "preset:$presetIndex"
        prefs.edit().putString("custom_covers_json", gson.toJson(map)).apply()
    }

    fun setCustomCoverFile(albumPath: String, filePath: String) {
        val map = getCustomCovers().toMutableMap()
        map[albumPath] = "file:$filePath"
        prefs.edit().putString("custom_covers_json", gson.toJson(map)).apply()
    }

    fun clearCustomCover(albumPath: String) {
        val map = getCustomCovers().toMutableMap()
        if (map.remove(albumPath) != null) {
            prefs.edit().putString("custom_covers_json", gson.toJson(map)).apply()
        }
    }

    private fun todayDateStr(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun resetIfNewDay() {
        val today = todayDateStr()
        val saved = prefs.getString("usage_date", "")
        if (saved != today) {
            prefs.edit()
                .putString("usage_date", today)
                .putLong("today_used_seconds", 0L)
                .putInt("today_bonus_minutes", 0)
                .apply()
        }
    }
}
