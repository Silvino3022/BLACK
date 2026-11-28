package com.black.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.graphics.Color
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.ViewGroup
import android.widget.Toast
import org.json.JSONObject

class MainActivity : Activity() {
    private var pendingWebPermission: PermissionRequest? = null
    private val audioRequestCode = 4102

    inner class Bridge {
        @JavascriptInterface fun openTermux() { runOnUiThread {
            val intent = packageManager.getLaunchIntentForPackage("com.termux")
            if (intent != null) startActivity(intent)
            else {
                Toast.makeText(this@MainActivity, "Termux não instalado. Abrindo site oficial.", Toast.LENGTH_LONG).show()
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://termux.dev/")))
            }
        } }
        @JavascriptInterface fun openExternal(url: String) { runOnUiThread {
            if (url.startsWith("https://")) startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } }
        @JavascriptInterface fun getDeviceInfo(): String {
            val result = JSONObject()
            try {
                result.put("manufacturer", Build.MANUFACTURER ?: "Desconhecido")
                result.put("model", Build.MODEL ?: "Desconhecido")
                result.put("android", Build.VERSION.RELEASE ?: "Desconhecido")
                result.put("sdk", Build.VERSION.SDK_INT)
                val battery = getSystemService(BATTERY_SERVICE) as BatteryManager
                val level = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                result.put("batteryPercent", if (level in 0..100) level else JSONObject.NULL)
                val stat = StatFs(Environment.getDataDirectory().path)
                val total = stat.totalBytes
                val available = stat.availableBytes
                result.put("storageTotalBytes", total)
                result.put("storageFreeBytes", available)
                result.put("storageUsedBytes", (total - available).coerceAtLeast(0L))
            } catch (_: Exception) {
                result.put("error", "Algumas informações do aparelho não estão disponíveis.")
            }
            return result.toString()
        }
    }

    @Suppress("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 8, 8)
        window.navigationBarColor = Color.rgb(8, 8, 8)
        val web = WebView(this).apply {
            setBackgroundColor(Color.rgb(8, 8, 8))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = false
            addJavascriptInterface(Bridge(), "BlackAndroid")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                    if (url.startsWith("file:///android_asset/black/")) return false
                    if (url.startsWith("https://")) {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        return true
                    }
                    return true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) {
                    runOnUiThread {
                        val audioResources = request.resources.filter { it == PermissionRequest.RESOURCE_AUDIO_CAPTURE }.toTypedArray()
                        if (audioResources.isEmpty()) request.deny()
                        else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) request.grant(audioResources)
                        else if (pendingWebPermission == null) {
                            pendingWebPermission = request
                            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), audioRequestCode)
                        } else request.deny()
                    }
                }
            }
            loadUrl("file:///android_asset/black/index.html")
        }
        setContentView(web, ViewGroup.LayoutParams(-1, -1))
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == audioRequestCode) {
            val request = pendingWebPermission
            pendingWebPermission = null
            if (request != null) {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED)
                    request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                else request.deny()
            }
        }
    }

    override fun onDestroy() {
        pendingWebPermission?.deny()
        pendingWebPermission = null
        super.onDestroy()
    }
}
