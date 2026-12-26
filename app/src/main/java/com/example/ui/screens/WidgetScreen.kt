package com.example.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ShortText
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.WidgetThemeMode
import com.example.ui.MainUiState
import com.example.ui.components.ClockWidgetPreviewCard
import com.example.ui.components.CompactSquareWidgetPreviewCard
import com.example.ui.components.HomeWidgetPreviewCard
import com.example.ui.components.MiniBadgeWidgetPreviewCard
import com.example.ui.components.StripWidgetPreviewCard
import com.example.widget.SvitloAppWidgetProvider
import com.example.widget.SvitloClockAppWidgetProvider
import com.example.widget.SvitloCompactSquareWidgetProvider
import com.example.widget.SvitloMiniBadgeWidgetProvider
import com.example.widget.SvitloStripWidgetProvider

private data class WidgetVariantSpec(
    val id: Int,
    val tag: String,
    val chipLabelRes: Int,
    val pinButtonRes: Int,
    val previewCaption: String,
    val sizeBadge: String,
    val icon: ImageVector,
    val providerClass: Class<*>
)

private val WIDGET_VARIANTS = listOf(
    WidgetVariantSpec(
        id = 0,
        tag = "bar",
        chipLabelRes = R.string.widget_preview_bar,
        pinButtonRes = R.string.widget_btn_pin,
        previewCaption = "Повна шкала 4×2 з точним часом переходів, підсумком годин та історією",
        sizeBadge = "4×2",
        icon = Icons.AutoMirrored.Rounded.AddToHomeScreen,
        providerClass = SvitloAppWidgetProvider::class.java
    ),
    WidgetVariantSpec(
        id = 1,
        tag = "clock",
        chipLabelRes = R.string.widget_preview_clock,
        pinButtonRes = R.string.widget_btn_pin_clock,
        previewCaption = "Класичний годинник 3×3 (можна зменшити до 2×2): кільця 00–12 та 12–24",
        sizeBadge = "3×3",
        icon = Icons.Rounded.Schedule,
        providerClass = SvitloClockAppWidgetProvider::class.java
    ),
    WidgetVariantSpec(
        id = 2,
        tag = "square",
        chipLabelRes = R.string.widget_preview_square,
        pinButtonRes = R.string.widget_btn_pin_square,
        previewCaption = "Компактна квадратна плитка 2×2: стан, час зміни, міні-шкала та години",
        sizeBadge = "2×2",
        icon = Icons.Rounded.CropSquare,
        providerClass = SvitloCompactSquareWidgetProvider::class.java
    ),
    WidgetVariantSpec(
        id = 3,
        tag = "strip",
        chipLabelRes = R.string.widget_preview_strip,
        pinButtonRes = R.string.widget_btn_pin_strip,
        previewCaption = "Вузька смужка 3×1 (займає лише 1 рядок іконок, розтягується 2×1..4×1)",
        sizeBadge = "3×1",
        icon = Icons.Rounded.ViewStream,
        providerClass = SvitloStripWidgetProvider::class.java
    ),
    WidgetVariantSpec(
        id = 4,
        tag = "badge",
        chipLabelRes = R.string.widget_preview_badge,
        pinButtonRes = R.string.widget_btn_pin_badge,
        previewCaption = "Ультракомпактний бейдж 2×1 (як дві іконки): стан, час переходу та тонка шкала",
        sizeBadge = "2×1",
        icon = Icons.Rounded.ShortText,
        providerClass = SvitloMiniBadgeWidgetProvider::class.java
    )
)

@Composable
fun WidgetScreen(
    uiState: MainUiState,
    onOpenRegionPicker: () -> Unit,
    onRefresh: () -> Unit,
    onSelectWidgetTheme: (WidgetThemeMode) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var previewType by rememberSaveable { mutableIntStateOf(0) }
    val selectedSpec = WIDGET_VARIANTS.firstOrNull { it.id == previewType } ?: WIDGET_VARIANTS.first()

    val systemDark = isSystemInDarkTheme()
    val isDarkPreview = when (uiState.settings.widgetThemeMode) {
        WidgetThemeMode.DARK -> true
        WidgetThemeMode.LIGHT -> false
        WidgetThemeMode.SYSTEM -> systemDark
    }

    fun requestPin(providerClass: Class<*>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val provider = ComponentName(context, providerClass)
            if (appWidgetManager.isRequestPinAppWidgetSupported) {
                appWidgetManager.requestPinAppWidget(provider, null, null)
                onShowMessage(context.getString(R.string.widget_pin_requested))
            } else {
                onShowMessage(context.getString(R.string.widget_pin_unsupported))
            }
        } else {
            onShowMessage(context.getString(R.string.widget_pin_unsupported))
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.widget_title_screen),
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = stringResource(R.string.widget_subtitle_screen),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 5-format scrollable size & style selector
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WIDGET_VARIANTS.forEach { spec ->
                    FilterChip(
                        selected = previewType == spec.id,
                        onClick = { previewType = spec.id },
                        leadingIcon = {
                            Icon(
                                imageVector = spec.icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = stringResource(spec.chipLabelRes),
                                fontWeight = if (previewType == spec.id) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("widget_format_${spec.tag}")
                    )
                }
            }
        }

        // Live Interactive WYSIWYG Widget Preview
        item {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedSpec.previewCaption,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = selectedSpec.sizeBadge,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    when (previewType) {
                        0 -> HomeWidgetPreviewCard(
                            region = uiState.region,
                            settings = uiState.settings,
                            schedule = uiState.schedule,
                            liveState = uiState.liveState,
                            recentHistory = uiState.history,
                            isDarkPreview = isDarkPreview,
                            expanded = true,
                            onRegionClick = onOpenRegionPicker,
                            onRefreshClick = onRefresh
                        )
                        1 -> ClockWidgetPreviewCard(
                            region = uiState.region,
                            settings = uiState.settings,
                            schedule = uiState.schedule,
                            liveState = uiState.liveState,
                            recentHistory = uiState.history,
                            isDarkPreview = isDarkPreview,
                            onRegionClick = onOpenRegionPicker,
                            onRefreshClick = onRefresh
                        )
                        2 -> CompactSquareWidgetPreviewCard(
                            region = uiState.region,
                            settings = uiState.settings,
                            schedule = uiState.schedule,
                            liveState = uiState.liveState,
                            isDarkPreview = isDarkPreview,
                            onRegionClick = onOpenRegionPicker,
                            onRefreshClick = onRefresh
                        )
                        3 -> StripWidgetPreviewCard(
                            region = uiState.region,
                            settings = uiState.settings,
                            schedule = uiState.schedule,
                            liveState = uiState.liveState,
                            isDarkPreview = isDarkPreview,
                            onRegionClick = onOpenRegionPicker,
                            onRefreshClick = onRefresh
                        )
                        else -> MiniBadgeWidgetPreviewCard(
                            region = uiState.region,
                            settings = uiState.settings,
                            schedule = uiState.schedule,
                            liveState = uiState.liveState,
                            isDarkPreview = isDarkPreview,
                            onRegionClick = onOpenRegionPicker
                        )
                    }
                }
            }
        }

        // Primary Pin Selected Widget + Change City/Region buttons
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { requestPin(selectedSpec.providerClass) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("pin_widget_primary_button")
                ) {
                    Icon(
                        imageVector = selectedSpec.icon,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(selectedSpec.pinButtonRes),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                OutlinedButton(
                    onClick = onOpenRegionPicker,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("widget_change_region_button")
                ) {
                    Icon(Icons.Rounded.LocationCity, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.widget_btn_change_region))
                }
            }
        }

        // Widget Theme selector
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.widget_theme_label),
                        style = MaterialTheme.typography.titleMedium
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val modes = listOf(
                            WidgetThemeMode.SYSTEM to R.string.widget_theme_system,
                            WidgetThemeMode.DARK to R.string.widget_theme_dark,
                            WidgetThemeMode.LIGHT to R.string.widget_theme_light
                        )
                        modes.forEachIndexed { idx, (mode, labelRes) ->
                            SegmentedButton(
                                selected = uiState.settings.widgetThemeMode == mode,
                                onClick = { onSelectWidgetTheme(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                                modifier = Modifier.testTag("widget_theme_${mode.name.lowercase()}")
                            ) {
                                Text(stringResource(labelRes))
                            }
                        }
                    }
                }
            }
        }

        // Widget capabilities guide card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Widgets,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Доступні формати віджетів",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Text(
                        text = "• Шкала 4×2 — повна 24-годинна шкала з точним часом переходів (напр. 11:30), підсумком годин та історією.\n" +
                            "• Годинник 3×3 (зменшується до 2×2) — класичний циферблат із двома кільцями 00–12 та 12–24.\n" +
                            "• Плитка 2×2 — компактний квадрат зі статусом, часом наступної зміни та міні-шкалою.\n" +
                            "• Смужка 3×1 — тонкий 1-рядковий віджет (можна змінити ширину від 2×1 до 4×1).\n" +
                            "• Міні 2×1 — найменший бейдж розміром у дві іконки для щільних робочих столів.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
