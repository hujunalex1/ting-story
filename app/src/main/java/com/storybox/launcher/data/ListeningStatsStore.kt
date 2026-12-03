package com.storybox.launcher.data

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class AlbumDayStat(
    var name: String = "",
    var seconds: Long = 0L,
    var completedTracks: Int = 0
)

data class DailyListeningRecord(
    var date: String = "",
    var totalSeconds: Long = 0L,
    var completedTracks: Int = 0,
    var hourlySeconds: MutableMap<Int, Long> = mutableMapOf(),
    var albums: MutableMap<String, AlbumDayStat> = mutableMapOf()
)

data class DayBarSummary(
    val date: String,
    val weekdayLabel: String,
    val fullDayLabel: String,
    val isToday: Boolean,
    val totalSeconds: Long,
    val completedTracks: Int
)

data class TopAlbumSummary(
    val albumPath: String,
    val albumName: String,
    val totalSeconds: Long,
    val completedTracks: Int
)

data class WeeklyReport(
    val days: List<DayBarSummary>,
    val totalSeconds: Long,
    val averageSecondsPerDay: Long,
    val activeDays: Int,
    val completedTracks: Int,
    val topAlbums: List<TopAlbumSummary>,
    val peakPeriodLabel: String?
)

/**
 * 纯本地、极轻量的儿童收听历史记录仓库：
 * 按 yyyy-MM-dd 保留最近 30 天每日收听秒数、完播集数、时段分布与专辑偏好，用于家长中心「近 7 天收听小报」。
 */
class ListeningStatsStore(context: Context) {

    companion object {
        private const val PREF_NAME = "storybox_listening_stats"
        private const val KEY_DAILY_RECORDS = "daily_records_json"
        private const val KEY_CLEARED_DATE = "cleared_date"
        private const val MAX_RETAIN_DAYS = 30
        private const val FLUSH_TICK_INTERVAL = 10
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val lock = Any()

    private var loaded = false
    private val records = linkedMapOf<String, DailyListeningRecord>()
    private var unsavedTicks = 0

    fun recordListeningTick(albumPath: String, albumName: String, seconds: Long = 1L) {
        if (seconds <= 0L) return
        synchronized(lock) {
            ensureLoaded()
            val cal = Calendar.getInstance()
            val dateKey = formatDate(cal.time)
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val rec = records.getOrPut(dateKey) { DailyListeningRecord(date = dateKey) }
            rec.totalSeconds += seconds
            rec.hourlySeconds[hour] = (rec.hourlySeconds[hour] ?: 0L) + seconds

            if (albumPath.isNotEmpty()) {
                val cleanName = albumName.ifBlank { "未命名故事" }
                val stat = rec.albums.getOrPut(albumPath) { AlbumDayStat(name = cleanName) }
                if (cleanName.isNotEmpty()) stat.name = cleanName
                stat.seconds += seconds
            }

            unsavedTicks++
            if (unsavedTicks >= FLUSH_TICK_INTERVAL) {
                persistLocked()
            }
        }
    }

    fun recordTrackCompleted(albumPath: String, albumName: String) {
        synchronized(lock) {
            ensureLoaded()
            val dateKey = formatDate(Date())
            val rec = records.getOrPut(dateKey) { DailyListeningRecord(date = dateKey) }
            rec.completedTracks += 1

            if (albumPath.isNotEmpty()) {
                val cleanName = albumName.ifBlank { "未命名故事" }
                val stat = rec.albums.getOrPut(albumPath) { AlbumDayStat(name = cleanName) }
                if (cleanName.isNotEmpty()) stat.name = cleanName
                stat.completedTracks += 1
            }
            persistLocked()
        }
    }

    fun flush() {
        synchronized(lock) {
            if (!loaded || unsavedTicks == 0) return
            persistLocked()
        }
    }

    fun exportRawJson(): String {
        synchronized(lock) {
            ensureLoaded()
            return gson.toJson(records)
        }
    }

    fun restoreRawJson(rawJson: String) {
        synchronized(lock) {
            records.clear()
            parseInto(rawJson, records)
            loaded = true
            prefs.edit().remove(KEY_CLEARED_DATE).apply()
            persistLocked()
        }
    }

    fun clearAll() {
        synchronized(lock) {
            records.clear()
            loaded = true
            unsavedTicks = 0
            prefs.edit()
                .remove(KEY_DAILY_RECORDS)
                .putString(KEY_CLEARED_DATE, formatDate(Date()))
                .apply()
        }
    }

    /**
     * 汇总最近 7 天（含今天）的收听小报。
     * @param todayFallbackSeconds 若用户从旧版本升级、今天已在 StoryPrefs 记录了时长，自动取较大值对齐展示。
     */
    fun buildWeeklyReport(todayFallbackSeconds: Long = 0L): WeeklyReport {
        synchronized(lock) {
            ensureLoaded()

            val todayCal = Calendar.getInstance()
            val days = ArrayList<DayBarSummary>(7)
            val albumSecMap = linkedMapOf<String, Long>()
            val albumTrackMap = linkedMapOf<String, Int>()
            val albumNameMap = linkedMapOf<String, String>()
            val hourlyTotals = LongArray(24)

            var totalSec = 0L
            var totalCompleted = 0
            var activeDays = 0

            for (offset in 6 downTo 0) {
                val cal = (todayCal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, -offset)
                }
                val dateKey = formatDate(cal.time)
                val isToday = offset == 0
                val rec = records[dateKey]

                val rawSec = rec?.totalSeconds ?: 0L
                val clearedToday = prefs.getString(KEY_CLEARED_DATE, null) == dateKey
                val allowFallback = isToday && !clearedToday
                val daySec = if (allowFallback) maxOf(rawSec, todayFallbackSeconds.coerceAtLeast(0L)) else rawSec
                val dayCompleted = rec?.completedTracks ?: 0

                if (daySec > 0L) activeDays++
                totalSec += daySec
                totalCompleted += dayCompleted

                rec?.hourlySeconds?.forEach { (hour, sec) ->
                    if (hour in 0..23 && sec > 0L) {
                        hourlyTotals[hour] += sec
                    }
                }

                rec?.albums?.forEach { (path, stat) ->
                    if (stat.seconds > 0L || stat.completedTracks > 0) {
                        albumSecMap[path] = (albumSecMap[path] ?: 0L) + stat.seconds
                        albumTrackMap[path] = (albumTrackMap[path] ?: 0) + stat.completedTracks
                        if (stat.name.isNotEmpty()) {
                            albumNameMap[path] = stat.name
                        }
                    }
                }

                val weekdayChar = weekdayShortChar(cal.get(Calendar.DAY_OF_WEEK))
                val fullDayLabel = when (offset) {
                    0 -> "今天"
                    1 -> "昨天"
                    else -> "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日 周$weekdayChar"
                }

                days.add(
                    DayBarSummary(
                        date = dateKey,
                        weekdayLabel = if (isToday) "今" else weekdayChar,
                        fullDayLabel = fullDayLabel,
                        isToday = isToday,
                        totalSeconds = daySec,
                        completedTracks = dayCompleted
                    )
                )
            }

            val topAlbums = albumSecMap.entries
                .sortedWith(
                    compareByDescending<Map.Entry<String, Long>> { it.value }
                        .thenByDescending { albumTrackMap[it.key] ?: 0 }
                )
                .take(3)
                .map { (path, sec) ->
                    TopAlbumSummary(
                        albumPath = path,
                        albumName = albumNameMap[path] ?: "未知故事",
                        totalSeconds = sec,
                        completedTracks = albumTrackMap[path] ?: 0
                    )
                }

            val peakPeriod = computePeakPeriodLabel(hourlyTotals, totalSec)

            return WeeklyReport(
                days = days,
                totalSeconds = totalSec,
                averageSecondsPerDay = totalSec / 7L,
                activeDays = activeDays,
                completedTracks = totalCompleted,
                topAlbums = topAlbums,
                peakPeriodLabel = peakPeriod
            )
        }
    }

    private fun computePeakPeriodLabel(hourlyTotals: LongArray, totalSec: Long): String? {
        if (totalSec < 60L) return null
        val morning = (6..11).sumOf { hourlyTotals[it] }
        val noon = (12..14).sumOf { hourlyTotals[it] }
        val afternoon = (15..18).sumOf { hourlyTotals[it] }
        val bedtime = (19..23).sumOf { hourlyTotals[it] } + (0..5).sumOf { hourlyTotals[it] }

        val buckets = listOf(
            "上午时光" to morning,
            "午休小憩" to noon,
            "放学傍晚" to afternoon,
            "睡前晚安" to bedtime
        )
        val best = buckets.maxByOrNull { it.second } ?: return null
        return if (best.second >= 60L) best.first else null
    }

    private fun ensureLoaded() {
        if (loaded) return
        val json = prefs.getString(KEY_DAILY_RECORDS, null)
        if (!json.isNullOrBlank()) {
            parseInto(json, records)
        }
        loaded = true
    }

    @Suppress("SENSELESS_COMPARISON")
    private fun parseInto(json: String, target: MutableMap<String, DailyListeningRecord>) {
        try {
            val type = object : TypeToken<Map<String, DailyListeningRecord>>() {}.type
            val parsed: Map<String, DailyListeningRecord>? = gson.fromJson(json, type)
            parsed?.forEach { (k, v) ->
                if (k.isNotBlank() && v != null) {
                    if (v.date.isBlank()) v.date = k
                    if (v.hourlySeconds == null) v.hourlySeconds = mutableMapOf()
                    if (v.albums == null) v.albums = mutableMapOf()
                    target[k] = v
                }
            }
        } catch (_: Exception) {
            // 容错：历史数据损坏时不崩溃
        }
    }

    private fun persistLocked() {
        trimOldRecordsLocked()
        unsavedTicks = 0
        prefs.edit()
            .putString(KEY_DAILY_RECORDS, gson.toJson(records))
            .remove(KEY_CLEARED_DATE)
            .apply()
    }

    private fun trimOldRecordsLocked() {
        if (records.size <= MAX_RETAIN_DAYS) return
        val cutoffCal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -MAX_RETAIN_DAYS)
        }
        val cutoffStr = formatDate(cutoffCal.time)
        val iter = records.entries.iterator()
        while (iter.hasNext()) {
            val key = iter.next().key
            if (key < cutoffStr) {
                iter.remove()
            }
        }
    }

    private fun formatDate(date: Date): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)

    private fun weekdayShortChar(dayOfWeek: Int): String = when (dayOfWeek) {
        Calendar.MONDAY -> "一"
        Calendar.TUESDAY -> "二"
        Calendar.WEDNESDAY -> "三"
        Calendar.THURSDAY -> "四"
        Calendar.FRIDAY -> "五"
        Calendar.SATURDAY -> "六"
        else -> "日"
    }
}
