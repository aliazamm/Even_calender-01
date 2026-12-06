
package com.manikganj.sangbadchitra

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private lateinit var offlineView: LinearLayout

    private var fileChooserCallback:
        android.webkit.ValueCallback<Array<Uri>>? = null

    private var popupWebView: WebView? = null

    private val startUrl =
        "https://script.google.com/macros/s/AKfycbzWYD0eJupPyP5xRQigjb-EflORgAYvxICBlQZqwvrJDI_EQ7WNUBNMa_NW5dPeGkcX/exec"

    // নিজের ওয়েবসাইটের Google Apps Script ডোমেইন
    private val internalHosts = setOf(
        "script.google.com",
        "script.googleusercontent.com"
    )

    private val filePicker = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->

        val callback = fileChooserCallback
        fileChooserCallback = null

        if (callback != null) {
            val data = result.data

            val results =
                if (result.resultCode == RESULT_OK && data != null) {
                    WebChromeClient.FileChooserParams.parseResult(
                        result.resultCode,
                        data
                    )
                } else null

            callback.onReceiveValue(results)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFFFFFFF.toInt())
        }

        // Toolbar
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(16, 10, 12, 10)
            setBackgroundColor(0xFF123B78.toInt())
        }

        val title = TextView(this).apply {
            text = "মানিকগঞ্জ সংবাদচিত্র"
            textSize = 18f
            setTextColor(0xFFFFFFFF.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams =
                LinearLayout.LayoutParams(0, -2, 1f)
        }

        val shareButton = Button(this).apply {
            text = "শেয়ার"
            setOnClickListener {
                sharePage()
            }
        }

        val refreshButton = Button(this).apply {
            text = "রিফ্রেশ"
            setOnClickListener {
                loadWebsite()
            }
        }

        toolbar.addView(title)
        toolbar.addView(shareButton)
        toolbar.addView(refreshButton)

        progress = ProgressBar(
            this,
            null,
            android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            visibility = View.GONE
        }

        // WebView
        webView = WebView(this).apply {

            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.loadsImagesAutomatically = true

            settings.mixedContentMode =
                WebSettings.MIXED_CONTENT_NEVER_ALLOW

            settings.javaScriptCanOpenWindowsAutomatically = true

            // নতুন উইন্ডো ও target="_blank সাপোর্ট
            settings.setSupportMultipleWindows(true)

            settings.allowFileAccess = false
            settings.allowContentAccess = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT

            CookieManager.getInstance().setAcceptCookie(true)

            CookieManager.getInstance()
                .setAcceptThirdPartyCookies(this, true)

            addJavascriptInterface(AppBridge(), "AndroidApp")
        }

        offlineView = createOfflineView()

        // WebChromeClient
        webView.webChromeClient = object : WebChromeClient() {

            override fun onProgressChanged(
                view: WebView?,
                newProgress: Int
            ) {
                progress.progress = newProgress

                progress.visibility =
                    if (newProgress in 1..99) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }
            }

            // File upload support
            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback:
                    android.webkit.ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {

                fileChooserCallback?.onReceiveValue(null)
                fileChooserCallback = filePathCallback

                return try {

                    val intent =
                        fileChooserParams?.createIntent()
                            ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                type = "*/*"
                                addCategory(Intent.CATEGORY_OPENABLE)
                            }

                    filePicker.launch(intent)
                    true

                } catch (e: Exception) {

                    fileChooserCallback = null

                    Toast.makeText(
                        this@MainActivity,
                        "ফাইল নির্বাচন করা যাচ্ছে না",
                        Toast.LENGTH_SHORT
                    ).show()

                    false
                }
            }

            // target="_blank এবং window.open সাপোর্ট
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {

                val popup = WebView(this@MainActivity)

                popup.settings.javaScriptEnabled = true
                popup.settings.domStorageEnabled = true

                popup.webViewClient = object : WebViewClient() {

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {

                        val uri = request?.url ?: return true

                        if (isInternalUrl(uri)) {
                            webView.loadUrl(uri.toString())
                        } else {
                            handleExternalUrl(uri)
                        }

                        closePopup(view)

                        return true
                    }

                    @Deprecated("Deprecated in Android API")
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        url: String?
                    ): Boolean {

                        if (url.isNullOrBlank()) return true

                        val uri = Uri.parse(url)

                        if (isInternalUrl(uri)) {
                            webView.loadUrl(url)
                        } else {
                            handleExternalUrl(uri)
                        }

                        closePopup(view)

                        return true
                    }
                }

                popupWebView = popup

                val transport =
                    resultMsg?.obj as? WebView.WebViewTransport
                        ?: return false

                transport.webView = popup
                resultMsg.sendToTarget()

                return true
            }

            override fun onCloseWindow(window: WebView?) {
                closePopup(window)
            }
        }

        // WebViewClient
        webView.webViewClient = object : WebViewClient() {

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {

                val uri = request?.url ?: return false

                return handleNavigation(uri)
            }

            @Deprecated("Deprecated in Android API")
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                url: String?
            ): Boolean {

                if (url.isNullOrBlank()) return false

                return handleNavigation(Uri.parse(url))
            }

            override fun onPageStarted(
                view: WebView?,
                url: String?,
                favicon: Bitmap?
            ) {

                if (!hasInternet()) {
                    showOffline(false)
                } else {
                    offlineView.visibility = View.GONE
                    webView.visibility = View.VISIBLE
                }
            }

            override fun onPageFinished(
                view: WebView?,
                url: String?
            ) {
                super.onPageFinished(view, url)

                // ওয়েবসাইটের navigator.share Android Share Sheet-এ পাঠানো
                view?.evaluateJavascript(
                    """
                    (function() {
                        if (window.__androidShareInstalled) return;

                        window.__androidShareInstalled = true;

                        try {
                            Object.defineProperty(navigator, 'share', {
                                configurable: true,
                                value: function(data) {
                                    data = data || {};

                                    var parts = [];

                                    if (data.title) parts.push(data.title);
                                    if (data.text) parts.push(data.text);
                                    if (data.url) parts.push(data.url);

                                    AndroidApp.share(parts.join('\n'));

                                    return Promise.resolve();
                                }
                            });

                            Object.defineProperty(navigator, 'canShare', {
                                configurable: true,
                                value: function() {
                                    return true;
                                }
                            });

                        } catch(e) {}
                    })();
                    """.trimIndent(),
                    null
                )
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    showOffline(true)
                }
            }
        }

        // Download Manager
        webView.setDownloadListener(
            DownloadListener {
                    url,
                    userAgent,
                    contentDisposition,
                    mimeType,
                    _ ->

                try {

                    val request =
                        DownloadManager.Request(Uri.parse(url))
                            .setMimeType(mimeType)
                            .addRequestHeader("User-Agent", userAgent)
                            .addRequestHeader(
                                "Cookie",
                                CookieManager.getInstance()
                                    .getCookie(url) ?: ""
                            )
                            .setTitle("মানিকগঞ্জ সংবাদচিত্র - Download")
                            .setDescription("ফাইল ডাউনলোড হচ্ছে")
                            .setNotificationVisibility(
                                DownloadManager.Request
                                    .VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                            )
                            .setDestinationInExternalPublicDir(
                                Environment.DIRECTORY_DOWNLOADS,
                                android.webkit.URLUtil.guessFileName(
                                    url,
                                    contentDisposition,
                                    mimeType
                                )
                            )

                    (getSystemService(DOWNLOAD_SERVICE)
                        as DownloadManager).enqueue(request)

                    Toast.makeText(
                        this,
                        "ডাউনলোড শুরু হয়েছে",
                        Toast.LENGTH_SHORT
                    ).show()

                } catch (e: Exception) {

                    Toast.makeText(
                        this,
                        "ডাউনলোড করা যায়নি",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )

        root.addView(toolbar)
        root.addView(
            progress,
            LinearLayout.LayoutParams(-1, 5)
        )
        root.addView(
            webView,
            LinearLayout.LayoutParams(-1, 0, 1f)
        )
        root.addView(
            offlineView,
            LinearLayout.LayoutParams(-1, 0, 1f)
        )

        setContentView(root)

        // Back button
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {

                override fun handleOnBackPressed() {

                    if (offlineView.visibility == View.VISIBLE) {
                        showExitDialog()
                    } else if (webView.canGoBack()) {
                        webView.goBack()
                    } else {
                        showExitDialog()
                    }
                }
            }
        )

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
        } else {
            loadWebsite()
        }
    }

    // নিজের ওয়েবসাইট শনাক্ত
    private fun isInternalUrl(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()

        return scheme in setOf("http", "https") &&
                host in internalHosts
    }

    // Link navigation
    private fun handleNavigation(uri: Uri): Boolean {

        val scheme = uri.scheme?.lowercase()

        if (scheme == "http" || scheme == "https") {

            if (isInternalUrl(uri)) {
                return false
            }

            handleExternalUrl(uri)
            return true
        }

        if (scheme == "intent") {
            handleIntentUrl(uri)
            return true
        }

        if (scheme in setOf(
                "tel",
                "mailto",
                "sms",
                "smsto",
                "geo",
                "whatsapp",
                "market"
            )
        ) {
            handleExternalUrl(uri)
            return true
        }

        return true
    }

    // External browser / apps
    private fun handleExternalUrl(uri: Uri) {

        try {

            when (uri.scheme?.lowercase()) {

                "tel" -> {
                    startActivity(
                        Intent(Intent.ACTION_DIAL, uri)
                    )
                }

                "mailto" -> {
                    startActivity(
                        Intent(Intent.ACTION_SENDTO, uri)
                    )
                }

                "sms", "smsto" -> {
                    startActivity(
                        Intent(Intent.ACTION_SENDTO, uri)
                    )
                }

                "http", "https" -> {

                    val browserIntent =
                        Intent(Intent.ACTION_VIEW, uri)

                    // Chrome বা অন্য Browser নির্বাচন
                    startActivity(
                        Intent.createChooser(
                            browserIntent,
                            "ব্রাউজার নির্বাচন করুন"
                        )
                    )
                }

                else -> {
                    startActivity(
                        Intent(Intent.ACTION_VIEW, uri)
                    )
                }
            }

        } catch (e: ActivityNotFoundException) {

            Toast.makeText(
                this,
                "এই লিংক খোলার উপযুক্ত অ্যাপ পাওয়া যায়নি",
                Toast.LENGTH_SHORT
            ).show()

        } catch (e: Exception) {

            Toast.makeText(
                this,
                "লিংক খোলা যাচ্ছে না",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // Android intent:// link support
    private fun handleIntentUrl(uri: Uri) {

        try {

            val intent = Intent.parseUri(
                uri.toString(),
                Intent.URI_INTENT_SCHEME
            )

            startActivity(intent)

        } catch (e: Exception) {

            try {

                val fallback =
                    Intent.parseUri(
                        uri.toString(),
                        Intent.URI_INTENT_SCHEME
                    ).getStringExtra("browser_fallback_url")

                if (!fallback.isNullOrBlank()) {
                    handleExternalUrl(Uri.parse(fallback))
                } else {
                    Toast.makeText(
                        this,
                        "লিংক খোলা যাচ্ছে না",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } catch (ex: Exception) {

                Toast.makeText(
                    this,
                    "লিংক খোলা যাচ্ছে না",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // Close popup WebView
    private fun closePopup(view: WebView?) {

        view?.post {
            view.stopLoading()
            view.destroy()

            if (popupWebView === view) {
                popupWebView = null
            }
        }
    }

    // Share current page
    private fun sharePage() {

        val url = webView.url ?: startUrl

        shareText(
            "মানিকগঞ্জ সংবাদচিত্র দেখুন:\n$url"
        )
    }

    // Android Share Sheet
    private fun shareText(text: String) {

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"

            putExtra(
                Intent.EXTRA_SUBJECT,
                "মানিকগঞ্জ সংবাদচিত্র"
            )

            putExtra(
                Intent.EXTRA_TEXT,
                text
            )
        }

        startActivity(
            Intent.createChooser(
                intent,
                "শেয়ার করুন"
            )
        )
    }

    // JavaScript Bridge
    inner class AppBridge {

        @JavascriptInterface
        fun share(text: String) {

            runOnUiThread {
                shareText(text)
            }
        }
    }

    private fun createOfflineView(): LinearLayout {

        return LinearLayout(this).apply {

            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setPadding(28, 24, 28, 24)
            setBackgroundColor(0xFFF4F7FC.toInt())

            addView(
                TextView(this@MainActivity).apply {
                    text = "ইন্টারনেট সংযোগ পাওয়া যাচ্ছে না"
                    textSize = 21f
                    typeface =
                        android.graphics.Typeface.DEFAULT_BOLD
                    setTextColor(0xFF173B70.toInt())
                    gravity = android.view.Gravity.CENTER
                }
            )

            addView(
                TextView(this@MainActivity).apply {
                    text = "আপনার ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"
                    textSize = 15f
                    setTextColor(0xFF555555.toInt())
                    gravity = android.view.Gravity.CENTER
                    setPadding(0, 12, 0, 18)
                }
            )

            addView(
                Button(this@MainActivity).apply {
                    text = "আবার চেষ্টা করুন"
                    setOnClickListener {
                        loadWebsite()
                    }
                }
            )

            visibility = View.GONE
        }
    }

    private fun hasInternet(): Boolean {

        val cm =
            getSystemService(CONNECTIVITY_SERVICE)
                    as ConnectivityManager

        val network: Network =
            cm.activeNetwork ?: return false

        val caps =
            cm.getNetworkCapabilities(network)
                ?: return false

        return caps.hasCapability(
            NetworkCapabilities.NET_CAPABILITY_INTERNET
        )
    }

    private fun showOffline(show: Boolean) {

        runOnUiThread {

            offlineView.visibility =
                if (show) View.VISIBLE else View.GONE

            webView.visibility =
                if (show) View.GONE else View.VISIBLE
        }
    }

    private fun loadWebsite() {

        if (hasInternet()) {
            showOffline(false)
            webView.loadUrl(startUrl)
        } else {
            showOffline(true)
        }
    }

    private fun showExitDialog() {

        AlertDialog.Builder(this)
            .setTitle("অ্যাপ বন্ধ করবেন?")
            .setMessage(
                "আপনি কি মানিকগঞ্জ সংবাদচিত্র থেকে বের হতে চান?"
            )
            .setNegativeButton("না", null)
            .setPositiveButton("হ্যাঁ") { _, _ ->
                finish()
            }
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {

        webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {

        fileChooserCallback?.onReceiveValue(null)

        popupWebView?.let {
            it.stopLoading()
            it.destroy()
        }

        popupWebView = null

        webView.removeJavascriptInterface("AndroidApp")
        webView.destroy()

        super.onDestroy()
    }
}
