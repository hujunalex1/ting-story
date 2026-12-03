package com.storybox.launcher.cloud

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.storybox.launcher.StoryBoxApp
import com.storybox.launcher.databinding.ActivityQuarkLoginBinding
import com.storybox.launcher.model.SourceType
import com.storybox.launcher.ui.UiHelpers.applyTactilePress
import com.storybox.launcher.ui.UiHelpers.dp
import com.storybox.launcher.ui.UiHelpers.setupEdgeToEdge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class QuarkLoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityQuarkLoginBinding
    private val cloudStore by lazy { StoryBoxApp.instance.cloudStore }
    private var updateSourceId: String? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityQuarkLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge(binding.quarkLoginRoot)
        updateSourceId = intent.getStringExtra("update_source_id")
        updateSourceId?.let { id ->
            cloudStore.getSourceById(id)?.let { existing ->
                binding.tvQuarkHint.text = "正在更新「${existing.name}」登录态，原有挂载专辑与进度均保留"
            }
        }

        binding.btnQuarkBack.applyTactilePress()
        binding.btnQuarkBack.setOnClickListener { finish() }
        binding.btnExtractCookie.setOnClickListener { extractAndVerifyCookie() }
        binding.btnManualCookie.setOnClickListener { showManualCookieDialog() }

        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(binding.webViewQuark, true)

        binding.webViewQuark.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            // 夸克识别移动端 UA 会强制跳转「立即下载」落地页，伪装桌面端浏览器才能进入网页登录
            userAgentString =
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        }
        binding.webViewQuark.webChromeClient = WebChromeClient()
        binding.webViewQuark.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    return true
                }
                return false
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                checkQuarkLoginState()
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                checkQuarkLoginState()
            }
        }
        binding.webViewQuark.loadUrl("https://pan.quark.cn/")
    }

    override fun onDestroy() {
        binding.webViewQuark.stopLoading()
        binding.webViewQuark.destroy()
        super.onDestroy()
    }

    private fun checkQuarkLoginState() {
        val c = collectQuarkCookies()
        if (c.contains("__pus=") || c.contains("__puus=")) {
            binding.tvQuarkHint.text = "已检测到夸克登录态，请点击右上角「完成导入」"
        }
    }

    private fun collectQuarkCookies(): String {
        val cm = CookieManager.getInstance()
        cm.flush()
        val parts = listOfNotNull(
            cm.getCookie("https://pan.quark.cn"),
            cm.getCookie("https://drive-pc.quark.cn"),
            cm.getCookie("https://quark.cn")
        )
        val map = linkedMapOf<String, String>()
        for (raw in parts) {
            raw.split(";").forEach { kv ->
                val idx = kv.indexOf('=')
                if (idx > 0) {
                    map[kv.substring(0, idx).trim()] = kv.substring(idx + 1).trim()
                }
            }
        }
        return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun extractAndVerifyCookie() {
        val cookie = collectQuarkCookies()
        if (cookie.isBlank()) {
            com.storybox.launcher.ui.StoryNotice.show(
                binding.quarkLoginRoot,
                "暂未检测到夸克登录 Cookie，请先完成登录",
                tone = com.storybox.launcher.ui.StoryNotice.Tone.ERROR
            )
            return
        }
        verifyAndSaveCookie(cookie)
    }

    private fun showManualCookieDialog() {
        val et = EditText(this).apply {
            hint = "粘贴从浏览器复制的夸克 Cookie（含 __pus / __puus）"
            setPadding(dp(20), dp(14), dp(20), dp(14))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("手动导入夸克 Cookie")
            .setView(et)
            .setPositiveButton("验证并导入") { _, _ ->
                val raw = et.text.toString().trim()
                if (raw.isNotEmpty()) verifyAndSaveCookie(raw)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun verifyAndSaveCookie(cookie: String) {
        binding.tvQuarkHint.text = "正在验证夸克网盘连接…"
        lifecycleScope.launch {
            try {
                var latestCookie = cookie
                withContext(Dispatchers.IO) {
                    QuarkClient.listFolder(cookie, "0") { refreshed ->
                        if (refreshed.isNotBlank()) latestCookie = refreshed
                    }
                }
                val existing = updateSourceId?.let { cloudStore.getSourceById(it) }
                if (existing != null) {
                    cloudStore.saveSource(existing.copy(cookie = latestCookie))
                    setResult(RESULT_OK, Intent().putExtra("updated_source_name", existing.name))
                    finish()
                } else {
                    val cfg = CloudSourceConfig(
                        id = UUID.randomUUID().toString(),
                        type = SourceType.QUARK,
                        name = "我的夸克网盘",
                        cookie = latestCookie
                    )
                    cloudStore.saveSource(cfg)
                    startActivity(
                        Intent(this@QuarkLoginActivity, CloudBrowserActivity::class.java)
                            .putExtra("source_id", cfg.id)
                    )
                    finish()
                }
            } catch (e: Exception) {
                binding.tvQuarkHint.text = "验证失败：${e.message}"
                com.storybox.launcher.ui.StoryNotice.show(
                    binding.quarkLoginRoot,
                    e.message ?: "验证失败",
                    Snackbar.LENGTH_LONG,
                    tone = com.storybox.launcher.ui.StoryNotice.Tone.ERROR
                )
            }
        }
    }
}
