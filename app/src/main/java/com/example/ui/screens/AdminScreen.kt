package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.i18n.AppStrings
import com.example.model.AiBotsCatalog
import com.example.model.AppConfig
import com.example.model.AppLanguage
import com.example.model.DataState
import com.example.model.UsageLog
import com.example.model.UserProfile
import com.example.ui.components.AiErrorBanner
import com.example.ui.components.AtelierCard
import com.example.ui.components.LoadingPulseCard
import com.example.ui.components.StatTile
import com.example.viewmodel.AdminViewModel

@Composable
fun AdminScreen(
    language: AppLanguage,
    strings: AppStrings,
    appConfig: AppConfig,
    adminViewModel: AdminViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val usersState by adminViewModel.usersState.collectAsStateWithLifecycle()
    val logsState by adminViewModel.logsState.collectAsStateWithLifecycle()
    val feedback by adminViewModel.feedback.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var draftConfig by remember(appConfig) { mutableStateOf(appConfig) }

    LaunchedEffect(feedback) {
        feedback?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            adminViewModel.clearFeedback()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close)
                    }
                    Text(strings.adminTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = tab == 0,
                            onClick = { tab = 0 },
                            label = { Text(strings.adminTabUsers) },
                            leadingIcon = { Icon(Icons.Default.People, contentDescription = null) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    item {
                        FilterChip(
                            selected = tab == 1,
                            onClick = { tab = 1 },
                            label = { Text(strings.adminTabModels) },
                            leadingIcon = { Icon(Icons.Default.SmartToy, contentDescription = null) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    item {
                        FilterChip(
                            selected = tab == 2,
                            onClick = { tab = 2 },
                            label = { Text(strings.adminTabAnalytics) },
                            leadingIcon = { Icon(Icons.Default.Analytics, contentDescription = null) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    item {
                        FilterChip(
                            selected = tab == 3,
                            onClick = { tab = 3 },
                            label = { Text(strings.adminTabSettings) },
                            leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        when (tab) {
            0 -> AdminUsersTab(usersState, strings) { uid, tier, limit ->
                adminViewModel.updateUserTier(uid, tier, limit)
            }
            1 -> AdminModelsTab(language, strings, draftConfig, { draftConfig = it }) {
                adminViewModel.saveConfig(draftConfig)
            }
            2 -> AdminAnalyticsTab(usersState, logsState, strings)
            else -> AdminSettingsTab(strings, draftConfig, { draftConfig = it }) {
                adminViewModel.saveConfig(draftConfig)
            }
        }
    }
}

@Composable
private fun AdminUsersTab(
    state: DataState<List<UserProfile>>,
    strings: AppStrings,
    onUpdateTier: (String, String, Long) -> Unit
) {
    when (state) {
        is DataState.Loading -> Column(Modifier.padding(16.dp)) { LoadingPulseCard("...") }
        is DataState.Error -> Column(Modifier.padding(16.dp)) { AiErrorBanner(state.message) }
        is DataState.Success -> {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.data, key = { it.id }) { user ->
                    AtelierCard(modifier = Modifier.fillMaxWidth()) {
                        Text(user.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("UID: ${user.userId.take(12)}… • ${user.totalRequests} reqs • Limit ${user.dailyLimit}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("free" to 25L, "pro" to 500L, "enterprise" to 5000L).forEach { (tier, limit) ->
                                FilterChip(
                                    selected = user.subscriptionTier == tier,
                                    onClick = { onUpdateTier(user.userId, tier, limit) },
                                    label = { Text(tier.uppercase()) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminModelsTab(
    language: AppLanguage,
    strings: AppStrings,
    config: AppConfig,
    onChange: (AppConfig) -> Unit,
    onSave: () -> Unit
) {
    val models = listOf("gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.5-flash-lite")
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            AtelierCard(modifier = Modifier.fillMaxWidth()) {
                Text(strings.defaultModelLabel, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(models) { model ->
                        FilterChip(
                            selected = config.defaultModel == model,
                            onClick = { onChange(config.copy(defaultModel = model)) },
                            label = { Text(model) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(strings.fallbackModelLabel, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(models) { model ->
                        FilterChip(
                            selected = config.fallbackModel == model,
                            onClick = { onChange(config.copy(fallbackModel = model)) },
                            label = { Text(model) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }
        items(AiBotsCatalog.allBots, key = { it.id }) { bot ->
            val enabled = bot.id !in config.disabledBots
            AtelierCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(bot.title(language), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Switch(
                        checked = enabled,
                        onCheckedChange = { on ->
                            val updated = if (on) config.disabledBots - bot.id else (config.disabledBots + bot.id).distinct()
                            onChange(config.copy(disabledBots = updated))
                        }
                    )
                }
            }
        }
        item {
            Button(onClick = onSave, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("admin_save_models_button")) {
                Icon(Icons.Default.Save, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.saveChanges)
            }
        }
    }
}

@Composable
private fun AdminAnalyticsTab(
    usersState: DataState<List<UserProfile>>,
    logsState: DataState<List<UsageLog>>,
    strings: AppStrings
) {
    val usersCount = (usersState as? DataState.Success)?.data?.size ?: 0
    val logs = (logsState as? DataState.Success)?.data.orEmpty()
    val successCount = logs.count { it.status == "success" }
    val successPct = if (logs.isEmpty()) 100 else (successCount * 100) / logs.size

    val byStudio = remember(logs) {
        val studios = listOf("chat", "image", "video", "audio", "builder", "files")
        studios.map { st -> st to logs.count { it.studioType == st } }
    }
    val maxVal = (byStudio.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(strings.totalUsers, "$usersCount", Icons.Default.People, MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                StatTile(strings.totalLogs, "${logs.size}", Icons.Default.Analytics, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            }
        }
        item {
            StatTile(strings.successRate, "$successPct%", Icons.Default.Analytics, MaterialTheme.colorScheme.tertiary, Modifier.fillMaxWidth())
        }
        item {
            AtelierCard(modifier = Modifier.fillMaxWidth()) {
                Text(strings.adminTabAnalytics, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(14.dp))
                val barColor = MaterialTheme.colorScheme.primary
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                Canvas(modifier = Modifier.fillMaxWidth().height(160.dp)) {
                    val slotW = size.width / byStudio.size.toFloat()
                    val barW = slotW * 0.52f
                    byStudio.forEachIndexed { idx, (_, count) ->
                        val left = idx * slotW + (slotW - barW) / 2f
                        drawRoundRect(
                            color = trackColor,
                            topLeft = Offset(left, 0f),
                            size = Size(barW, size.height),
                            cornerRadius = CornerRadius(12f, 12f)
                        )
                        val h = (count.toFloat() / maxVal.toFloat()) * size.height
                        if (h > 0f) {
                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(left, size.height - h),
                                size = Size(barW, h),
                                cornerRadius = CornerRadius(12f, 12f)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    byStudio.forEach { (studio, count) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$count", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(studio.take(5).uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminSettingsTab(
    strings: AppStrings,
    config: AppConfig,
    onChange: (AppConfig) -> Unit,
    onSave: () -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            AtelierCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(strings.bannerEnabled, style = MaterialTheme.typography.titleMedium)
                    Switch(checked = config.bannerEnabled, onCheckedChange = { onChange(config.copy(bannerEnabled = it)) })
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(strings.maintenanceMode, style = MaterialTheme.typography.titleMedium)
                    Switch(checked = config.maintenanceMode, onCheckedChange = { onChange(config.copy(maintenanceMode = it)) })
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = config.announcementAr,
                    onValueChange = { onChange(config.copy(announcementAr = it)) },
                    label = { Text("Announcement (AR)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = config.announcementFr,
                    onValueChange = { onChange(config.copy(announcementFr = it)) },
                    label = { Text("Announcement (FR)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = config.announcementEn,
                    onValueChange = { onChange(config.copy(announcementEn = it)) },
                    label = { Text("Announcement (EN)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onSave,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("admin_save_settings_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.saveChanges)
                }
            }
        }
    }
}
