package com.storybox.launcher.cloud

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.storybox.launcher.R
import com.storybox.launcher.StoryBoxApp
import com.storybox.launcher.data.StoryRepository
import com.storybox.launcher.databinding.ActivityCloudSourcesBinding
import com.storybox.launcher.databinding.ItemCloudSourceRowBinding
import com.storybox.launcher.databinding.ItemMountedAlbumRowBinding
import com.storybox.launcher.model.SourceType
import com.storybox.launcher.ui.ClothBookStyle
import com.storybox.launcher.ui.MotionKit
import com.storybox.launcher.ui.UiHelpers.applyTactilePress
import com.storybox.launcher.ui.UiHelpers.dp
import com.storybox.launcher.ui.UiHelpers.setupEdgeToEdge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class CloudSourcesActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCloudSourcesBinding
    private val cloudStore by lazy { StoryBoxApp.instance.cloudStore }

    private val reloginLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val updatedName = result.data?.getStringExtra("updated_source_name") ?: "网盘账号"
                renderLists()
                com.storybox.launcher.ui.StoryNotice.show(
                    binding.cloudSourcesRoot,
                    "已更新「$updatedName」登录凭据，已挂载故事均保留",
                    Snackbar.LENGTH_LONG
                )
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCloudSourcesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge(binding.cloudSourcesRoot)

        binding.btnCloudBack.applyTactilePress()
        binding.btnCloudBack.setOnClickListener { finish() }

        binding.btnClearCache.applyTactilePress()
        binding.btnClearCache.setOnClickListener { confirmClearCache() }

        binding.btnAddQuark.applyTactilePress()
        binding.btnAddQuark.setOnClickListener {
            startActivity(Intent(this, QuarkLoginActivity::class.java))
        }
        binding.btnAddWebDav.applyTactilePress()
        binding.btnAddWebDav.setOnClickListener { showWebDavDialog() }
        binding.btnAddBaidu.applyTactilePress()
        binding.btnAddBaidu.setOnClickListener {
            startActivity(Intent(this, BaiduLoginActivity::class.java))
        }
        binding.btnAddAliyun.applyTactilePress()
        binding.btnAddAliyun.setOnClickListener {
            showReservedApiDialog(SourceType.ALIYUN, "阿里云盘开放平台", "ClientID", "ClientSecret")
        }
    }

    override fun finish() {
        super.finish()
        MotionKit.applyBackTransition(this)
    }

    override fun onResume() {
        super.onResume()
        renderLists()
    }

    private fun confirmClearCache() {
        val curMb = StoryBoxApp.instance.getAudioCacheSizeMb()
        if (curMb <= 0) {
            com.storybox.launcher.ui.StoryNotice.show(binding.cloudSourcesRoot, "当前暂无可清理的离线音频缓存")
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("清理离线音频缓存")
            .setMessage("确定释放约 $curMb MB 的离线音频缓存吗？不影响已挂载的故事目录，下次播放时会自动重新缓存。")
            .setPositiveButton("清理") { _, _ ->
                lifecycleScope.launch {
                    val freed = withContext(Dispatchers.IO) { StoryBoxApp.instance.clearAudioCache() }
                    renderLists()
                    com.storybox.launcher.ui.StoryNotice.show(binding.cloudSourcesRoot, "已释放约 $freed MB 离线缓存")
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun renderLists() {
        val cacheMb = StoryBoxApp.instance.getAudioCacheSizeMb()
        MotionKit.animateIntText(binding.tvCacheUsage, cacheMb)
        binding.progressCacheUsage.progress = cacheMb.coerceIn(0, StoryBoxApp.CACHE_MAX_MB)

        // 1. 已绑定网盘（无外框细线台账 + 柔雾星夜蓝浏览胶囊）
        binding.containerSources.removeAllViews()
        val sources = cloudStore.getSources()
        binding.tvBoundCount.text = "${sources.size} 个账号"
        if (sources.isEmpty()) {
            binding.containerSources.addView(makeEmptyText("尚未绑定网盘，点击上方「夸克网盘」或「WebDAV」即可添加"))
        } else {
            val inflater = LayoutInflater.from(this)
            sources.forEachIndexed { idx, src ->
                val row = ItemCloudSourceRowBinding.inflate(inflater, binding.containerSources, false)
                row.tvSourceName.text = src.name
                row.tvSourceSub.text = when (src.type) {
                    SourceType.QUARK -> "网页授权有效 · 随时浏览挂载目录"
                    SourceType.WEBDAV -> src.baseUrl
                    SourceType.BAIDU -> "Cookie 凭据有效 · 点击浏览挂载目录"
                    SourceType.ALIYUN -> "已配置 Key: ${src.clientId.take(6)}…"
                    SourceType.LOCAL -> "本地"
                }
                row.rowDivider.visibility = if (idx == sources.lastIndex) View.GONE else View.VISIBLE

                val openBrowser = {
                    if (src.type == SourceType.QUARK || src.type == SourceType.WEBDAV || src.type == SourceType.BAIDU) {
                        startActivity(
                            Intent(this, CloudBrowserActivity::class.java).putExtra("source_id", src.id)
                        )
                    } else {
                        com.storybox.launcher.ui.StoryNotice.show(
                            binding.cloudSourcesRoot,
                            "${src.type.displayName}已保存凭据，当前建议通过 WebDAV / OpenList 挂载播放",
                            Snackbar.LENGTH_LONG
                        )
                    }
                }
                row.sourceRowRoot.setOnClickListener { openBrowser() }
                row.btnBrowseSource.applyTactilePress()
                row.btnBrowseSource.setOnClickListener { openBrowser() }

                val supportsRelogin = src.type == SourceType.QUARK || src.type == SourceType.BAIDU
                row.btnReloginSource.visibility = if (supportsRelogin) View.VISIBLE else View.GONE
                if (supportsRelogin) {
                    row.btnReloginSource.applyTactilePress()
                    row.btnReloginSource.setOnClickListener {
                        val cls = if (src.type == SourceType.QUARK) {
                            QuarkLoginActivity::class.java
                        } else {
                            BaiduLoginActivity::class.java
                        }
                        reloginLauncher.launch(
                            Intent(this, cls).putExtra("update_source_id", src.id)
                        )
                    }
                }

                row.btnDeleteSource.setOnClickListener {
                    MaterialAlertDialogBuilder(this)
                        .setTitle("删除网盘源")
                        .setMessage("确定移除「${src.name}」及其挂载的云端故事集吗？")
                        .setPositiveButton("删除") { _, _ ->
                            cloudStore.deleteSource(src.id)
                            renderLists()
                        }
                        .setNegativeButton("取消", null)
                        .show()
                }
                binding.containerSources.addView(row.root)
            }
        }

        // 2. 已挂载到儿童桌面的云端故事集（精装迷你色卡 + 柔雾同步胶囊 + 撤销移除）
        binding.containerMountedAlbums.removeAllViews()
        val mounted = cloudStore.getMountedAlbums()
        binding.tvMountedCount.text = "${mounted.size} 个故事集"
        if (mounted.isEmpty()) {
            binding.containerMountedAlbums.addView(makeEmptyText("暂未挂载云端故事文件夹，点击上方已绑定网盘进入目录挂载"))
        } else {
            val inflater = LayoutInflater.from(this)
            mounted.forEachIndexed { idx, album ->
                val row = ItemMountedAlbumRowBinding.inflate(inflater, binding.containerMountedAlbums, false)
                val palette = ClothBookStyle.forAlbumName(
                    album.name,
                    isCollection = album.subAlbums.isNotEmpty()
                )
                row.mountedBookSwatch.background = ClothBookStyle.buildBookDrawable(this, palette, 4f, 7f)
                row.mountedBookSwatch.clipToOutline = true
                row.tvMountedName.text = StoryRepository.cleanAlbumDisplayName(album.name)
                row.tvMountedSub.text = if (album.subAlbums.isNotEmpty()) {
                    "${album.subAlbums.size} 部合集 · ${album.sourceType.displayName}"
                } else {
                    "${album.tracks.size} 集 · ${album.sourceType.displayName}"
                }
                row.rowDivider.visibility = if (idx == mounted.lastIndex) View.GONE else View.VISIBLE

                row.btnSyncAlbum.applyTactilePress()
                row.btnSyncAlbum.setOnClickListener { syncMountedAlbum(album) }
                row.btnRemoveAlbum.setOnClickListener {
                    cloudStore.removeMountedAlbum(album.id)
                    renderLists()
                    com.storybox.launcher.ui.StoryNotice.show(
                        anchorContainer = binding.cloudSourcesRoot,
                        message = "已移除「${album.name}」",
                        duration = Snackbar.LENGTH_LONG,
                        actionRes = R.string.action_undo
                    ) {
                        cloudStore.saveMountedAlbum(album)
                        renderLists()
                    }
                }
                binding.containerMountedAlbums.addView(row.root)
            }
        }
    }

    private fun syncMountedAlbum(album: MountedCloudAlbum) {
        val src = cloudStore.getSourceById(album.sourceId)
        if (src == null) {
            com.storybox.launcher.ui.StoryNotice.show(
                binding.cloudSourcesRoot,
                "找不到对应的网盘账号",
                tone = com.storybox.launcher.ui.StoryNotice.Tone.ERROR
            )
            return
        }
        com.storybox.launcher.ui.StoryNotice.show(binding.cloudSourcesRoot, "正在同步「${album.name}」目录…")
        lifecycleScope.launch {
            try {
                if (album.subAlbums.isNotEmpty()) {
                    val subFolders = withContext(Dispatchers.IO) {
                        val items = CloudManager.listFolder(src, album.remoteFolderId)
                        CloudManager.extractSubFolders(items)
                    }
                    val books = CloudManager.scanCollectionBooks(src, subFolders)
                    if (books.isEmpty()) {
                        com.storybox.launcher.ui.StoryNotice.show(
                            binding.cloudSourcesRoot,
                            "未发现有效子目录音频，保持原有列表",
                            Snackbar.LENGTH_LONG
                        )
                    } else {
                        cloudStore.saveMountedAlbum(album.copy(subAlbums = books))
                        renderLists()
                        com.storybox.launcher.ui.StoryNotice.show(
                            binding.cloudSourcesRoot,
                            "已同步合集「${album.name}」（${books.size} 部 · ${books.sumOf { it.tracks.size }} 集）"
                        )
                    }
                } else {
                    val tracks = withContext(Dispatchers.IO) {
                        val items = CloudManager.listFolder(src, album.remoteFolderId)
                        CloudManager.extractAudioTracks(items)
                    }
                    if (tracks.isEmpty()) {
                        com.storybox.launcher.ui.StoryNotice.show(
                            binding.cloudSourcesRoot,
                            "目录中未发现音频文件，保持原有列表",
                            Snackbar.LENGTH_LONG
                        )
                    } else {
                        cloudStore.saveMountedAlbum(album.copy(tracks = tracks))
                        renderLists()
                        com.storybox.launcher.ui.StoryNotice.show(
                            binding.cloudSourcesRoot,
                            "已同步「${album.name}」，共 ${tracks.size} 集"
                        )
                    }
                }
            } catch (e: Exception) {
                com.storybox.launcher.ui.StoryNotice.show(
                    binding.cloudSourcesRoot,
                    "同步失败：${e.message}",
                    Snackbar.LENGTH_LONG,
                    tone = com.storybox.launcher.ui.StoryNotice.Tone.ERROR
                )
            }
        }
    }

    private fun makeEmptyText(msg: String): TextView = TextView(this).apply {
        text = msg
        setTextAppearance(R.style.TextAppearance_CloudEar_BodyMedium)
        setPadding(0, dp(12), 0, dp(12))
    }

    private fun showWebDavDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(12), dp(24), dp(4))
        }
        val etName = EditText(this).apply { hint = "名称（如：家里 NAS / AList）"; setText("WebDAV 网盘") }
        val etUrl = EditText(this).apply {
            hint = "WebDAV 地址（如 http://192.168.1.10:5244/dav/）"
            inputType = InputType.TYPE_TEXT_VARIATION_URI
        }
        val etUser = EditText(this).apply { hint = "用户名（可选）" }
        val etPass = EditText(this).apply {
            hint = "密码 / 应用专用密码（可选）"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        box.addView(etName); box.addView(etUrl); box.addView(etUser); box.addView(etPass)

        MaterialAlertDialogBuilder(this)
            .setTitle("添加 WebDAV 网盘")
            .setMessage("支持坚果云、群晖/飞牛/极空间 NAS，或通过 AList/OpenList 挂载各类网盘")
            .setView(box)
            .setPositiveButton("保存并浏览") { _, _ ->
                val url = etUrl.text.toString().trim()
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    com.storybox.launcher.ui.StoryNotice.show(
                        binding.cloudSourcesRoot,
                        "请输入 http:// 或 https:// 开头的有效地址",
                        tone = com.storybox.launcher.ui.StoryNotice.Tone.ERROR
                    )
                    return@setPositiveButton
                }
                val cfg = CloudSourceConfig(
                    id = UUID.randomUUID().toString(),
                    type = SourceType.WEBDAV,
                    name = etName.text.toString().trim().ifEmpty { "WebDAV 网盘" },
                    baseUrl = url,
                    username = etUser.text.toString().trim(),
                    password = etPass.text.toString()
                )
                cloudStore.saveSource(cfg)
                renderLists()
                startActivity(Intent(this, CloudBrowserActivity::class.java).putExtra("source_id", cfg.id))
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showReservedApiDialog(
        type: SourceType,
        platformName: String,
        idLabel: String,
        secretLabel: String
    ) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(12), dp(24), dp(4))
        }
        val etId = EditText(this).apply { hint = "输入 $idLabel" }
        val etSecret = EditText(this).apply {
            hint = "输入 $secretLabel"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        box.addView(etId); box.addView(etSecret)

        MaterialAlertDialogBuilder(this)
            .setTitle("配置 ${type.displayName}")
            .setMessage("可在 $platformName 申请个人开发者凭据并保存；若暂未申请，推荐使用 WebDAV + OpenList/AList 直接挂载。")
            .setView(box)
            .setPositiveButton("保存凭据") { _, _ ->
                val cid = etId.text.toString().trim()
                if (cid.isEmpty()) {
                    com.storybox.launcher.ui.StoryNotice.show(
                        binding.cloudSourcesRoot,
                        "请输入 $idLabel",
                        tone = com.storybox.launcher.ui.StoryNotice.Tone.ERROR
                    )
                    return@setPositiveButton
                }
                cloudStore.saveSource(
                    CloudSourceConfig(
                        id = UUID.randomUUID().toString(),
                        type = type,
                        name = type.displayName,
                        clientId = cid,
                        clientSecret = etSecret.text.toString().trim()
                    )
                )
                com.storybox.launcher.ui.StoryNotice.show(binding.cloudSourcesRoot, "${type.displayName} 凭据已保存")
                renderLists()
            }
            .setNegativeButton("取消", null)
            .show()
    }
}
