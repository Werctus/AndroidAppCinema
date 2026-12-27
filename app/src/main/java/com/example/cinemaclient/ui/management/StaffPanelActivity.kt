package com.example.cinemaclient.ui.management

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.example.cinema.shared.ui.CinemaTheme
import com.example.cinemaclient.data.api.CinemaApi
import com.example.cinemaclient.util.Constants
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONException
import org.json.JSONObject
import retrofit2.HttpException
import java.io.ByteArrayInputStream
import java.io.IOException
import javax.inject.Inject

@AndroidEntryPoint
class StaffPanelActivity : ComponentActivity() {
    @Inject lateinit var api: CinemaApi
    @Inject lateinit var authenticatedClient: OkHttpClient

    private val routes = StaffPanelRoutes(Constants.BASE_URL.toHttpUrl())
    private val panelClient by lazy {
        authenticatedClient.newBuilder().followRedirects(false).followSslRedirects(false).build()
    }
    private var hasAccess by mutableStateOf(false)
    private var error by mutableStateOf<String?>(null)
    private var port: WebMessagePort? = null
    private var pendingReport: ReportRequest? = null

    private data class ReportRequest(val id: Int, val url: HttpUrl, val port: WebMessagePort)

    private val saveReport = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        pendingReport?.let { report ->
            pendingReport = null
            val destination = result.data?.data
            if (result.resultCode == RESULT_OK && destination != null) {
                saveReport(report, destination)
            } else {
                reply(report.port, report.id, 204)
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CinemaTheme {
                Scaffold(topBar = {
                    TopAppBar(
                        title = { Text("Панель управления") },
                        navigationIcon = {
                            IconButton(onClick = { finish() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                            }
                        }
                    )
                }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        val message = error
                        when {
                            message != null -> Column(
                                modifier = Modifier.padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(message, textAlign = TextAlign.Center)
                                Button(onClick = ::checkAccess) { Text("Повторить") }
                            }
                            hasAccess -> AndroidView(
                                factory = { createPanelView() },
                                modifier = Modifier.fillMaxSize(),
                                onRelease = { view ->
                                    closePort()
                                    view.stopLoading()
                                    view.destroy()
                                }
                            )
                            else -> CircularProgressIndicator()
                        }
                    }
                }
            }
        }
        checkAccess()
    }

    private fun checkAccess() {
        error = null
        hasAccess = false
        lifecycleScope.launch {
            try {
                if (canManageCinema(api.getMe().role)) {
                    hasAccess = true
                } else {
                    error = "Панель доступна администратору и менеджеру."
                }
            } catch (e: HttpException) {
                error = if (e.code() == 401) "Сессия истекла. Войдите заново через приложение."
                else "Не удалось проверить права доступа."
            } catch (_: IOException) {
                error = "Сервер недоступен. Проверьте подключение."
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createPanelView(): WebView = WebView(this).apply {
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        webChromeClient = WebChromeClient()
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                !request.isForMainFrame || !routes.isPanelPage(request.url.toString())

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (routes.isServerUrl(request.url.toString())) return null
                return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                closePort()
                if (!routes.isPanelPage(url)) view.stopLoading()
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (error == null && routes.isPanelPage(url) && routes.isPanelPage(view.url) && port == null) {
                    val channel = view.createWebMessageChannel()
                    port = channel[0]
                    channel[0].setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
                        override fun onMessage(source: WebMessagePort, message: WebMessage) {
                            if (source == port && routes.isPanelPage(view.url)) handleMessage(source, message.data)
                        }
                    })
                    view.postWebMessage(
                        WebMessage("cinema-staff-panel", arrayOf(channel[1])),
                        Uri.parse(routes.origin.toString())
                    )
                }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, failure: WebResourceError) {
                if (request.isForMainFrame) error = "Не удалось открыть панель управления."
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (request.isForMainFrame) error = "Не удалось открыть панель управления."
            }
        }
        loadUrl(routes.page.toString())
    }

    private fun closePort() {
        port?.close()
        port = null
    }

    private fun handleMessage(source: WebMessagePort, data: String?) {
        val message = try {
            JSONObject(data ?: return)
        } catch (_: JSONException) {
            return
        }
        val id = message.optInt("id", -1)
        if (id < 1) return
        val path = message.optString("path")
        when (message.optString("kind")) {
            "api" -> {
                val method = message.optString("method")
                val endpoint = routes.apiUrl(path, method)
                if (endpoint == null) reply(source, id, 403, "Запрос недоступен в панели.")
                else sendApiRequest(source, id, endpoint, method, message.optString("body"))
            }
            "report" -> {
                val endpoint = routes.reportUrl(path)
                if (endpoint == null) reply(source, id, 403, "Этот отчёт недоступен.")
                else chooseReportDestination(ReportRequest(id, endpoint, source))
            }
        }
    }

    private fun sendApiRequest(source: WebMessagePort, id: Int, endpoint: HttpUrl, method: String, payload: String) {
        val body = when {
            payload.isNotEmpty() && method != "GET" -> payload.toRequestBody("application/json".toMediaType())
            method == "POST" || method == "PUT" -> "".toRequestBody()
            else -> null
        }
        val request = Request.Builder().url(endpoint).method(method, body).build()
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    panelClient.newCall(request).execute().use { response ->
                        Triple(response.code, response.body?.string().orEmpty(), response.header("Content-Type"))
                    }
                }
                reply(source, id, result.first, result.second, result.third)
            } catch (_: IOException) {
                reply(source, id, 503, "Не удалось связаться с сервером.")
            }
        }
    }

    private fun chooseReportDestination(report: ReportRequest) {
        if (pendingReport != null) {
            reply(report.port, report.id, 409, "Сначала завершите сохранение другого отчёта.")
            return
        }
        val isExcel = report.url.pathSegments.last() == "excel"
        pendingReport = report
        saveReport.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = if (isExcel) "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" else "application/pdf"
            putExtra(Intent.EXTRA_TITLE, if (isExcel) "Отчёт по продажам.xlsx" else "Отчёт по продажам.pdf")
        })
    }

    private fun saveReport(report: ReportRequest, destination: Uri) {
        lifecycleScope.launch {
            try {
                val status = withContext(Dispatchers.IO) {
                    val request = Request.Builder().url(report.url).get().build()
                    panelClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return@use response.code
                        val data = response.body ?: throw IOException("Empty report")
                        val output = contentResolver.openOutputStream(destination) ?: throw IOException("Cannot open report file")
                        output.use { destinationStream -> data.byteStream().use { it.copyTo(destinationStream) } }
                        200
                    }
                }
                reply(report.port, report.id, status, if (status == 200) "" else "Сервер не сформировал отчёт.")
            } catch (_: IOException) {
                reply(report.port, report.id, 503, "Не удалось сохранить отчёт.")
            }
        }
    }

    private fun reply(source: WebMessagePort, id: Int, status: Int, body: String = "", contentType: String? = null) {
        if (source != port) return
        val result = JSONObject().put("id", id).put("status", status)
            .put("body", body).put("contentType", contentType.orEmpty())
        source.postMessage(WebMessage(result.toString()))
    }
}
