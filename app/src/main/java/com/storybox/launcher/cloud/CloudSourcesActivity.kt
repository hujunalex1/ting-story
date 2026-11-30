package com.storybox.launcher.cloud

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.storybox.launcher.R
import com.storybox.launcher.StoryBoxApp
import com.storybox.launcher.databinding.ActivityCloudSourcesBinding
import com.storybox.launcher.model.SourceType
import java.util.UUID

class CloudSourcesActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCloudSourcesBinding
    private val cloudStore by lazy { StoryBoxApp.instance.cloudStore }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCloudSourcesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnCloudBack.setOnClickListener { finish() }

        binding.btnAddQuark.setOnClickListener {
            startActivity(Intent(this, QuarkLoginActivity::class.java))
        }
        binding.btnAddWebDav.setOnClickListener {
            showWebDavDialog()
        }
        binding.btnAddBaidu.setOnClickListener {
            startActivity(Intent(this, BaiduLoginActivity::class.java))
        }
        binding.btnAddAliyun.setOnClickListener {
            showReservedApiDialog(SourceType.ALIYUN, "阿里云盘开放平台", "ClientID", "ClientSecret")
        }
    }

    override fun onResume() {
        super.onResume()
        renderLists()
    }

    private fun renderLists() {
        // 1. 已绑定网盘
        binding.containerSources.removeAllViews()
        val sources = cloudStore.getSources()
        if (sources.isEmpty()) {
            binding.containerSources.addView(makeEmptyText("尚未绑定网盘，点击上方「夸克网盘」或「WebDAV」即可添加"))
        } else {
            for (src in sources) {
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setBackgroundResource(R.drawable.bg_card_white)
                    setPadding(36, 30, 36, 30)
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    lp.bottomMargin = 20
                    layoutParams = lp
                }
                val info = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val title = TextView(this).apply {
                    text = "${src.type.badge} ${src.name}"
                    textSize = 16f
                    setTextColor(getColor(R.color.warm_ink))
                    setTypeface(null, android.graphics.Typeface.BOLD)
                }
                val sub = TextView(this).apply {
                    text = when (src.type) {
                        SourceType.QUARK -> "夸克网盘 · 点击选择故事文件夹"
                        SourceType.WEBDAV -> src.baseUrl
                        SourceType.BAIDU -> "百度网盘 · 点击选择故事文件夹"
                        SourceType.ALIYUN -> "阿里云盘 · 已配置 Key: ${src.clientId.take(6)}..."
                        SourceType.LOCAL -> "本地"
                    }
                    textSize = 12f
                    setTextColor(getColor(R.color.warm_ink_secondary))
                }
                info.addView(title)
                info.addView(sub)

                val btnDel = TextView(this).apply {
                    text = "删除"
                    textSize = 13f
                    setTextColor(getColor(R.color.peach_pink))
                    setPadding(24, 12, 8, 12)
                    setOnClickListener {
                        AlertDialog.Builder(this@CloudSourcesActivity)
                            .setTitle("删除网盘源")
                            .setMessage("确定移除「${src.name}」及其挂载的云端故事集吗？")
                            .setPositiveButton("删除") { _, _ ->
                                cloudStore.deleteSource(src.id)
                                renderLists()
                            }
                            .setNegativeButton("取消", null)
                            .show()
                    }
                }

                card.addView(info)
                card.addView(btnDel)
                card.setOnClickListener {
                    if (src.type == SourceType.QUARK || src.type == SourceType.WEBDAV || src.type == SourceType.BAIDU) {
                        val intent = Intent(this, CloudBrowserActivity::class.java).apply {
                            putExtra("source_id", src.id)
                        }
                        startActivity(intent)
                    } else {
                        Toast.makeText(
                            this,
                            "${src.type.displayName}已保存配置，当前建议通过 WebDAV / OpenList 直接挂载播放",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                binding.containerSources.addView(card)
            }
        }

        // 2. 已挂载到桌面的云端故事集
        binding.containerMountedAlbums.removeAllViews()
        val mounted = cloudStore.getMountedAlbums()
        if (mounted.isEmpty()) {
            binding.containerMountedAlbums.addView(makeEmptyText("暂未挂载云端故事文件夹，点击上方已绑定网盘进入目录勾选"))
        } else {
            for (album in mounted) {
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setBackgroundResource(R.drawable.bg_card_white)
                    setPadding(36, 28, 36, 28)
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    lp.bottomMargin = 18
                    layoutParams = lp
                }
                val tv = TextView(this).apply {
                    text = "${album.sourceType.badge} ${album.name}（${album.tracks.size} 集）"
                    textSize = 15f
                    setTextColor(getColor(R.color.warm_ink))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val btnRemove = TextView(this).apply {
                    text = "移除"
                    textSize = 13f
                    setTextColor(getColor(R.color.peach_pink))
                    setPadding(24, 8, 8, 8)
                    setOnClickListener {
                        cloudStore.removeMountedAlbum(album.id)
                        renderLists()
                    }
                }
                card.addView(tv)
                card.addView(btnRemove)
                binding.containerMountedAlbums.addView(card)
            }
        }
    }

    private fun makeEmptyText(msg: String): TextView = TextView(this).apply {
        text = msg
        textSize = 13f
        setTextColor(getColor(R.color.warm_ink_secondary))
        setPadding(12, 12, 12, 16)
    }

    private fun showWebDavDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }
        val etName = EditText(this).apply { hint = "名称（如：家里NAS / AList）"; setText("WebDAV 网盘") }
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

        AlertDialog.Builder(this)
            .setTitle("🌐 添加 WebDAV 网盘")
            .setMessage("支持坚果云、群晖/飞牛/极空间 NAS，或通过 AList/OpenList 挂载百度/阿里/夸克网盘")
            .setView(box)
            .setPositiveButton("保存并浏览") { _, _ ->
                val url = etUrl.text.toString().trim()
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    Toast.makeText(this, "请输入 http:// 或 https:// 开头的有效地址", Toast.LENGTH_SHORT).show()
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
            setPadding(48, 24, 48, 12)
        }
        val etId = EditText(this).apply { hint = "输入 $idLabel" }
        val etSecret = EditText(this).apply {
            hint = "输入 $secretLabel"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        box.addView(etId); box.addView(etSecret)

        AlertDialog.Builder(this)
            .setTitle("☁️ 配置 ${type.displayName}")
            .setMessage("可在 $platformName 申请个人开发者凭据并保存在此处；若暂未申请，推荐使用「WebDAV + OpenList/AList」免审核直接挂载。")
            .setView(box)
            .setPositiveButton("保存凭据") { _, _ ->
                val cid = etId.text.toString().trim()
                if (cid.isEmpty()) {
                    Toast.makeText(this, "请输入 $idLabel", Toast.LENGTH_SHORT).show()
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
                Toast.makeText(this, "${type.displayName} 凭据已保存", Toast.LENGTH_SHORT).show()
                renderLists()
            }
            .setNegativeButton("取消", null)
            .show()
    }
}
