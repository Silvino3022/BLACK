package com.black.assistant

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.ViewGroup
import android.widget.Toast

class MainActivity : Activity() {
    inner class Bridge {
        @JavascriptInterface fun openTermux() { runOnUiThread {
            val intent = packageManager.getLaunchIntentForPackage("com.termux")
            if (intent != null) startActivity(intent)
            else {
                Toast.makeText(this@MainActivity, "Instale o Termux pelo site oficial.", Toast.LENGTH_LONG).show()
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://termux.dev/")))
            }
        } }
        @JavascriptInterface fun openExternal(url: String) { runOnUiThread {
            if (url.startsWith("https://")) startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } }
    }
    @Suppress("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8,8,8)
        window.navigationBarColor = Color.rgb(8,8,8)
        val web = WebView(this).apply {
            setBackgroundColor(Color.rgb(8,8,8))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = false
            addJavascriptInterface(Bridge(), "BlackAndroid")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                    if (url.startsWith("file:///android_asset/")) return false
                    if (url.startsWith("https://")) { this@MainActivity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))); return true }
                    return true
                }
            }
            webChromeClient = WebChromeClient()
            loadUrl("file:///android_asset/black/index.html")
        }
        setContentView(web, ViewGroup.LayoutParams(-1,-1))
    }
}