package com.example.data.remote

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.model.FetchResult
import com.example.data.model.OblenergoRegion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONTokener
import kotlin.coroutines.resume

/**
 * Loads the official Ternopiloblenergo page in an off-screen WebView, for the address the user picked in
 * [com.example.ui.ToeAddressActivity], and reads the schedule the page displays.
 */
class ToeOfficialPageClient(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("toe_official_page", Context.MODE_PRIVATE)

    val savedAddress: String? get() = prefs.getString(KEY_ADDRESS, null)
    private val savedQueue: String? get() = prefs.getString(KEY_QUEUE, null)

    fun isConfiguredFor(queueId: String): Boolean = savedAddress != null && savedQueue == queueId

    fun saveAddress(address: String, queueId: String) {
        prefs.edit().putString(KEY_ADDRESS, address).putString(KEY_QUEUE, queueId).apply()
    }

    suspend fun fetch(region: OblenergoRegion, queueId: String): FetchResult = loadLock.withLock {
        val address = savedAddress
            ?: return@withLock FetchResult.Error("Адресу для сайту обленерго ще не вибрано.")
        withContext(Dispatchers.Main) {
            var webView: WebView? = null
            try {
                val view = createWebView(appContext).also { webView = it }
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
                )
                view.layout(0, 0, 1080, 1920)
                var loadFailed = false
                view.webViewClient = object : OfficialSiteWebViewClient() {
                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError
                    ) {
                        if (request.isForMainFrame) loadFailed = true
                    }
                }
                view.loadUrl(PAGE_URL)

                withTimeoutOrNull(TIMEOUT_MS) {
                    var opened = false
                    var noScheduleReads = 0
                    while (!loadFailed) {
                        delay(POLL_MS)
                        val page = readPage(view) ?: continue
                        if (!opened) {
                            if (page.savedAddressCount == 0) continue
                            val answer = view.evaluate(ToeOfficialPage.openSavedAddressScript(address))
                            if (answer != "ok") {
                                return@withTimeoutOrNull FetchResult.Error(
                                    "Сайт обленерго забув вашу адресу. Виберіть її ще раз."
                                )
                            }
                            opened = true
                            continue
                        }
                        // The text may flash before the table is drawn, so believe it only when it stays.
                        noScheduleReads = if (page.confirmsNoSchedule(address)) noScheduleReads + 1 else 0
                        if (page.hasSchedule || noScheduleReads >= 3) {
                            val schedule = page.toSchedule(region, queueId, address)
                            return@withTimeoutOrNull if (schedule != null) {
                                FetchResult.Success(schedule)
                            } else {
                                FetchResult.Error("Сайт обленерго не показав графік черги $queueId на сьогодні.")
                            }
                        }
                    }
                    FetchResult.Error("Немає з'єднання із сайтом обленерго.")
                } ?: FetchResult.Error("Сайт обленерго не показав графік вчасно.")
            } catch (e: android.util.AndroidRuntimeException) {
                // Thrown when the system WebView is missing or is being updated
                FetchResult.Error("Не вдалося відкрити сайт обленерго: WebView недоступний.")
            } finally {
                webView?.stopLoading()
                webView?.destroy()
            }
        }
    }

    /** Keeps the WebView on the official site only. */
    open class OfficialSiteWebViewClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            request.url.scheme != "https" || request.url.host != PAGE_HOST
    }

    companion object {
        const val PAGE_HOST = "poweron.toe.com.ua"
        const val PAGE_URL = "https://$PAGE_HOST/"
        private const val KEY_ADDRESS = "address"
        private const val KEY_QUEUE = "queue"
        private const val TIMEOUT_MS = 20_000L
        private const val POLL_MS = 500L
        private val loadLock = Mutex()

        /** The site keeps the chosen address in its own local storage, hence DOM storage. */
        @SuppressLint("SetJavaScriptEnabled")
        fun createWebView(context: Context): WebView = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
        }

        suspend fun readPage(view: WebView): ToeOfficialPage? =
            view.evaluate(ToeOfficialPage.READ_SCRIPT)?.let(ToeOfficialPage::parse)

        private suspend fun WebView.evaluate(script: String): String? =
            suspendCancellableCoroutine { cont ->
                evaluateJavascript(script) { raw ->
                    // The result arrives JSON-encoded: a JS string comes back quoted
                    val value = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()
                    if (cont.isActive) cont.resume(value)
                }
            }
    }
}
