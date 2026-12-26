package com.example.ui

import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.webkit.WebView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import com.example.SvitloApplication
import com.example.data.remote.ToeOfficialPage
import com.example.data.remote.ToeOfficialPageClient
import com.example.widget.SvitloAppWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Shows the official Ternopiloblenergo page so the user can pick their address there once. */
class ToeAddressActivity : ComponentActivity() {

    private lateinit var webView: WebView
    private lateinit var saveButton: Button
    private var currentPage: ToeOfficialPage? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val padding = (16 * resources.displayMetrics.density).toInt()
        val hint = TextView(this).apply {
            setText(R.string.toe_address_hint)
            setPadding(padding, padding, padding, padding)
        }
        webView = ToeOfficialPageClient.createWebView(this).apply {
            webViewClient = ToeOfficialPageClient.OfficialSiteWebViewClient()
        }
        saveButton = Button(this).apply {
            setText(R.string.toe_address_waiting)
            isEnabled = false
            setOnClickListener { save() }
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(hint, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(webView, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(saveButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(root)
        webView.loadUrl(ToeOfficialPageClient.PAGE_URL)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    showPage(ToeOfficialPageClient.readPage(webView))
                    delay(700)
                }
            }
        }
    }

    private fun showPage(page: ToeOfficialPage?) {
        val repository = (application as SvitloApplication).repository
        val found = page?.takeIf { it.canBeSaved }
        val ready = found?.takeIf { repository.toeAddresses.value.canSave(it.address) }
        currentPage = ready
        saveButton.isEnabled = ready != null
        saveButton.text = if (ready != null) {
            ready.queueId?.let { getString(R.string.toe_address_save, it) }
                ?: getString(R.string.toe_address_save_no_queue)
        } else {
            getString(if (found != null) R.string.toe_address_full else R.string.toe_address_waiting)
        }
    }

    private fun save() {
        val page = currentPage ?: return
        saveButton.isEnabled = false
        lifecycleScope.launch {
            val repository = (application as SvitloApplication).repository
            val entry = ToeOfficialPageClient.readSiteEntry(webView, page.address)
            repository.saveToeAddress(page, entry)
            SvitloAppWidgetProvider.updateAllWidgets(applicationContext)
            finish()
        }
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
