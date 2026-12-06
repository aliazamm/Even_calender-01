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
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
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
                    setOnClickListener { loadWebsite() }
                }
            )

            visibility = View.GONE
        }
    }

    private fun hasInternet(): Boolean {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val network: Network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false

        return caps.hasCapability(
            NetworkCapabilities.NET_CAPABILITY_INTERNET
        )
    }

    private fun showOffline(show: Boolean) {
        runOnUiThread {
            offlineView.visibility = if (show) View.VISIBLE else View.GONE
            webView.visibility = if (show) View.GONE else View.VISIBLE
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
            .setMessage("আপনি কি মানিকগঞ্জ সংবাদচিত্র থেকে বের হতে চান?")
            .setNegativeButton("না", null)
            .setPositiveButton("হ্যাঁ") { _, _ -> finish() }
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        fileChooserCallback?.onReceiveValue(null)

        popupWebView?.let { popup ->
            (popup.parent as? ViewGroup)?.removeView(popup)
            popup.stopLoading()
            popup.destroy()
        }
        popupWebView = null

        webView.removeJavascriptInterface("AndroidApp")
        webView.destroy()

        super.onDestroy()
    }
}
