package com.storybox.launcher.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.storybox.launcher.R
import com.storybox.launcher.model.SleepTimerMode
import com.storybox.launcher.ui.UiHelpers.applyTactilePress
import com.storybox.launcher.ui.UiHelpers.dp

/**
 * 全站定制暖纸交互面板（家长密码数字键盘解锁 / 修改密码 / 睡眠定时抽屉），
 * 告别生硬的系统默认弹窗与软键盘弹出抖动。
 */
object StoryDialogs {

    /**
     * 家长密码解锁面板：内置 0–9 大按键数字键盘，输入满位自动校验，
     * 输错原地轻抖并提示重试，不打断操作流。
     */
    fun showParentPinSheet(
        context: Context,
        expectedPin: String,
        onVerified: () -> Unit
    ) {
        val targetLen = expectedPin.length.coerceIn(4, 8)
        showPinKeypadSheet(
            context = context,
            title = "家长验证",
            subtitle = "请输入 $targetLen 位家长密码进入控制中心",
            minDigits = targetLen,
            maxDigits = targetLen,
            autoVerifyOnMax = true,
            confirmLabel = null,
            onVerify = { entered -> entered == expectedPin },
            errorMessage = "密码不正确，请重试",
            onConfirmed = { onVerified() }
        )
    }

    /**
     * 修改家长密码面板（支持 4–8 位数字，内置键盘 + 明确保存按钮）。
     */
    fun showChangePinSheet(
        context: Context,
        onSave: (String) -> Unit
    ) {
        showPinKeypadSheet(
            context = context,
            title = "修改家长密码",
            subtitle = "请设置 4–8 位数字密码（请妥善牢记）",
            minDigits = 4,
            maxDigits = 8,
            autoVerifyOnMax = false,
            confirmLabel = "保存密码",
            onVerify = { entered -> entered.length in 4..8 },
            errorMessage = "请输入 4–8 位数字",
            onConfirmed = onSave
        )
    }

    private fun showPinKeypadSheet(
        context: Context,
        title: String,
        subtitle: String,
        minDigits: Int,
        maxDigits: Int,
        autoVerifyOnMax: Boolean,
        confirmLabel: String?,
        onVerify: (String) -> Boolean,
        errorMessage: String,
        onConfirmed: (String) -> Unit
    ) {
        val dialog = createRoundedSheetDialog(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundResource(R.drawable.bg_sheet_surface)
            setPadding(context.dp(24), context.dp(12), context.dp(24), context.dp(24))
        }
        applySheetBottomInsets(root, context.dp(24))

        // 顶部细圆角拖拽指示条
        root.addView(buildDragHandle(context))

        // 锁徽章
        val lockBadge = FrameLayout(context).apply {
            setBackgroundResource(R.drawable.bg_nav_pill_shelf)
            layoutParams = LinearLayout.LayoutParams(context.dp(46), context.dp(46)).apply {
                topMargin = context.dp(16)
            }
        }
        val lockIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_lock)
            setColorFilter(ContextCompat.getColor(context, R.color.cloth_indigo_ink))
            layoutParams = FrameLayout.LayoutParams(context.dp(21), context.dp(21), Gravity.CENTER)
        }
        lockBadge.addView(lockIcon)
        root.addView(lockBadge)

        val tvTitle = TextView(context).apply {
            text = title
            setTextColor(ContextCompat.getColor(context, R.color.ink_primary))
            textSize = 19f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = context.dp(12) }
        }
        root.addView(tvTitle)

        val tvSub = TextView(context).apply {
            text = subtitle
            setTextColor(ContextCompat.getColor(context, R.color.ink_secondary))
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = context.dp(4) }
        }
        root.addView(tvSub)

        // 密码圆点槽
        val dotsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                context.dp(28)
            ).apply { topMargin = context.dp(20) }
        }
        val dotViews = mutableListOf<View>()
        val initialSlots = if (autoVerifyOnMax) maxDigits else minDigits
        fun rebuildDots(count: Int, filledCount: Int) {
            val targetSlots = count.coerceIn(initialSlots, maxDigits)
            while (dotViews.size < targetSlots) {
                val dot = View(context).apply {
                    setBackgroundResource(R.drawable.bg_pin_dot_empty)
                    layoutParams = LinearLayout.LayoutParams(context.dp(13), context.dp(13)).apply {
                        marginStart = context.dp(7)
                        marginEnd = context.dp(7)
                    }
                }
                dotViews.add(dot)
                dotsRow.addView(dot)
            }
            while (dotViews.size > targetSlots) {
                val last = dotViews.removeAt(dotViews.lastIndex)
                dotsRow.removeView(last)
            }
            dotViews.forEachIndexed { idx, v ->
                val filled = idx < filledCount
                v.setBackgroundResource(if (filled) R.drawable.bg_pin_dot_filled else R.drawable.bg_pin_dot_empty)
            }
        }
        rebuildDots(initialSlots, 0)
        root.addView(dotsRow)

        val tvError = TextView(context).apply {
            text = ""
            setTextColor(ContextCompat.getColor(context, R.color.accent_danger))
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                context.dp(20)
            ).apply { topMargin = context.dp(8) }
        }
        root.addView(tvError)

        val buffer = StringBuilder()
        var isLocked = false

        var saveBtn: TextView? = null
        fun updateSaveBtn() {
            val btn = saveBtn ?: return
            val ready = buffer.length in minDigits..maxDigits
            btn.isEnabled = ready
            btn.alpha = if (ready) 1f else 0.42f
        }

        fun shakeError() {
            tvError.text = errorMessage
            val hapticCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
            dotsRow.performHapticFeedback(hapticCode)
            if (!UiHelpers.isReduceMotionEnabled(context)) {
                val amp = context.dp(8).toFloat()
                dotsRow.animate().cancel()
                dotsRow.translationX = -amp
                dotsRow.animate()
                    .translationX(amp)
                    .setDuration(55L)
                    .withEndAction {
                        dotsRow.animate()
                            .translationX(-amp * 0.6f)
                            .setDuration(55L)
                            .withEndAction {
                                dotsRow.animate()
                                    .translationX(0f)
                                    .setDuration(70L)
                                    .setInterpolator(MotionKit.SPRING_SNAP)
                                    .start()
                            }
                            .start()
                    }
                    .start()
            }
        }

        fun onDigitPressed(digit: Char) {
            if (isLocked || buffer.length >= maxDigits) return
            tvError.text = ""
            buffer.append(digit)
            rebuildDots(buffer.length.coerceAtLeast(initialSlots), buffer.length)
            val addedDot = dotViews.getOrNull(buffer.length - 1)
            if (addedDot != null && !UiHelpers.isReduceMotionEnabled(context)) {
                addedDot.animate().cancel()
                addedDot.scaleX = 0.6f
                addedDot.scaleY = 0.6f
                addedDot.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(MotionKit.DUR_POP)
                    .setInterpolator(MotionKit.SPRING_POP)
                    .start()
            }
            updateSaveBtn()

            if (autoVerifyOnMax && buffer.length == maxDigits) {
                val entered = buffer.toString()
                if (onVerify(entered)) {
                    isLocked = true
                    dotsRow.postDelayed({
                        dialog.dismiss()
                        onConfirmed(entered)
                    }, 90L)
                } else {
                    isLocked = true
                    shakeError()
                    dotsRow.postDelayed({
                        buffer.clear()
                        rebuildDots(initialSlots, 0)
                        isLocked = false
                    }, 340L)
                }
            }
        }

        fun onDeletePressed() {
            if (isLocked || buffer.isEmpty()) return
            tvError.text = ""
            buffer.deleteCharAt(buffer.lastIndex)
            rebuildDots(buffer.length.coerceAtLeast(initialSlots), buffer.length)
            updateSaveBtn()
        }

        fun onClearPressed() {
            if (isLocked || buffer.isEmpty()) return
            tvError.text = ""
            buffer.clear()
            rebuildDots(initialSlots, 0)
            updateSaveBtn()
        }

        // 3×4 大按键数字键盘
        val keypad = GridLayout(context).apply {
            columnCount = 3
            rowCount = 4
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = context.dp(10) }
        }

        val keys = listOf(
            "1", "2", "3",
            "4", "5", "6",
            "7", "8", "9",
            "清空", "0", "⌫"
        )
        keys.forEach { label ->
            val isAction = label == "清空" || label == "⌫"
            val keyView = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setTextColor(
                    ContextCompat.getColor(
                        context,
                        if (isAction) R.color.ink_secondary else R.color.ink_primary
                    )
                )
                textSize = if (label == "清空") 14f else 21f
                setTypeface(null, Typeface.BOLD)
                fontFeatureSettings = "tnum"
                if (!isAction) {
                    setBackgroundResource(R.drawable.bg_pin_key)
                }
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = context.dp(54)
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(context.dp(5), context.dp(5), context.dp(5), context.dp(5))
                }
                applyTactilePress(pressedScale = 0.93f)
                setOnClickListener {
                    when (label) {
                        "清空" -> onClearPressed()
                        "⌫" -> onDeletePressed()
                        else -> onDigitPressed(label[0])
                    }
                }
            }
            keypad.addView(keyView)
        }
        root.addView(keypad)

        if (!confirmLabel.isNullOrEmpty()) {
            val btnRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = context.dp(14) }
            }
            val btnCancel = TextView(context).apply {
                text = "取消"
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(context, R.color.ink_secondary))
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setBackgroundResource(R.drawable.bg_pin_key)
                layoutParams = LinearLayout.LayoutParams(0, context.dp(48), 1f).apply {
                    marginEnd = context.dp(10)
                }
                applyTactilePress()
                setOnClickListener { dialog.dismiss() }
            }
            val btnConfirm = TextView(context).apply {
                text = confirmLabel
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(context, R.color.ink_on_primary))
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setBackgroundResource(R.drawable.bg_play_all_btn)
                layoutParams = LinearLayout.LayoutParams(0, context.dp(48), 1.4f)
                applyTactilePress()
                setOnClickListener {
                    val entered = buffer.toString()
                    if (onVerify(entered)) {
                        dialog.dismiss()
                        onConfirmed(entered)
                    } else {
                        shakeError()
                    }
                }
            }
            saveBtn = btnConfirm
            updateSaveBtn()
            btnRow.addView(btnCancel)
            btnRow.addView(btnConfirm)
            root.addView(btnRow)
        } else {
            val tvCancel = TextView(context).apply {
                text = "取消"
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(context, R.color.ink_secondary))
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setPadding(context.dp(24), context.dp(10), context.dp(24), context.dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = context.dp(8) }
                applyTactilePress()
                setOnClickListener { dialog.dismiss() }
            }
            root.addView(tvCancel)
        }

        dialog.setContentView(root)
        expandSheetDialog(dialog)
        dialog.show()
    }

    /**
     * 播放器睡眠定时暖纸抽屉（替代系统单选 AlertDialog）。
     */
    fun showSleepTimerSheet(
        context: Context,
        currentMode: SleepTimerMode,
        onSelected: (SleepTimerMode) -> Unit
    ) {
        val dialog = createRoundedSheetDialog(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_sheet_surface)
            setPadding(context.dp(20), context.dp(12), context.dp(20), context.dp(24))
        }
        applySheetBottomInsets(root, context.dp(24))

        val handleWrap = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        handleWrap.addView(buildDragHandle(context))
        root.addView(handleWrap)

        val header = TextView(context).apply {
            text = "睡眠定时关闭"
            setTextColor(ContextCompat.getColor(context, R.color.ink_primary))
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setPadding(context.dp(6), context.dp(14), context.dp(6), context.dp(10))
        }
        root.addView(header)

        SleepTimerMode.values().forEach { mode ->
            val selected = mode == currentMode
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = context.dp(52)
                setPadding(context.dp(14), context.dp(12), context.dp(14), context.dp(12))
                if (selected) {
                    setBackgroundResource(R.drawable.bg_playing_row)
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = context.dp(4) }
                applyTactilePress(pressedScale = 0.98f)
                setOnClickListener {
                    dialog.dismiss()
                    onSelected(mode)
                }
            }
            val tv = TextView(context).apply {
                text = mode.label
                textSize = 15f
                setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(
                    ContextCompat.getColor(
                        context,
                        if (selected) R.color.cloth_indigo_ink else R.color.ink_primary
                    )
                )
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            row.addView(tv)
            if (selected) {
                val check = ImageView(context).apply {
                    setImageResource(R.drawable.ic_check)
                    setColorFilter(ContextCompat.getColor(context, R.color.accent_amber))
                    layoutParams = LinearLayout.LayoutParams(context.dp(20), context.dp(20))
                }
                row.addView(check)
            }
            root.addView(row)
        }

        dialog.setContentView(root)
        expandSheetDialog(dialog)
        dialog.show()
    }

    /**
     * 暖棉纸风格「更换故事封面」底部抽屉：
     * - 5×3 网格直接展示内置 15 套艾瑞·卡尔拼贴绘本插画，轻点立即生效；
     * - 底部提供「从手机相册选图」（支持任意网盘/本地故事书自定义真实书封）；
     * - 若已手动覆盖，自动显示「恢复自动分配」一键还原。
     */
    fun showCoverPickerSheet(
        context: Context,
        albumTitle: String,
        selectedPresetIndex: Int,
        hasCustomOverride: Boolean,
        onSelectPreset: (Int) -> Unit,
        onPickFromGallery: () -> Unit,
        onResetToAuto: () -> Unit
    ) {
        val dialog = createRoundedSheetDialog(context)
        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            setBackgroundResource(R.drawable.bg_sheet_surface)
        }
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(20), context.dp(12), context.dp(20), context.dp(20))
        }
        applySheetBottomInsets(root, context.dp(20))

        root.addView(buildDragHandle(context))

        val tvTitle = TextView(context).apply {
            text = "更换故事封面"
            setTextColor(ContextCompat.getColor(context, R.color.ink_primary))
            textSize = 19f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = context.dp(14) }
        }
        root.addView(tvTitle)

        val tvSub = TextView(context).apply {
            text = albumTitle
            setTextColor(ContextCompat.getColor(context, R.color.ink_secondary))
            textSize = 13f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = context.dp(4) }
        }
        root.addView(tvSub)

        val tvSection = TextView(context).apply {
            text = "选择内置拼贴绘本封面（点选立即生效）"
            setTextColor(ContextCompat.getColor(context, R.color.ink_secondary))
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = context.dp(16) }
        }
        root.addView(tvSection)

        val presets = ClothBookStyle.PRESET_PALETTES
        val cols = 5
        val gapPx = context.dp(8)
        val screenW = context.resources.displayMetrics.widthPixels
        val tileSize = ((screenW - context.dp(40) - gapPx * (cols - 1)) / cols).coerceIn(context.dp(48), context.dp(88))

        val grid = GridLayout(context).apply {
            columnCount = cols
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = context.dp(10) }
        }

        val activeBorderColor = ContextCompat.getColor(context, R.color.accent_primary_ink)
        val badgeCheckTint = ContextCompat.getColor(context, R.color.accent_amber)
        val subtleBorderColor = ContextCompat.getColor(context, R.color.outline_subtle)

        presets.forEachIndexed { idx, palette ->
            val col = idx % cols
            val row = idx / cols
            val isSelected = idx == selectedPresetIndex

            val tile = FrameLayout(context).apply {
                background = GradientDrawable().apply {
                    cornerRadius = context.dp(12).toFloat()
                    setColor(ContextCompat.getColor(context, R.color.surface_container))
                }
                clipToOutline = true
                layoutParams = GridLayout.LayoutParams().apply {
                    width = tileSize
                    height = tileSize
                    marginEnd = if (col < cols - 1) gapPx else 0
                    topMargin = if (row > 0) gapPx else 0
                }
                applyTactilePress(pressedScale = 0.93f)
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    dialog.dismiss()
                    onSelectPreset(idx)
                }
            }

            val iv = ImageView(context).apply {
                setImageResource(palette.coverSceneRes)
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            tile.addView(iv)

            // 选中态外圈描边 + 右下角金勾角标
            val strokeOverlay = View(context).apply {
                background = GradientDrawable().apply {
                    cornerRadius = context.dp(12).toFloat()
                    setColor(Color.TRANSPARENT)
                    setStroke(
                        if (isSelected) context.dp(3) else context.dp(1),
                        if (isSelected) activeBorderColor else subtleBorderColor
                    )
                }
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            tile.addView(strokeOverlay)

            if (isSelected) {
                val badge = FrameLayout(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(activeBorderColor)
                    }
                    layoutParams = FrameLayout.LayoutParams(
                        context.dp(20),
                        context.dp(20),
                        Gravity.BOTTOM or Gravity.END
                    ).apply {
                        marginEnd = context.dp(5)
                        bottomMargin = context.dp(5)
                    }
                }
                val check = ImageView(context).apply {
                    setImageResource(R.drawable.ic_check)
                    setColorFilter(badgeCheckTint)
                    layoutParams = FrameLayout.LayoutParams(context.dp(12), context.dp(12), Gravity.CENTER)
                }
                badge.addView(check)
                tile.addView(badge)
            }

            grid.addView(tile)
        }
        root.addView(grid)

        // 主按钮：从手机相册选图
        val btnGallery = TextView(context).apply {
            text = "从手机相册选择图片"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.ink_on_primary))
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                cornerRadius = context.dp(24).toFloat()
                setColor(ContextCompat.getColor(context, R.color.accent_primary))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                context.dp(48)
            ).apply { topMargin = context.dp(18) }
            applyTactilePress(pressedScale = 0.97f)
            setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                dialog.dismiss()
                onPickFromGallery()
            }
        }
        root.addView(btnGallery)

        // 若已手动覆盖，提供「恢复自动分配」次按钮
        if (hasCustomOverride) {
            val btnReset = TextView(context).apply {
                text = "恢复自动分配封面"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(context, R.color.ink_primary))
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    cornerRadius = context.dp(22).toFloat()
                    setColor(ContextCompat.getColor(context, R.color.surface_container_low))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    context.dp(44)
                ).apply { topMargin = context.dp(10) }
                applyTactilePress(pressedScale = 0.97f)
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    dialog.dismiss()
                    onResetToAuto()
                }
            }
            root.addView(btnReset)
        }

        scroll.addView(root)
        dialog.setContentView(scroll)
        expandSheetDialog(dialog)
        dialog.show()
    }

    /**
     * 云端专辑一键离线缓存暖纸抽屉：支持「离线接下来 20 集」「离线整本剩余」与「清理本专辑离线缓存」。
     */
    fun showOfflineCacheSheet(
        context: Context,
        albumTitle: String,
        totalCount: Int,
        cachedCount: Int,
        nextBatchCount: Int,
        remainingAllCount: Int,
        cacheUsedMb: Int,
        cacheMaxMb: Int,
        freeStorageGbText: String,
        onCacheNextBatch: () -> Unit,
        onCacheAllRemaining: () -> Unit,
        onClearAlbumCache: () -> Unit
    ) {
        val dialog = createRoundedSheetDialog(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_sheet_surface)
            setPadding(context.dp(22), context.dp(12), context.dp(22), context.dp(20))
        }
        applySheetBottomInsets(root, context.dp(20))

        root.addView(buildDragHandle(context))

        val tvTitle = TextView(context).apply {
            text = "离线缓存 · $albumTitle"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.ink_primary))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = context.dp(14) }
        }
        root.addView(tvTitle)

        val tvSub = TextView(context).apply {
            text = "已离线 $cachedCount / $totalCount 集 · 缓存池 $cacheUsedMb / $cacheMaxMb MB · 剩余空间 $freeStorageGbText"
            textSize = 12.5f
            fontFeatureSettings = "tnum"
            setTextColor(ContextCompat.getColor(context, R.color.ink_secondary))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = context.dp(4)
                bottomMargin = context.dp(16)
            }
        }
        root.addView(tvSub)

        if (remainingAllCount <= 0) {
            val tvDone = TextView(context).apply {
                text = "本专辑全部 $totalCount 集均已离线缓存，无网外出也能顺畅收听"
                textSize = 14f
                setTextColor(ContextCompat.getColor(context, R.color.accent_cloud))
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(context.dp(14), context.dp(14), context.dp(14), context.dp(14))
                background = GradientDrawable().apply {
                    cornerRadius = context.dp(14).toFloat()
                    setColor(ContextCompat.getColor(context, R.color.accent_cloud_soft))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            root.addView(tvDone)
        } else {
            val primaryLabel = if (nextBatchCount < remainingAllCount) {
                "离线接下来 $nextBatchCount 集（从当前进度起）"
            } else {
                "一键离线剩余 $remainingAllCount 集"
            }
            val btnNext = TextView(context).apply {
                text = primaryLabel
                gravity = Gravity.CENTER
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(context, R.color.ink_on_primary))
                setBackgroundResource(R.drawable.bg_play_all_btn)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    context.dp(48)
                )
                applyTactilePress(pressedScale = 0.97f)
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    dialog.dismiss()
                    if (nextBatchCount < remainingAllCount) {
                        onCacheNextBatch()
                    } else {
                        onCacheAllRemaining()
                    }
                }
            }
            root.addView(btnNext)

            if (nextBatchCount < remainingAllCount) {
                val btnAll = TextView(context).apply {
                    text = "离线整本未缓存（共 $remainingAllCount 集）"
                    gravity = Gravity.CENTER
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(ContextCompat.getColor(context, R.color.ink_primary))
                    background = GradientDrawable().apply {
                        cornerRadius = context.dp(24).toFloat()
                        setColor(ContextCompat.getColor(context, R.color.surface_container_low))
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        context.dp(46)
                    ).apply { topMargin = context.dp(10) }
                    applyTactilePress(pressedScale = 0.97f)
                    setOnClickListener {
                        it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        dialog.dismiss()
                        onCacheAllRemaining()
                    }
                }
                root.addView(btnAll)
            }
        }

        if (cachedCount > 0) {
            val btnClear = TextView(context).apply {
                text = "清理本专辑离线缓存（$cachedCount 集）"
                gravity = Gravity.CENTER
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(context, R.color.accent_danger))
                background = GradientDrawable().apply {
                    cornerRadius = context.dp(22).toFloat()
                    setColor(ContextCompat.getColor(context, R.color.accent_heart_soft))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    context.dp(44)
                ).apply { topMargin = context.dp(10) }
                applyTactilePress(pressedScale = 0.97f)
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    dialog.dismiss()
                    onClearAlbumCache()
                }
            }
            root.addView(btnClear)
        }

        dialog.setContentView(root)
        expandSheetDialog(dialog)
        dialog.show()
    }

    private fun createRoundedSheetDialog(context: Context): BottomSheetDialog {
        return BottomSheetDialog(context).apply {
            setOnShowListener {
                val sheet = findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                sheet?.setBackgroundColor(Color.TRANSPARENT)
            }
        }
    }

    private fun expandSheetDialog(dialog: BottomSheetDialog) {
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
    }

    private fun buildDragHandle(context: Context): View = View(context).apply {
        background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = context.dp(99).toFloat()
            setColor(ContextCompat.getColor(context, R.color.outline_subtle))
        }
        layoutParams = LinearLayout.LayoutParams(
            context.dp(38),
            context.dp(4)
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }
    }

    private fun applySheetBottomInsets(view: View, baseBottomPx: Int) {
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            v.updatePadding(bottom = baseBottomPx + nav.bottom)
            insets
        }
    }
}
