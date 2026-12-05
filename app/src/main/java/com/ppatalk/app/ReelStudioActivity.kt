package com.ppatalk.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.webkit.WebViewAssetLoader
import androidx.media3.common.MediaItem
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.io.FileOutputStream
import java.util.Base64

class ReelStudioActivity : ComponentActivity() {
    private lateinit var web: WebView
    private var outputFile: File? = null
    private var outputStream: FileOutputStream? = null
    private var pendingFile: ValueCallback<Array<Uri>>? = null
    private var exporting = false

    private val picker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        val uris = if (result.resultCode == Activity.RESULT_OK && data != null) {
            data.clipData?.let { clip -> Array(clip.itemCount) { clip.getItemAt(it).uri } }
                ?: data.data?.let { arrayOf(it) }
        } else null
        pendingFile?.onReceiveValue(uris)
        pendingFile = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            addJavascriptInterface(EditorBridge(), "AndroidSaver")
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?) =
                    request?.url?.let { loader.shouldInterceptRequest(it) }
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) =
                    request?.url?.host != "appassets.androidplatform.net"
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(view: WebView?, callback: ValueCallback<Array<Uri>>?, params: FileChooserParams?): Boolean {
                    pendingFile?.onReceiveValue(null)
                    pendingFile = callback
                    val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                        putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("video/*", "image/*", "audio/*"))
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                    picker.launch(intent)
                    return true
                }
            }
        }
        setContentView(web)
        web.loadUrl("https://appassets.androidplatform.net/assets/reelstudio/index.html")
    }

    inner class EditorBridge {
        @JavascriptInterface fun begin(name: String, mime: String): Boolean = synchronized(this) {
            runCatching {
                outputStream?.close()
                val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(100)
                outputFile = File(cacheDir, safe).also { if (it.exists()) it.delete() }
                outputStream = FileOutputStream(outputFile!!)
                true
            }.getOrDefault(false)
        }
        @JavascriptInterface fun chunk(base64: String): Boolean = synchronized(this) {
            runCatching {
                val bytes = Base64.getDecoder().decode(base64)
                outputStream?.write(bytes) ?: return false
                true
            }.getOrDefault(false)
        }
        @JavascriptInterface fun end(): Boolean = synchronized(this) {
            runCatching { outputStream?.flush(); outputStream?.close(); outputStream = null }.isSuccess
                .also { if (it) runOnUiThread { convertOrReturn() } }
        }
    }

    private fun convertOrReturn() {
        if (exporting) return
        val source = outputFile ?: return showError("Edited video was not created")
        if (!source.exists() || source.length() == 0L) return showError("Edited video is empty")
        if (source.extension.equals("mp4", true)) return returnVideo(source)
        exporting = true
        val mp4 = File(cacheDir, "ppa_reel_${System.currentTimeMillis()}.mp4")
        val transformer = Transformer.Builder(this).addListener(object : Transformer.Listener {
            override fun onCompleted(composition: androidx.media3.transformer.Composition, result: ExportResult) {
                source.delete()
                exporting = false
                returnVideo(mp4)
            }
            override fun onError(composition: androidx.media3.transformer.Composition, result: ExportResult, exception: ExportException) {
                exporting = false
                mp4.delete()
                showError("This device could not convert the edited video to MP4. Try a shorter clip or another source video.")
            }
        }).build()
        runCatching {
            transformer.start(EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(source))).build(), mp4.absolutePath)
        }.onFailure {
            exporting = false
            mp4.delete()
            showError("MP4 conversion could not start: ${it.localizedMessage ?: "unsupported video"}")
        }
    }

    private fun returnVideo(file: File) {
        setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_VIDEO_PATH, file.absolutePath))
        finish()
    }
    private fun showError(message: String) {
        runOnUiThread {
            if (::web.isInitialized) web.evaluateJavascript(
                "document.querySelector('#msg').textContent=${org.json.JSONObject.quote(message)}; document.querySelector('#sv').disabled=false;", null
            )
            exporting = false
        }
    }
    override fun onDestroy() {
        runCatching { outputStream?.close() }
        pendingFile?.onReceiveValue(null)
        if (::web.isInitialized) { web.removeJavascriptInterface("AndroidSaver"); web.destroy() }
        super.onDestroy()
    }
    companion object { const val EXTRA_VIDEO_PATH = "com.ppatalk.app.EXTRA_REEL_VIDEO_PATH" }
}
