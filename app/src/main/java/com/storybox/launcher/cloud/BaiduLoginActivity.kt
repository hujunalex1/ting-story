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
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.storybox.launcher.StoryBoxApp
import com.storybox.launcher.databinding.ActivityBaiduLoginBinding
import com.storybox.launcher.model.SourceType
import com.storybox.launcher.ui.UiHelpers.applyTactilePress
import com.storybox.launcher.ui.UiHelpers.dp
import com.storybox.launcher.ui.UiHelpers.setupEdgeToEdge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class BaiduLoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBaiduLoginBinding
    private val cloudStore by lazy { StoryBoxApp.instance.cloudStore }
    private var updateSourceId: String? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBaiduLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupEdgeToEdge(binding.baiduLoginRoot)
        updateSourceId = intent.getStringExtra("update_source_id")
        updateSourceId?.let { id ->
            cloudStore.getSourceById(id)?.let { existing ->
                binding.tvBaiduHint.text = "正在更新「${existing.name}」登录态，原有挂载专辑与进度均保留"
            }
        }

        binding.btnBaiduBack.applyTactilePress()
        binding.btnBaiduBack.setOnClickListener { finish() }
        binding.btnBaiduExtract.setOnClickListener { extractAndVerifyCookie() }
        binding.btnBaiduManual.setOnClickListener { showManualDialog() }

        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(binding.webViewBaidu, true)

        binding.webViewBaidu.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            userAgentString =
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        }
        binding.webViewBaidu.webChromeClient = WebChromeClient()
        binding.webViewBaidu.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                return !url.startsWith("http://") && !url.startsWith("https://")
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                val c = collectBaiduCookies()
                if (c.contains("BDUSS=")) {
                    binding.tvBaiduHint.text = "已检测到百度网盘登录态，请点击右上角「完成导入」"
                }
            }
        }
        binding.webViewBaidu.loadUrl("https://pan.baidu.com/")
    }

    override fun onDestroy() {
        binding.webViewBaidu.stopLoading()
        binding.webViewBaidu.destroy()
        super.onDestroy()
    }

    private fun collectBaiduCookies(): String {
        val cm = CookieManager.getInstance()
        cm.flush()
        val parts = listOfNotNull(
            cm.getCookie("https://pan.baidu.com"),
            cm.getCookie("https://baidu.com"),
            cm.getCookie("https://passport.baidu.com")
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
        val cookie = collectBaiduCookies()
        if (!cookie.contains("BDUSS=")) {
            com.storybox.launcher.ui.StoryNotice.show(
                binding.baiduLoginRoot,
                "尚未检测到登录态（BDUSS），请先完成百度账号登录",
                Snackbar.LENGTH_LONG,
                tone = com.storybox.launcher.ui.StoryNotice.Tone.ERROR
            )
            return
        }
        verifyAndSave(cookie = cookie, accessToken = "")
    }

    private fun showManualDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(12), dp(22), dp(6))
        }
        val etCookie = EditText(this).apply {
            hint = "方式 A：粘贴百度网盘 Cookie（含 BDUSS 和 STOKEN）"
        }
        val etToken = EditText(this).apply {
            hint = "方式 B（可选）：填入开放平台 AccessToken"
        }
        box.addView(etCookie)
        box.addView(etToken)

        MaterialAlertDialogBuilder(this)
            .setTitle("手动导入百度网盘凭据")
            .setView(box)
            .setPositiveButton("验证并导入") { _, _ ->
                val cookie = etCookie.text.toString().trim()
                val token = etToken.text.toString().trim()
                if (cookie.isEmpty() && token.isEmpty()) {
                    com.storybox.launcher.ui.StoryNotice.show(
                        binding.baiduLoginRoot,
                        "请至少填写 Cookie 或 AccessToken",
                        tone = com.storybox.launcher.ui.StoryNotice.Tone.ERROR
                    )
                    return@setPositiveButton
                }
                verifyAndSave(cookie = cookie, accessToken = token)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun verifyAndSave(cookie: String, accessToken: String) {
        binding.tvBaiduHint.text = "正在验证百度网盘连接…"
        val existing = updateSourceId?.let { cloudStore.getSourceById(it) }
        val cfg = existing?.copy(cookie = cookie, accessToken = accessToken)
            ?: CloudSourceConfig(
                id = UUID.randomUUID().toString(),
                type = SourceType.BAIDU,
                name = "我的百度网盘",
                cookie = cookie,
                accessToken = accessToken
            )
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    BaiduPanClient.listFolder(cfg, "/")
                }
                cloudStore.saveSource(cfg)
                if (existing != null) {
                    setResult(RESULT_OK, Intent().putExtra("updated_source_name", existing.name))
                    finish()
                } else {
                    startActivity(
                        Intent(this@BaiduLoginActivity, CloudBrowserActivity::class.java)
                            .putExtra("source_id", cfg.id)
                    )
                    finish()
                }
            } catch (e: Exception) {
                binding.tvBaiduHint.text = "验证失败：${e.message}"
                com.storybox.launcher.ui.StoryNotice.show(
                    binding.baiduLoginRoot,
                    e.message ?: "验证失败",
                    Snackbar.LENGTH_LONG,
                    tone = com.storybox.launcher.ui.StoryNotice.Tone.ERROR
                )
            }
        }
    }
}
