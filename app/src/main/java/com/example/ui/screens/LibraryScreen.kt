package com.example.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.FileExportHelper
import com.example.i18n.AppStrings
import com.example.model.AiBotsCatalog
import com.example.model.AppLanguage
import com.example.model.Conversation
import com.example.model.DataState
import com.example.model.ProjectItem
import com.example.ui.components.AiErrorBanner
import com.example.ui.components.AtelierCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LoadingPulseCard
import com.example.ui.components.botIconFor
import com.example.ui.components.copyTextToClipboard

@Composable
fun LibraryScreen(
    language: AppLanguage,
    strings: AppStrings,
    conversationsState: DataState<List<Conversation>>,
    projectsState: DataState<List<ProjectItem>>,
    onOpenConversation: (Conversation) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onDeleteProject: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var inspectedProject by remember { mutableStateOf<ProjectItem?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(strings.searchPlaceholder) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text(strings.tabProjects) },
                    leadingIcon = { Icon(Icons.Default.FolderCopy, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("library_tab_projects")
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { Text(strings.tabConversations) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("library_tab_conversations")
                )
            }
        }

        if (selectedTab == 0) {
            when (projectsState) {
                is DataState.Loading -> BoxLoading()
                is DataState.Error -> Box(modifier = Modifier.padding(16.dp)) { AiErrorBanner(projectsState.message) }
                is DataState.Success -> {
                    val filtered = remember(projectsState.data, query) {
                        if (query.isBlank()) projectsState.data
                        else projectsState.data.filter {
                            it.title.contains(query, ignoreCase = true) ||
                                it.prompt.contains(query, ignoreCase = true) ||
                                it.studioType.contains(query, ignoreCase = true)
                        }
                    }
                    if (filtered.isEmpty()) {
                        EmptyStateView(Icons.Default.FolderCopy, strings.emptyLibrary, strings.emptyProjects)
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filtered, key = { it.id }) { proj ->
                                AtelierCard(
                                    modifier = Modifier.fillMaxWidth().testTag("project_item_${proj.id}"),
                                    onClick = { inspectedProject = proj }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = proj.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "${proj.studioType.uppercase()} • .${proj.outputFormat} • ${proj.modelName}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = proj.outputText,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = {
                                            FileExportHelper.shareTextFile(
                                                context,
                                                proj.outputText,
                                                "ai_master_${proj.toolId}.${proj.outputFormat}",
                                                "text/plain"
                                            )
                                        }) {
                                            Icon(Icons.Default.Share, contentDescription = strings.share)
                                        }
                                        IconButton(onClick = { onDeleteProject(proj.id) }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                            item { Spacer(modifier = Modifier.height(16.dp)) }
                        }
                    }
                }
            }
        } else {
            when (conversationsState) {
                is DataState.Loading -> BoxLoading()
                is DataState.Error -> Box(modifier = Modifier.padding(16.dp)) { AiErrorBanner(conversationsState.message) }
                is DataState.Success -> {
                    val filtered = remember(conversationsState.data, query) {
                        if (query.isBlank()) conversationsState.data
                        else conversationsState.data.filter {
                            it.title.contains(query, ignoreCase = true) ||
                                it.lastMessage.contains(query, ignoreCase = true)
                        }
                    }
                    if (filtered.isEmpty()) {
                        EmptyStateView(Icons.AutoMirrored.Filled.Chat, strings.emptyLibrary, strings.emptyConversations)
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filtered, key = { it.id }) { conv ->
                                val bot = AiBotsCatalog.byId(conv.botId)
                                AtelierCard(
                                    modifier = Modifier.fillMaxWidth().testTag("conversation_item_${conv.id}"),
                                    onClick = { onOpenConversation(conv) }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Icon(botIconFor(conv.botId), contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(28.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(conv.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${bot.title(language)} • ${conv.messageCount}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                            if (conv.lastMessage.isNotBlank()) {
                                                Text(conv.lastMessage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        IconButton(onClick = { onDeleteConversation(conv.id) }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                            item { Spacer(modifier = Modifier.height(16.dp)) }
                        }
                    }
                }
            }
        }
    }

    inspectedProject?.let { proj ->
        AlertDialog(
            onDismissRequest = { inspectedProject = null },
            title = { Text(proj.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    SelectionContainer {
                        Text(proj.outputText, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    copyTextToClipboard(context, proj.outputText, strings.copied)
                }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.copy)
                }
            },
            dismissButton = {
                TextButton(onClick = { inspectedProject = null }) {
                    Text(strings.close)
                }
            }
        )
    }
}

@Composable
private fun BoxLoading() {
    Column(modifier = Modifier.padding(16.dp)) {
        LoadingPulseCard(label = "...")
    }
}

@Composable
private fun Box(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier = modifier) { content() }
}
