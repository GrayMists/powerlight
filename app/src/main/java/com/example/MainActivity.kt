package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.SvitloApp
import com.example.ui.theme.SvitloTheme
import com.example.widget.SvitloAppWidgetProvider

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var requestedTab by mutableStateOf(AppTab.SCHEDULE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestedTab = parseTabFromIntent(intent)

        setContent {
            SvitloTheme {
                SvitloApp(
                    viewModel = viewModel,
                    initialTab = requestedTab
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshScheduleIfStale()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedTab = parseTabFromIntent(intent)
        viewModel.refreshScheduleIfStale()
    }

    private fun parseTabFromIntent(intent: Intent?): AppTab {
        return when (intent?.getStringExtra(SvitloAppWidgetProvider.EXTRA_INITIAL_TAB)) {
            SvitloAppWidgetProvider.TAB_HISTORY -> AppTab.HISTORY
            else -> AppTab.SCHEDULE
        }
    }
}
