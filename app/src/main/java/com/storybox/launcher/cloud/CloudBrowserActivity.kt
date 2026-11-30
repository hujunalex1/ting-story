package com.storybox.launcher.cloud

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.storybox.launcher.R
import com.storybox.launcher.StoryBoxApp
import com.storybox.launcher.databinding.ActivityCloudBrowserBinding
import com.storybox.launcher.model.SourceType
import kotlinx.coroutines.CoroutineScope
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCloudBrowserBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val sourceId = intent.getStringExtra("source_id") ?: ""
        source = cloudStore.getSourceById(sourceId)
        val src = source
        if (src == null) {
            Toast.makeText(this, "未找到网盘配置", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        binding.tvBrowserTitle.text = "${src.type.badge} ${src.name}"
        binding.rvCloudFiles.layoutManager = LinearLayoutManager(this)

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

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        navigateUpOrFinish()
    }

    private fun navigateUpOrFinish() {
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

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val items = withContext(Dispatchers.IO) {
                    CloudManager.listFolder(src, cur.folderId)
                }
                currentItems = items
                binding.progressLoading.visibility = View.GONE
                val audioCount = CloudManager.extractAudioTracks(items).size
                binding.btnMountCurrentFolder.text = if (audioCount > 0) {
                    "✓ 挂载当前文件夹（发现 $audioCount 个故事音频）"
                } else {
                    "✓ 挂载当前文件夹到儿童桌面"
                }

                if (items.isEmpty()) {
                    binding.tvBrowserStatus.text = "当前文件夹为空"
                    binding.tvBrowserStatus.visibility = View.VISIBLE
                } else {
                    binding.rvCloudFiles.visibility = View.VISIBLE
                    binding.rvCloudFiles.adapter = CloudFileAdapter(items) { item ->
                        if (item.isFolder) {
                            navStack.add(NavLevel(item.id, item.name))
                            loadCurrentFolder()
                        } else {
                            Toast.makeText(
                                this@CloudBrowserActivity,
                                "请点击上方按钮挂载整个文件夹，小朋友就能在桌面直接听啦",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            } catch (e: Exception) {
                binding.progressLoading.visibility = View.GONE
                binding.tvBrowserStatus.text = "加载失败：${e.message}"
                binding.tvBrowserStatus.visibility = View.VISIBLE
            }
        }
    }

    private fun mountCurrentFolder() {
        val src = source ?: return
        val cur = navStack.last()
        val tracks = CloudManager.extractAudioTracks(currentItems)
        if (tracks.isEmpty()) {
            Toast.makeText(this, "当前文件夹内没有可播放的 MP3/M4A 音频，请先点进具体故事文件夹", Toast.LENGTH_LONG).show()
            return
        }

        val etName = EditText(this).apply {
            setText(cur.folderName)
            setPadding(48, 28, 48, 28)
        }
        AlertDialog.Builder(this)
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
                Toast.makeText(this, "✅ 已挂载「$displayName」（${tracks.size} 集）到儿童桌面！", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private class CloudFileAdapter(
        private val items: List<CloudFileItem>,
        private val onClick: (CloudFileItem) -> Unit
    ) : RecyclerView.Adapter<CloudFileAdapter.VH>() {

        inner class VH(val tv: TextView) : RecyclerView.ViewHolder(tv)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val tv = TextView(parent.context).apply {
                setBackgroundResource(R.drawable.bg_card_white)
                setPadding(36, 30, 36, 30)
                textSize = 15f
                setTextColor(parent.context.getColor(R.color.warm_ink))
                val lp = RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    RecyclerView.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = 16
                layoutParams = lp
            }
            return VH(tv)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            val icon = when {
                item.isFolder -> "📁"
                CloudManager.isAudioFile(item.name) -> "🎵"
                else -> "📄"
            }
            holder.tv.text = "$icon  ${item.name}"
            holder.tv.setOnClickListener { onClick(item) }
        }
    }
}
