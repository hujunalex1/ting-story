package com.storybox.launcher.cloud

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.storybox.launcher.R
import com.storybox.launcher.StoryBoxApp
import com.storybox.launcher.databinding.ActivityCloudBrowserBinding
import com.storybox.launcher.databinding.ItemCloudFileRowBinding
import com.storybox.launcher.model.SourceType
import com.storybox.launcher.ui.UiHelpers.applyTactilePress
import com.storybox.launcher.ui.UiHelpers.dp
import com.storybox.launcher.ui.UiHelpers.setupEdgeToEdge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class CloudBrowserActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCloudBrowserBinding
    private val cloudStore by lazy { StoryBoxApp.instance.cloudStore }
    private var source: CloudSourceConfig? = null

    private data class NavLevel(val folderId: String, val folderName: String)

    private val navStack = mutableListOf<NavLevel>()
    private var currentItems: List<CloudFileItem> = emptyList()
    private lateinit var fileAdapter: CloudFileAdapter
    private var isScanningCollection = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCloudBrowserBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge(binding.cloudBrowserRoot, binding.browserTopBar, binding.rvCloudFiles)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                navigateUpOrFinish()
            }
        })

        val sourceId = intent.getStringExtra("source_id") ?: ""
        source = cloudStore.getSourceById(sourceId)
        val src = source
        if (src == null) {
            finish()
            return
        }

        binding.tvBrowserTitle.text = src.name
        binding.rvCloudFiles.layoutManager = LinearLayoutManager(this)
        fileAdapter = CloudFileAdapter { item ->
            if (isScanningCollection) return@CloudFileAdapter
            if (item.isFolder) {
                navStack.add(NavLevel(item.id, item.name))
                loadCurrentFolder()
            } else {
                com.storybox.launcher.ui.StoryNotice.show(
                    binding.cloudBrowserRoot,
                    "点击上方按钮即可将当前目录挂载到儿童桌面"
                )
            }
        }
        binding.rvCloudFiles.adapter = fileAdapter

        binding.btnBrowserBack.applyTactilePress()
        binding.btnBrowserBack.setOnClickListener { navigateUpOrFinish() }
        binding.btnMountCurrentFolder.setOnClickListener { mountCurrentFolder() }

        val rootId = when (src.type) {
            SourceType.QUARK -> "0"
            SourceType.BAIDU -> "/"
            else -> src.baseUrl
        }
        navStack.add(NavLevel(rootId, "根目录"))
        loadCurrentFolder()
    }

    private fun navigateUpOrFinish() {
        if (isScanningCollection) return
        if (navStack.size > 1) {
            navStack.removeAt(navStack.lastIndex)
            loadCurrentFolder()
        } else {
            finish()
        }
    }

    private fun loadCurrentFolder() {
        val src = source ?: return
        val cur = navStack.last()
        binding.tvBrowserPath.text = navStack.joinToString(" / ") { it.folderName }
        binding.progressLoading.visibility = View.VISIBLE
        binding.tvBrowserStatus.visibility = View.GONE
        binding.rvCloudFiles.visibility = View.GONE

        lifecycleScope.launch {
            try {
                val items = withContext(Dispatchers.IO) {
                    CloudManager.listFolder(src, cur.folderId)
                }
                currentItems = items
                binding.progressLoading.visibility = View.GONE
                val audioCount = CloudManager.extractAudioTracks(items).size
                val folderCount = CloudManager.extractSubFolders(items).size
                binding.btnMountCurrentFolder.text = when {
                    audioCount > 0 && folderCount > 0 ->
                        "挂载当前目录（$audioCount 集音频 / $folderCount 个子目录）"
                    audioCount > 0 ->
                        "挂载当前文件夹（发现 $audioCount 个故事音频）"
                    folderCount > 0 ->
                        "挂载为合集卡片（含 $folderCount 个子文件夹）"
                    else ->
                        getString(R.string.cloud_mount_folder)
                }

                if (items.isEmpty()) {
                    binding.tvBrowserStatus.text = "当前文件夹为空"
                    binding.tvBrowserStatus.visibility = View.VISIBLE
                } else {
                    binding.rvCloudFiles.visibility = View.VISIBLE
                    fileAdapter.submitList(items)
                }
            } catch (e: Exception) {
                binding.progressLoading.visibility = View.GONE
                binding.tvBrowserStatus.text = "加载失败：${e.message}"
                binding.tvBrowserStatus.visibility = View.VISIBLE
            }
        }
    }

    private fun mountCurrentFolder() {
        if (isScanningCollection) return
        val src = source ?: return
        val cur = navStack.last()
        val tracks = CloudManager.extractAudioTracks(currentItems)
        val subFolders = CloudManager.extractSubFolders(currentItems)

        when {
            tracks.isNotEmpty() && subFolders.isEmpty() -> showSingleAlbumMountDialog(src, cur, tracks)
            tracks.isEmpty() && subFolders.isNotEmpty() -> showCollectionMountDialog(src, cur, subFolders)
            tracks.isNotEmpty() && subFolders.isNotEmpty() -> {
                MaterialAlertDialogBuilder(this)
                    .setTitle("选择挂载方式")
                    .setItems(
                        arrayOf(
                            "仅挂载当前目录的 ${tracks.size} 个音频",
                            "按合集挂载 ${subFolders.size} 个子文件夹（点进先选书）"
                        )
                    ) { _, which ->
                        if (which == 0) {
                            showSingleAlbumMountDialog(src, cur, tracks)
                        } else {
                            showCollectionMountDialog(src, cur, subFolders)
                        }
                    }
                    .show()
            }
            else -> {
                com.storybox.launcher.ui.StoryNotice.show(
                    binding.cloudBrowserRoot,
                    "当前文件夹内没有可播放的音频或故事子目录",
                    Snackbar.LENGTH_LONG
                )
            }
        }
    }

    private fun showSingleAlbumMountDialog(
        src: CloudSourceConfig,
        cur: NavLevel,
        tracks: List<CachedCloudTrack>
    ) {
        val etName = EditText(this).apply {
            setText(cur.folderName)
            setPadding(dp(24), dp(14), dp(24), dp(14))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("挂载到儿童桌面")
            .setMessage("共发现 ${tracks.size} 集音频，请输入卡片显示名称：")
            .setView(etName)
            .setPositiveButton("确定挂载") { _, _ ->
                val displayName = etName.text.toString().trim().ifEmpty { cur.folderName }
                cloudStore.saveMountedAlbum(
                    MountedCloudAlbum(
                        id = UUID.randomUUID().toString(),
                        sourceId = src.id,
                        sourceType = src.type,
                        name = displayName,
                        remoteFolderId = cur.folderId,
                        tracks = tracks
                    )
                )
                com.storybox.launcher.ui.StoryNotice.show(
                    binding.cloudBrowserRoot,
                    "已挂载「$displayName」（${tracks.size} 集）到儿童桌面",
                    Snackbar.LENGTH_LONG
                )
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showCollectionMountDialog(
        src: CloudSourceConfig,
        cur: NavLevel,
        subFolders: List<CloudFileItem>
    ) {
        val etName = EditText(this).apply {
            setText(cur.folderName)
            setPadding(dp(24), dp(14), dp(24), dp(14))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("挂载为合集卡片")
            .setMessage("将扫描当前目录下的 ${subFolders.size} 个子文件夹，在首页生成 1 张合集卡片（点进先选书再听剧集）。")
            .setView(etName)
            .setPositiveButton("开始扫描并挂载") { _, _ ->
                val displayName = etName.text.toString().trim().ifEmpty { cur.folderName }
                scanAndSaveCollection(src, cur.folderId, displayName, subFolders)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun scanAndSaveCollection(
        src: CloudSourceConfig,
        folderId: String,
        displayName: String,
        subFolders: List<CloudFileItem>
    ) {
        isScanningCollection = true
        binding.btnMountCurrentFolder.isEnabled = false
        binding.progressLoading.visibility = View.VISIBLE
        binding.btnMountCurrentFolder.text = "正在扫描合集目录 (0 / ${subFolders.size})…"

        lifecycleScope.launch {
            try {
                val books = CloudManager.scanCollectionBooks(src, subFolders) { done, total ->
                    binding.btnMountCurrentFolder.text = "正在扫描合集目录 ($done / $total)…"
                }
                binding.progressLoading.visibility = View.GONE
                binding.btnMountCurrentFolder.isEnabled = true
                isScanningCollection = false
                binding.btnMountCurrentFolder.text = "挂载为合集卡片（含 ${subFolders.size} 个子文件夹）"

                if (books.isEmpty()) {
                    com.storybox.launcher.ui.StoryNotice.show(
                        binding.cloudBrowserRoot,
                        "子文件夹内未扫描到可播放的音频文件",
                        Snackbar.LENGTH_LONG
                    )
                } else {
                    val totalTracks = books.sumOf { it.tracks.size }
                    cloudStore.saveMountedAlbum(
                        MountedCloudAlbum(
                            id = UUID.randomUUID().toString(),
                            sourceId = src.id,
                            sourceType = src.type,
                            name = displayName,
                            remoteFolderId = folderId,
                            subAlbums = books
                        )
                    )
                    com.storybox.launcher.ui.StoryNotice.show(
                        binding.cloudBrowserRoot,
                        "已挂载合集「$displayName」（${books.size} 部 · $totalTracks 集）",
                        Snackbar.LENGTH_LONG
                    )
                }
            } catch (e: Exception) {
                binding.progressLoading.visibility = View.GONE
                binding.btnMountCurrentFolder.isEnabled = true
                isScanningCollection = false
                binding.btnMountCurrentFolder.text = "挂载为合集卡片（含 ${subFolders.size} 个子文件夹）"
                com.storybox.launcher.ui.StoryNotice.show(
                    binding.cloudBrowserRoot,
                    "扫描失败：${e.message}",
                    Snackbar.LENGTH_LONG,
                    tone = com.storybox.launcher.ui.StoryNotice.Tone.ERROR
                )
            }
        }
    }

    private class CloudFileAdapter(
        private val onClick: (CloudFileItem) -> Unit
    ) : RecyclerView.Adapter<CloudFileAdapter.VH>() {

        private var items: List<CloudFileItem> = emptyList()

        fun submitList(newItems: List<CloudFileItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        inner class VH(val b: ItemCloudFileRowBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemCloudFileRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(b)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            val ctx = holder.itemView.context
            holder.b.tvFileName.text = item.name
            when {
                item.isFolder -> {
                    holder.b.ivFileIcon.setImageResource(R.drawable.ic_folder)
                    holder.b.ivFileIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.accent_primary_ink))
                    holder.b.ivFileChevron.visibility = View.VISIBLE
                }
                CloudManager.isAudioFile(item.name) -> {
                    holder.b.ivFileIcon.setImageResource(R.drawable.ic_music_note)
                    holder.b.ivFileIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.accent_sage))
                    holder.b.ivFileChevron.visibility = View.GONE
                }
                else -> {
                    holder.b.ivFileIcon.setImageResource(R.drawable.ic_file)
                    holder.b.ivFileIcon.setColorFilter(ContextCompat.getColor(ctx, R.color.ink_secondary))
                    holder.b.ivFileChevron.visibility = View.GONE
                }
            }
            holder.itemView.setOnClickListener { onClick(item) }
        }
    }
}
