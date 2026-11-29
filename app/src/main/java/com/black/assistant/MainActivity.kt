package com.black.assistant

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.PendingIntent
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.ContentValues
import android.provider.MediaStore
import android.util.Base64
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.io.FileInputStream
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject

class MainActivity : Activity() {
    private var pendingWebPermission: PermissionRequest? = null
    private var activeWebView: WebView? = null
    private val audioRequestCode = 4102
    private val notificationRequestCode = 4103
    private val notificationChannelId = "black_alerts"

    private val localHost = "appassets.androidplatform.net"

    private fun notifyMp4Export(message: String, success: Boolean) {
        runOnUiThread {
            val safe = JSONObject.quote(message)
            activeWebView?.evaluateJavascript("window.onBlackMp4Complete && window.onBlackMp4Complete($safe, $success);", null)
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun publishMp4(tempFile: File, displayName: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/BLACK")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Não foi possível criar o arquivo MP4 na galeria.")
            try {
                contentResolver.openOutputStream(uri)?.use { output ->
                    FileInputStream(tempFile).use { input -> input.copyTo(output) }
                } ?: throw IllegalStateException("Não foi possível gravar o MP4.")
                val done = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                contentResolver.update(uri, done, null, null)
                return "MP4 salvo em Filmes/BLACK: $displayName"
            } catch (error: Exception) {
                contentResolver.delete(uri, null, null)
                throw error
            }
        }
        throw IllegalStateException("A exportação para a galeria requer Android 10 ou superior.")
    }

    inner class Bridge {
        @JavascriptInterface
        fun convertWebmToMp4(dataUrl: String, requestedName: String): String {
            if (dataUrl.length > 140_000_000) return "Vídeo muito grande para conversão (limite aproximado de 100 MB)."
            val encoded = dataUrl.substringAfter("base64,", "")
            if (encoded.isBlank() || !dataUrl.startsWith("data:video/")) return "Arquivo WebM inválido."
            val safeName = requestedName.replace(Regex("[^A-Za-z0-9_-]"), "_").take(50).ifBlank { "black-shop-video" } + ".mp4"
            Thread {
                var inputFile: File? = null
                var outputFile: File? = null
                try {
                    val bytes = Base64.decode(encoded, Base64.DEFAULT)
                    val sourceFile = File(cacheDir, "black-input-" + System.currentTimeMillis() + ".webm")
                    val targetFile = File(cacheDir, "black-output-" + System.currentTimeMillis() + ".mp4")
                    inputFile = sourceFile
                    outputFile = targetFile
                    sourceFile.writeBytes(bytes)
                    runOnUiThread {
                        try {
                            val listener = object : Transformer.Listener {
                                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                    Thread {
                                        try {
                                            val message = publishMp4(targetFile, safeName)
                                            targetFile.delete()
                                            sourceFile.delete()
                                            notifyMp4Export(message, true)
                                        } catch (error: Exception) {
                                            notifyMp4Export("Falha ao salvar MP4: " + (error.message ?: "erro"), false)
                                        }
                                    }.start()
                                }

                                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                    sourceFile.delete()
                                    targetFile.delete()
                                    notifyMp4Export("Falha na conversão MP4: " + (exportException.message ?: "codec não suportado neste aparelho"), false)
                                }
                            }
                            Transformer.Builder(this@MainActivity)
                                .setVideoMimeType(MimeTypes.VIDEO_H264)
                                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                                .addListener(listener)
                                .build()
                                .start(MediaItem.fromUri(Uri.fromFile(sourceFile)), targetFile.absolutePath)
                        } catch (error: Exception) {
                            sourceFile.delete()
                            targetFile.delete()
                            notifyMp4Export("Não foi possível iniciar a conversão: " + (error.message ?: "erro"), false)
                        }
                    }
                } catch (error: Exception) {
                    inputFile?.delete()
                    outputFile?.delete()
                    notifyMp4Export("Erro ao preparar o vídeo: " + (error.message ?: "erro"), false)
                }
            }.start()
            return "Conversão MP4 iniciada. Você receberá um aviso quando o arquivo estiver salvo em Filmes/BLACK."
        }

        @JavascriptInterface
        fun openTermux() {
            runOnUiThread {
                val intent = packageManager.getLaunchIntentForPackage("com.termux")
                if (intent != null) {
                    startActivity(intent)
                } else {
                    Toast.makeText(
                        this@MainActivity,
                        "Termux não instalado. Abrindo site oficial.",
                        Toast.LENGTH_LONG
                    ).show()
                    openHttps("https://termux.dev/")
                }
            }
        }

        @JavascriptInterface
        fun openExternal(url: String) {
            runOnUiThread {
                val uri = Uri.parse(url)
                if (uri.scheme == "https" && !uri.host.isNullOrBlank()) {
                    openHttpsUri(uri)
                }
            }
        }

        @JavascriptInterface
        fun runTermuxDiagnostic(task: String): String {
            val commands = mapOf(
                "system" to Pair("/data/data/com.termux/files/usr/bin/uname", arrayOf("-a")),
                "python" to Pair("/data/data/com.termux/files/usr/bin/python", arrayOf("--version")),
                "disk" to Pair("/data/data/com.termux/files/usr/bin/df", arrayOf("-h", "/data/data/com.termux/files/home")),
                "uptime" to Pair("/data/data/com.termux/files/usr/bin/uptime", emptyArray())
            )
            val command = commands[task] ?: return "Tarefa não permitida."
            if (checkSelfPermission("com.termux.permission.RUN_COMMAND") != PackageManager.PERMISSION_GRANTED) {
                return "Permissão RUN_COMMAND ainda não concedida. Abra as permissões do BLACK nas configurações Android."
            }
            val launch = packageManager.getLaunchIntentForPackage("com.termux")
                ?: return "Termux não está instalado."
            getSharedPreferences("black_termux_results", MODE_PRIVATE).edit().clear().putBoolean("ready", false).putString("task", task).apply()
            val requestId = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
            val resultIntent = Intent(this@MainActivity, TermuxResultService::class.java)
            val pending = PendingIntent.getService(
                this@MainActivity,
                requestId,
                resultIntent,
                PendingIntent.FLAG_ONE_SHOT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            )
            return try {
                val intent = Intent("com.termux.RUN_COMMAND").apply {
                    setClassName("com.termux", "com.termux.app.RunCommandService")
                    putExtra("com.termux.RUN_COMMAND_PATH", command.first)
                    putExtra("com.termux.RUN_COMMAND_ARGUMENTS", command.second)
                    putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home")
                    putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
                    putExtra("com.termux.RUN_COMMAND_COMMAND_LABEL", "BLACK • diagnóstico local")
                    putExtra("com.termux.RUN_COMMAND_COMMAND_DESCRIPTION", "Comando de diagnóstico selecionado no BLACK.")
                    putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", pending)
                }
                startService(intent)
                "Comando enviado ao Termux. O resultado aparecerá aqui quando terminar."
            } catch (_: Exception) {
                "Não foi possível iniciar o Termux. Confira a versão, a permissão RUN_COMMAND e allow-external-apps."
            }
        }

        @JavascriptInterface
        fun getTermuxResult(): String {
            val prefs = getSharedPreferences("black_termux_results", MODE_PRIVATE)
            return JSONObject().apply {
                put("ready", prefs.getBoolean("ready", false))
                put("task", prefs.getString("task", ""))
                put("stdout", prefs.getString("stdout", ""))
                put("stderr", prefs.getString("stderr", ""))
                put("exitCode", prefs.getInt("exitCode", -1))
                put("error", prefs.getString("error", ""))
            }.toString()
        }

        @JavascriptInterface
        fun clearTermuxResult() {
            getSharedPreferences("black_termux_results", MODE_PRIVATE).edit().clear().apply()
        }

        @JavascriptInterface
        fun requestNotifications() {
            runOnUiThread {
                if (
                    Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    requestPermissions(
                        arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                        notificationRequestCode
                    )
                } else {
                    Toast.makeText(
                        this@MainActivity,
                        "Notificações do BLACK já estão autorizadas.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        @JavascriptInterface
        fun showNotification(title: String, message: String) {
            runOnUiThread {
                if (
                    Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    Toast.makeText(
                        this@MainActivity,
                        "Autorize as notificações primeiro.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@runOnUiThread
                }

                val manager =
                    getSystemService(NOTIFICATION_SERVICE) as NotificationManager

                val notification =
                    Notification.Builder(this@MainActivity, notificationChannelId)
                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setContentTitle(title.take(60))
                        .setContentText(message.take(180))
                        .setStyle(
                            Notification.BigTextStyle().bigText(message.take(500))
                        )
                        .setAutoCancel(true)
                        .build()

                manager.notify(
                    (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
                    notification
                )
            }
        }

        @JavascriptInterface
        fun getDeviceInfo(): String {
            val result = JSONObject()

            try {
                result.put("manufacturer", Build.MANUFACTURER ?: "Desconhecido")
                result.put("model", Build.MODEL ?: "Desconhecido")
                result.put("android", Build.VERSION.RELEASE ?: "Desconhecido")
                result.put("sdk", Build.VERSION.SDK_INT)

                val battery =
                    getSystemService(BATTERY_SERVICE) as BatteryManager
                val level =
                    battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

                result.put(
                    "batteryPercent",
                    if (level in 0..100) level else JSONObject.NULL
                )

                val stat = StatFs(Environment.getDataDirectory().path)
                val total = stat.totalBytes
                val available = stat.availableBytes

                result.put("storageTotalBytes", total)
                result.put("storageFreeBytes", available)
                result.put(
                    "storageUsedBytes",
                    (total - available).coerceAtLeast(0L)
                )
            } catch (_: Exception) {
                result.put(
                    "error",
                    "Algumas informações do aparelho não estão disponíveis."
                )
            }

            return result.toString()
        }
    }

    private fun openHttps(url: String) {
        openHttpsUri(Uri.parse(url))
    }

    private fun openHttpsUri(uri: Uri) {
        if (uri.scheme != "https" || uri.host.isNullOrBlank()) return

        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: Exception) {
            Toast.makeText(
                this,
                "Não foi possível abrir o endereço.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun isTrustedLocalOrigin(uri: Uri): Boolean {
        return uri.scheme == "https" &&
            uri.host == localHost
    }

    private fun isTrustedLocalPage(uri: Uri): Boolean {
        return isTrustedLocalOrigin(uri) &&
            uri.path?.startsWith("/assets/black/") == true
    }

    @Suppress("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(8, 8, 8)
        window.navigationBarColor = Color.rgb(8, 8, 8)

        val channel = NotificationChannel(
            notificationChannelId,
            "BLACK Alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        channel.description =
            "Avisos locais solicitados pelo usuário no BLACK"

        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
            .createNotificationChannel(channel)

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler(
                "/assets/",
                WebViewAssetLoader.AssetsPathHandler(this)
            )
            .build()

        val web = WebView(this).apply {
            setBackgroundColor(Color.rgb(8, 8, 8))

            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.allowFileAccessFromFileURLs = false
            settings.allowUniversalAccessFromFileURLs = false
            settings.safeBrowsingEnabled = true
            settings.mixedContentMode =
                WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)

            addJavascriptInterface(Bridge(), "BlackAndroid")

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    return assetLoader.shouldInterceptRequest(request.url)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    val uri = request.url

                    if (isTrustedLocalPage(uri)) return false

                    if (uri.host == localHost) return true

                    if (uri.scheme == "https" && !uri.host.isNullOrBlank()) {
                        openHttpsUri(uri)
                    }

                    return true
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) {
                    runOnUiThread {
                        if (!isTrustedLocalOrigin(request.origin)) {
                            request.deny()
                            return@runOnUiThread
                        }

                        val audioResources = request.resources.filter {
                            it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                        }.toTypedArray()

                        if (audioResources.isEmpty()) {
                            request.deny()
                        } else if (
                            checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            request.grant(audioResources)
                        } else if (pendingWebPermission == null) {
                            pendingWebPermission = request
                            requestPermissions(
                                arrayOf(Manifest.permission.RECORD_AUDIO),
                                audioRequestCode
                            )
                        } else {
                            request.deny()
                        }
                    }
                }
            }

            loadUrl(
                "https://$localHost/assets/black/index.html"
            )
        }

        activeWebView = web
        setContentView(web, ViewGroup.LayoutParams(-1, -1))
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == audioRequestCode) {
            val request = pendingWebPermission
            pendingWebPermission = null

            if (request != null) {
                if (
                    grantResults.isNotEmpty() &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED &&
                    isTrustedLocalOrigin(request.origin)
                ) {
                    request.grant(
                        arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                    )
                } else {
                    request.deny()
                }
            }
        }

        if (requestCode == notificationRequestCode) {
            val granted =
                grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED

            Toast.makeText(
                this,
                if (granted) {
                    "Notificações do BLACK autorizadas."
                } else {
                    "Permissão de notificações não concedida."
                },
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onDestroy() {
        pendingWebPermission?.deny()
        pendingWebPermission = null
        activeWebView = null
        super.onDestroy()
    }
}
