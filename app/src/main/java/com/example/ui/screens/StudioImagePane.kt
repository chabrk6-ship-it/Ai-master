package com.example.ui.screens

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FileExportHelper
import com.example.data.ImageRatioOption
import com.example.i18n.AppStrings
import com.example.model.AppConfig
import com.example.model.AppLanguage
import com.example.model.ImageAiState
import com.example.ui.components.AiErrorBanner
import com.example.ui.components.AtelierCard
import com.example.ui.components.LoadingPulseCard
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.launch

private data class ImageMode(
    val id: String,
    val labelAr: String,
    val labelFr: String,
    val labelEn: String,
    val prefixPrompt: String,
    val needsSourceImage: Boolean = true
) {
    fun label(lang: AppLanguage) = when (lang) {
        AppLanguage.AR -> labelAr
        AppLanguage.FR -> labelFr
        AppLanguage.EN -> labelEn
    }
}

private val imageModes = listOf(
    ImageMode("txt2img", "توليد من النص", "Texte en image", "Text to Image", "Create a high-craft, photorealistic, detailed image matching:", false),
    ImageMode("edit_prompt", "تعديل بالأوامر", "Retouche texte", "Prompt Edit", "Edit the attached image precisely according to this instruction while keeping coherence:"),
    ImageMode("remove_bg", "إزالة الخلفية", "Supprimer fond", "Remove BG", "Cleanly isolate the primary subject from the attached image and place it on a pure crisp solid white background with smooth edges:"),
    ImageMode("add_remove", "حذف/إضافة عناصر", "Ajouter/Retirer", "Add/Remove", "Modify objects in the attached image accurately (add or remove elements seamlessly matching lighting):"),
    ImageMode("outfit_bg", "الملابس والخلفية", "Tenue & Décor", "Clothes & BG", "Change the outfit and/or background of the attached image naturally while preserving facial identity and lighting:"),
    ImageMode("enhance", "تحسين الجودة", "Améliorer HD", "Enhance", "Enhance sharpness, lighting balance, resolution clarity, and micro-details of the attached image without altering subject identity:"),
    ImageMode("restore", "ترميم قديم", "Restaurer photo", "Restore Old", "Restore this old or damaged photograph: remove scratches, dust, noise, and creases, recover natural crisp contrast and realistic colors:"),
    ImageMode("style", "أنماط فنية", "Style artistique", "Art Style", "Transform the attached image into the following artistic style while preserving core composition:")
)

@Composable
fun StudioImagePane(
    language: AppLanguage,
    strings: AppStrings,
    appConfig: AppConfig,
    studioViewModel: StudioViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by studioViewModel.imageState.collectAsStateWithLifecycle()

    var selectedModeId by rememberSaveable { mutableStateOf("txt2img") }
    var prompt by rememberSaveable { mutableStateOf("") }
    var selectedRatio by rememberSaveable { mutableStateOf(ImageRatioOption.SQUARE.name) }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var sourceName by remember { mutableStateOf<String?>(null) }

    val selectedMode = imageModes.firstOrNull { it.id == selectedModeId } ?: imageModes.first()
    val ratioOption = ImageRatioOption.entries.firstOrNull { it.name == selectedRatio } ?: ImageRatioOption.SQUARE

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = FileExportHelper.loadAttachment(context, uri, "image/jpeg")
                res.onSuccess {
                    sourceBitmap = it.bitmap
                    sourceName = it.name
                }.onFailure {
                    Toast.makeText(context, it.localizedMessage ?: "Failed to load image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(imageModes, key = { it.id }) { mode ->
                    FilterChip(
                        selected = mode.id == selectedMode.id,
                        onClick = { selectedModeId = mode.id },
                        label = { Text(mode.label(language), maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        if (selectedMode.needsSourceImage) {
            item {
                AtelierCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sourceName ?: strings.noFileSelected,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = strings.attachImage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (sourceBitmap != null) {
                            IconButton(onClick = { sourceBitmap = null; sourceName = null }) {
                                Icon(Icons.Default.Close, contentDescription = strings.close)
                            }
                        }
                        OutlinedButton(
                            onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("image_pick_source_button")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.attachImage)
                        }
                    }
                    sourceBitmap?.let { bmp ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = sourceName ?: "Source image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(MaterialTheme.shapes.medium)
                        )
                    }
                }
            }
        }

        item {
            AtelierCard(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text(strings.promptLabel) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("image_prompt_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(strings.aspectRatio, style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ImageRatioOption.entries) { opt ->
                        FilterChip(
                            selected = opt == ratioOption,
                            onClick = { selectedRatio = opt.name },
                            label = { Text(opt.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        studioViewModel.generateImage(
                            modePromptPrefix = selectedMode.prefixPrompt,
                            userPrompt = prompt.ifBlank { selectedMode.labelEn },
                            inputBitmap = if (selectedMode.needsSourceImage) sourceBitmap else null,
                            ratio = ratioOption,
                            toolId = selectedMode.id,
                            appConfig = appConfig
                        )
                    },
                    enabled = state !is ImageAiState.Loading && (!selectedMode.needsSourceImage || sourceBitmap != null),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("image_generate_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.generate, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.imageGenTimeNote,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            when (val s = state) {
                is ImageAiState.Idle -> Unit
                is ImageAiState.Loading -> LoadingPulseCard(
                    label = strings.processing,
                    subLabel = strings.imageGenTimeNote
                )
                is ImageAiState.Error -> AiErrorBanner(
                    message = s.message,
                    retryLabel = strings.retry,
                    onRetry = {
                        studioViewModel.generateImage(
                            selectedMode.prefixPrompt,
                            prompt.ifBlank { selectedMode.labelEn },
                            if (selectedMode.needsSourceImage) sourceBitmap else null,
                            ratioOption,
                            selectedMode.id,
                            appConfig
                        )
                    }
                )
                is ImageAiState.Success -> {
                    AtelierCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(
                                    when (ratioOption) {
                                        ImageRatioOption.LANDSCAPE -> 16f / 9f
                                        ImageRatioOption.PORTRAIT -> 9f / 16f
                                        ImageRatioOption.CLASSIC -> 4f / 3f
                                        ImageRatioOption.TALL -> 3f / 4f
                                        else -> 1f
                                    }
                                )
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Image(
                                bitmap = s.bitmap.asImageBitmap(),
                                contentDescription = s.caption.ifBlank { "AI Generated Image" },
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        val saved = FileExportHelper.saveBitmapToGallery(context, s.bitmap, selectedMode.id)
                                        val msg = if (saved.isSuccess) strings.savedToGallery else saved.exceptionOrNull()?.localizedMessage ?: "Error"
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("image_save_gallery_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.saveToGallery, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { FileExportHelper.shareBitmap(context, s.bitmap, selectedMode.label(language)) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("image_share_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.share, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val res = studioViewModel.saveProjectToCloud(
                                        studioType = "image",
                                        toolId = selectedMode.id,
                                        title = "${selectedMode.label(language)}: ${prompt.take(40)}",
                                        prompt = prompt,
                                        outputText = "Generated via gemini-nano-banana-2.1 (${ratioOption.label})",
                                        outputFormat = "png",
                                        modelName = "gemini-nano-banana-2.1"
                                    )
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) strings.savedToLibrary else res.exceptionOrNull()?.localizedMessage ?: "Error",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.saveToLibrary)
                        }
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
