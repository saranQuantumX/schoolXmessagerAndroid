package com.schoolx.schoolxmessenger.feature.parentside.preview

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.core.utils.AttachmentDownloadManager
import com.schoolx.schoolxmessenger.core.utils.ConfirmationDialogHelper
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.ActivityAttachmentPreviewBinding
import kotlinx.coroutines.launch
import java.net.URLEncoder

/**
 * Enterprise Parent-Side Attachment Preview Page (1:1 Parity with iOS ParentAttachmentPreviewViewController):
 * - Displays in-app preview of school circulars, homework attachments, and event documents via WebView.
 * - Downloads files directly into device storage under:
 *     Downloads/schoolXmessenger/<MenuName>/<FileName>
 * - Tailored for parents with child badge context and one-click download.
 */
class ParentAttachmentPreviewActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_URL = "extra_url"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_FILE_NAME = "extra_file_name"
        const val EXTRA_MENU_NAME = "extra_menu_name"
        const val EXTRA_FILE_TYPE = "extra_file_type"

        fun start(
            context: Context,
            url: String,
            title: String? = null,
            fileName: String? = null,
            menuName: String = "Circulars",
            fileType: String? = null
        ) {
            val intent = Intent(context, ParentAttachmentPreviewActivity::class.java).apply {
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_FILE_NAME, fileName)
                putExtra(EXTRA_MENU_NAME, menuName)
                putExtra(EXTRA_FILE_TYPE, fileType)
            }
            context.startActivity(intent)
        }
    }

    private lateinit var binding: ActivityAttachmentPreviewBinding
    private var fileUrl: String = ""
    private var fileTitle: String = ""
    private var fileName: String = ""
    private var menuName: String = "Circulars"
    private var fileType: String = "FILE"

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            executeDownload()
        } else {
            AttachmentDownloadManager.showPermissionDeniedDialog(
                this,
                "Storage / Notification permission is required to save school circulars to your device."
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAttachmentPreviewBinding.inflate(layoutInflater)
        setContentView(binding.root)

        StatusBarUtils.initStatusBar(this, binding.headerContainer, lightStatusBar = false)

        fileUrl = intent.getStringExtra(EXTRA_URL).orEmpty()
        fileTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Parent Notice" }
        fileName = intent.getStringExtra(EXTRA_FILE_NAME).orEmpty().ifBlank {
            AttachmentDownloadManager.sanitizeFileName(null, fileUrl)
        }
        menuName = intent.getStringExtra(EXTRA_MENU_NAME).orEmpty().ifBlank { "Circulars" }
        fileType = intent.getStringExtra(EXTRA_FILE_TYPE).orEmpty().ifBlank {
            detectType(fileName, fileUrl)
        }.uppercase()

        setupHeaderAndInfo()
        setupListeners()
        setupWebView()
        loadPreview()
    }

    private fun detectType(name: String, url: String): String {
        val target = "$name $url".lowercase()
        return when {
            target.contains(".pdf") -> "PDF"
            target.contains(".doc") || target.contains(".docx") || target.contains("word") -> "WORD"
            target.contains(".xls") || target.contains(".xlsx") || target.contains("excel") -> "EXCEL"
            target.contains(".jpg") || target.contains(".jpeg") || target.contains(".png") || target.contains(".webp") -> "IMAGE"
            else -> "FILE"
        }
    }

    private fun setupHeaderAndInfo() {
        val child = SessionManager.selectedChild
        val childName = child?.name?.takeIf { it.isNotBlank() } ?: "Child Portal"
        binding.tvHeaderTitle.text = fileTitle
        binding.tvHeaderSubtitle.text = "$childName • $menuName"
        binding.tvFileName.text = fileName
        binding.tvFileTypeBadge.text = fileType
        binding.tvMenuBadge.text = "Saved folder: schoolXmessenger/$menuName"

        val (badgeBg, badgeFg) = when (fileType) {
            "PDF" -> "#FEE2E2" to "#B91C1C"
            "WORD" -> "#DBEAFE" to "#1D4ED8"
            "IMAGE" -> "#DCFCE7" to "#15803D"
            else -> "#F1F5F9" to "#475569"
        }
        binding.tvFileTypeBadge.setBackgroundResource(R.drawable.bg_badge_rounded)
        binding.tvFileTypeBadge.background.setTint(Color.parseColor(badgeBg))
        binding.tvFileTypeBadge.setTextColor(Color.parseColor(badgeFg))
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { finish() }

        binding.btnShare.setOnClickListener { shareAttachment() }

        val downloadAction = View.OnClickListener { confirmAndDownload() }
        binding.btnHeaderDownload.setOnClickListener(downloadAction)
        binding.btnBannerDownload.setOnClickListener(downloadAction)
        binding.btnErrorDownload.setOnClickListener(downloadAction)
        // [2026-11-25] Vimeo videos play here; there is no file to download
        if (fileUrl.startsWith("https://player.vimeo.com/")) {
            binding.btnHeaderDownload.visibility = View.GONE
            binding.btnBannerDownload.visibility = View.GONE
            binding.btnErrorDownload.visibility = View.GONE
        }
        binding.btnRetry.setOnClickListener { loadPreview() }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val web = binding.webViewPreview
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            allowFileAccess = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                binding.progressLoading.progress = newProgress
                binding.progressLoading.visibility = if (newProgress < 100) View.VISIBLE else View.GONE
            }
        }

        web.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                binding.layoutError.visibility = View.GONE
                binding.webViewPreview.visibility = View.VISIBLE
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                binding.progressLoading.visibility = View.GONE
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    binding.progressLoading.visibility = View.GONE
                    binding.webViewPreview.visibility = View.GONE
                    binding.layoutError.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun loadPreview() {
        if (fileUrl.isBlank()) {
            binding.webViewPreview.visibility = View.GONE
            binding.layoutError.visibility = View.VISIBLE
            return
        }

        binding.layoutError.visibility = View.GONE
        binding.webViewPreview.visibility = View.VISIBLE

        val lower = fileUrl.lowercase()
        when {
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp") || fileType == "IMAGE" -> {
                val html = """
                    <!DOCTYPE html>
                    <html>
                    <head>
                        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes">
                        <style>
                            body {
                                margin: 0;
                                padding: 16px;
                                background-color: #0F172A;
                                display: flex;
                                justify-content: center;
                                align-items: center;
                                min-height: 100vh;
                            }
                            img {
                                max-width: 100%;
                                height: auto;
                                border-radius: 8px;
                                box-shadow: 0 4px 16px rgba(0,0,0,0.4);
                            }
                        </style>
                    </head>
                    <body>
                        <img src="$fileUrl" alt="$fileName"/>
                    </body>
                    </html>
                """.trimIndent()
                binding.webViewPreview.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            }
            fileType == "PDF" || lower.endsWith(".pdf") || fileType == "WORD" || lower.endsWith(".doc") || lower.endsWith(".docx") -> {
                val encoded = URLEncoder.encode(fileUrl, "UTF-8")
                val viewerUrl = "https://docs.google.com/gview?embedded=true&url=$encoded"
                binding.webViewPreview.loadUrl(viewerUrl)
            }
            else -> {
                binding.webViewPreview.loadUrl(fileUrl)
            }
        }
    }

    private fun confirmAndDownload() {
        ConfirmationDialogHelper.confirmAction(
            context = this,
            title = "Download Circular Attachment",
            message = "Are you sure you want to download \"$fileName\"?\n\nTarget Folder: schoolXmessenger/$menuName",
            confirmText = "Download",
            onConfirm = {
                val perms = AttachmentDownloadManager.getRequiredDownloadPermissions()
                if (AttachmentDownloadManager.hasPermissions(this, perms)) {
                    executeDownload()
                } else {
                    permissionLauncher.launch(perms)
                }
            }
        )
    }

    private fun executeDownload() {
        val progressDialog = AlertDialog.Builder(this)
            .setMessage("Downloading \"$fileName\" to schoolXmessenger/$menuName...")
            .setCancelable(false)
            .create()
        progressDialog.show()

        lifecycleScope.launch {
            val result = AttachmentDownloadManager.downloadFileToMenuFolder(
                context = this@ParentAttachmentPreviewActivity,
                url = fileUrl,
                fileName = fileName,
                menuName = menuName
            )
            progressDialog.dismiss()

            if (result.success) {
                AlertDialog.Builder(this@ParentAttachmentPreviewActivity)
                    .setTitle("Download Complete")
                    .setMessage("Circular saved successfully!\n\nFolder: ${result.displayPath}")
                    .setPositiveButton("Open File") { _, _ ->
                        result.fileUri?.let { uri ->
                            try {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, result.mimeType)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                startActivity(intent)
                            } catch (_: Exception) {
                                Toast.makeText(this@ParentAttachmentPreviewActivity, "No app available to open this file", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    .setNegativeButton("OK", null)
                    .show()
            } else {
                Toast.makeText(
                    this@ParentAttachmentPreviewActivity,
                    result.errorMessage ?: "Failed to download file",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun shareAttachment() {
        if (fileUrl.isBlank()) return
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, fileTitle)
            putExtra(Intent.EXTRA_TEXT, "$fileTitle ($fileName)\n$fileUrl")
        }
        startActivity(Intent.createChooser(shareIntent, "Share Circular"))
    }

    override fun onDestroy() {
        binding.webViewPreview.stopLoading()
        binding.webViewPreview.destroy()
        super.onDestroy()
    }
}
