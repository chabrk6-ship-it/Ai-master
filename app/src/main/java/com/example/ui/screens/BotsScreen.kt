package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FileExportHelper
import com.example.i18n.AppStrings
import com.example.model.AiBotsCatalog
import com.example.model.AppConfig
import com.example.model.AppLanguage
import com.example.model.AttachmentKind
import com.example.model.BotDefinition
import com.example.ui.components.AiErrorBanner
import com.example.ui.components.AtelierCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.botIconFor
import com.example.ui.components.copyTextToClipboard
import com.example.viewmodel.ChatViewModel
import com.example.viewmodel.LocalChatEntry
import kotlinx.coroutines.launch

@Composable
fun BotsScreen(
    language: AppLanguage,
    strings: AppStrings,
    appConfig: AppConfig,
    chatViewModel: ChatViewModel,
    showDirectoryInitially: Boolean,
    onExitChatToDirectory: () -> Unit,
    onEnterChat: (BotDefinition) -> Unit
) {
    if (showDirectoryInitially) {
        BotsDirectoryPane(
            language = language,
            strings = strings,
            appConfig = appConfig,
            onSelectBot = { bot ->
                chatViewModel.selectBot(bot)
                onEnterChat(bot)
            }
        )
    } else {
        ActiveBotChatPane(
            language = language,
            strings = strings,
            appConfig = appConfig,
            chatViewModel = chatViewModel,
            onBack = onExitChatToDirectory
        )
    }
}

@Composable
private fun BotsDirectoryPane(
    language: AppLanguage,
    strings: AppStrings,
    appConfig: AppConfig,
    onSelectBot: (BotDefinition) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = strings.botsSection,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        items(AiBotsCatalog.allBots, key = { it.id }) { bot ->
            val disabled = bot.id in appConfig.disabledBots
            AtelierCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("directory_bot_${bot.id}"),
                onClick = { onSelectBot(bot) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = botIconFor(bot.id),
                            contentDescription = bot.title(language),
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = bot.title(language),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (disabled) {
                                Text(
                                    text = "OFF",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Text(
                            text = bot.desc(language),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun ActiveBotChatPane(
    language: AppLanguage,
    strings: AppStrings,
    appConfig: AppConfig,
    chatViewModel: ChatViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bot by chatViewModel.selectedBot.collectAsStateWithLifecycle()
    val messages by chatViewModel.messages.collectAsStateWithLifecycle()
    val isSending by chatViewModel.isSending.collectAsStateWithLifecycle()
    val errorMessage by chatViewModel.errorMessage.collectAsStateWithLifecycle()
    val pendingAttachment by chatViewModel.pendingAttachment.collectAsStateWithLifecycle()

    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = FileExportHelper.loadAttachment(context, uri, "image/jpeg")
                res.onSuccess { chatViewModel.setAttachment(it) }
                    .onFailure { Toast.makeText(context, it.localizedMessage ?: "Error", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = FileExportHelper.loadAttachment(context, uri, "video/mp4")
                res.onSuccess { chatViewModel.setAttachment(it) }
                    .onFailure { Toast.makeText(context, it.localizedMessage ?: "Error", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = FileExportHelper.loadAttachment(context, uri, "application/pdf")
                res.onSuccess { chatViewModel.setAttachment(it) }
                    .onFailure { Toast.makeText(context, it.localizedMessage ?: "Error", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val botDisabled = bot.id in appConfig.disabledBots

    Column(modifier = Modifier.fillMaxSize()) {
        // Active Bot Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.seeAll)
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(botIconFor(bot.id), contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = bot.title(language),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (bot.preferFastModel) appConfig.fallbackModel else appConfig.defaultModel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { chatViewModel.startNewChat() },
                        modifier = Modifier.testTag("chat_new_button")
                    ) {
                        Icon(Icons.Default.AddComment, contentDescription = strings.newChat)
                    }
                }
                // Quick bot switcher chips
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(AiBotsCatalog.allBots, key = { it.id }) { item ->
                        FilterChip(
                            selected = item.id == bot.id,
                            onClick = { chatViewModel.selectBot(item) },
                            label = { Text(item.title(language), maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        if (botDisabled) {
            Box(modifier = Modifier.padding(16.dp)) {
                AiErrorBanner(message = strings.botDisabled)
            }
        }

        // Messages list
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = botIconFor(bot.id),
                        title = bot.title(language),
                        subtitle = bot.desc(language)
                    )
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    ChatBubble(entry = msg, strings = strings)
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            AiErrorBanner(
                message = errorMessage!!,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        // Pending attachment chip
        if (pendingAttachment != null) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = pendingAttachment!!.name,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    IconButton(onClick = { chatViewModel.setAttachment(null) }) {
                        Icon(Icons.Default.Close, contentDescription = strings.close, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Input bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when (bot.attachmentKind) {
                    AttachmentKind.VIDEO -> IconButton(
                        onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                        modifier = Modifier.testTag("chat_attach_video_button")
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = strings.attachVideo, tint = MaterialTheme.colorScheme.secondary)
                    }
                    AttachmentKind.DOCUMENT -> IconButton(
                        onClick = { docPicker.launch(arrayOf("application/pdf", "text/*", "application/json")) },
                        modifier = Modifier.testTag("chat_attach_doc_button")
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = strings.attachFile, tint = MaterialTheme.colorScheme.secondary)
                    }
                    else -> IconButton(
                        onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.testTag("chat_attach_image_button")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = strings.attachImage, tint = MaterialTheme.colorScheme.secondary)
                    }
                }

                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(strings.typeMessage, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    maxLines = 4,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field")
                )

                Surface(
                    shape = CircleShape,
                    color = if (isSending || botDisabled) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !isSending && !botDisabled) {
                            val text = input
                            input = ""
                            chatViewModel.sendMessage(text, appConfig)
                        }
                        .testTag("chat_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isSending) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = strings.send,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(entry: LocalChatEntry, strings: AppStrings) {
    val context = LocalContext.current
    val isUser = entry.role == "user"
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (!entry.attachmentLabel.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.secondary)
                        Text(entry.attachmentLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                if (entry.isStreaming && entry.text.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(strings.processing, style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    SelectionContainer {
                        Text(
                            text = entry.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (!isUser && !entry.isStreaming && entry.text.isNotBlank()) {
                    Row(modifier = Modifier.align(Alignment.End)) {
                        IconButton(
                            onClick = { copyTextToClipboard(context, entry.text, strings.copied) }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = strings.copy, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}
