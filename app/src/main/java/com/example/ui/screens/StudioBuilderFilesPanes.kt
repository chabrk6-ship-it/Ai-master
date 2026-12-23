package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FileExportHelper
import com.example.core.LoadedAttachment
import com.example.i18n.AppStrings
import com.example.model.AiUiState
import com.example.model.AppConfig
import com.example.model.AppLanguage
import com.example.model.ImageAiState
import com.example.ui.components.AiErrorBanner
import com.example.ui.components.AtelierCard
import com.example.ui.components.LoadingPulseCard
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.launch

private data class BuilderToolSpec(
    val id: String,
    val labelAr: String,
    val labelFr: String,
    val labelEn: String,
    val systemPrompt: String,
    val ext: String,
    val mime: String
) {
    fun label(lang: AppLanguage) = when (lang) {
        AppLanguage.AR -> labelAr
        AppLanguage.FR -> labelFr
        AppLanguage.EN -> labelEn
    }
}

private val builderTools = listOf(
    BuilderToolSpec(
        "website_gen", "بناء موقع ويب", "Créer un site web", "Website Builder",
        "Return ONLY a complete, valid, self-contained single-file HTML5 document with modern responsive CSS (and minimal clean JS if helpful). Do NOT wrap in markdown code fences. Start directly with <!DOCTYPE html>.",
        "html", "text/html"
    ),
    BuilderToolSpec(
        "mobile_app", "بناء تطبيق هاتف", "App mobile", "Mobile App",
        "You are AI Master Android Architect. Generate a clean Kotlin + Jetpack Compose screen and ViewModel architecture implementing the requested mobile app feature with Material 3.",
        "kt", "text/plain"
    ),
    BuilderToolSpec(
        "code_fix", "مساعد وإصلاح الكود", "Assistant & Debug", "Code Fixer",
        "You are AI Master Principal Engineer. Fix bugs, refactor, explain root causes cleanly, and output corrected production code.",
        "txt", "text/plain"
    ),
    BuilderToolSpec(
        "logo_gen", "تصميم شعار وهوية", "Logo & Branding", "Logo Designer",
        "",
        "png", "image/png"
    )
)

private val fileTools = listOf(
    BuilderToolSpec(
        "pdf_read", "قراءة وتحليل PDF", "Lire un PDF", "Read & Q&A PDF",
        "Read the attached PDF or document thoroughly and answer all questions accurately with structured headings and citations from the document.",
        "txt", "text/plain"
    ),
    BuilderToolSpec(
        "summarize", "تلخيص المستندات", "Résumer document", "Summarize Doc",
        "Produce a crisp Executive Summary, Key Takeaways (bullet points), Decisions/Risks, and Action Items from the attached file or text.",
        "md", "text/markdown"
    ),
    BuilderToolSpec(
        "word_doc", "إنشاء مستند Word", "Document Word", "Word Doc (.doc)",
        "Return a clean, richly formatted HTML document compatible with Microsoft Word (.doc) featuring headings, tables, and executive styling. Start directly with <html> without markdown fences.",
        "doc", "application/msword"
    ),
    BuilderToolSpec(
        "excel_csv", "إنشاء جدول Excel", "Feuille Excel", "Excel Table (.csv)",
        "Return ONLY valid UTF-8 CSV data ready for Microsoft Excel or Google Sheets. First row must be column headers. Do NOT add markdown fences or commentary.",
        "csv", "text/csv"
    ),
    BuilderToolSpec(
        "ppt_slides", "عرض تقديمي Slides", "Présentation", "Slide Deck",
        "Return a self-contained HTML5 presentation deck with styled full-width slides separated nicely for printing to PDF or presenting in browser. Start directly with <!DOCTYPE html> without markdown fences.",
        "html", "text/html"
    ),
    BuilderToolSpec(
        "convert", "تحويل الصيغ", "Convertir format", "Convert Format",
        "Convert the attached file or pasted text strictly into the target format requested by the user (Markdown, JSON, CSV, HTML, or Plain Text) without losing data.",
        "txt", "text/plain"
    ),
    BuilderToolSpec(
        "ocr", "استخراج نص من صورة", "OCR Image", "Image OCR",
        "Extract ALL visible text from the attached image verbatim, preserving reading order, line breaks, and language (Arabic, French, English, etc.).",
        "txt", "text/plain"
    )
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun StudioBuilderPane(
    language: AppLanguage,
    strings: AppStrings,
    appConfig: AppConfig,
    studioViewModel: StudioViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by studioViewModel.builderState.collectAsStateWithLifecycle()
    val logoState by studioViewModel.builderLogoState.collectAsStateWithLifecycle()

    var selectedId by rememberSaveable { mutableStateOf("website_gen") }
    var prompt by rememberSaveable { mutableStateOf("") }
    var showPreview by rememberSaveable { mutableStateOf(false) }

    val tool = builderTools.firstOrNull { it.id == selectedId } ?: builderTools.first()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(builderTools, key = { it.id }) { t ->
                    FilterChip(
                        selected = t.id == tool.id,
                        onClick = { selectedId = t.id; showPreview = false },
                        label = { Text(t.label(language), maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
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
                    maxLines = 7,
                    modifier = Modifier.fillMaxWidth().testTag("builder_prompt_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        if (tool.id == "logo_gen") {
                            studioViewModel.generateBrandLogo(prompt, appConfig)
                        } else {
                            studioViewModel.runTextStudioTool("builder", tool.id, tool.systemPrompt, prompt, null, appConfig)
                        }
                    },
                    enabled = if (tool.id == "logo_gen") logoState !is ImageAiState.Loading
                    else state !is AiUiState.Loading && state !is AiUiState.Streaming,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("builder_generate_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.generate, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (tool.id == "logo_gen") {
            item {
                when (val ls = logoState) {
                    is ImageAiState.Idle -> Unit
                    is ImageAiState.Loading -> LoadingPulseCard(strings.processing, strings.imageGenTimeNote)
                    is ImageAiState.Error -> AiErrorBanner(ls.message, strings.retry, { studioViewModel.generateBrandLogo(prompt, appConfig) })
                    is ImageAiState.Success -> {
                        AtelierCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Image(
                                    bitmap = ls.bitmap.asImageBitmap(),
                                    contentDescription = ls.caption,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val r = FileExportHelper.saveBitmapToGallery(context, ls.bitmap, "ai_master_logo")
                                            Toast.makeText(context, if (r.isSuccess) strings.savedToGallery else "Error", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.saveToGallery, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { FileExportHelper.shareBitmap(context, ls.bitmap, "AI Master Logo") },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.share, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (tool.id == "website_gen" && state is AiUiState.Success) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !showPreview,
                            onClick = { showPreview = false },
                            label = { Text(strings.sourceCode) },
                            leadingIcon = { Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = showPreview,
                            onClick = { showPreview = true },
                            label = { Text(strings.livePreview) },
                            leadingIcon = { Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
            item {
                if (tool.id == "website_gen" && showPreview && state is AiUiState.Success) {
                    val html = (state as AiUiState.Success).text
                        .removePrefix("```html").removePrefix("```").removeSuffix("```").trim()
                    AtelierCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = false
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                                }
                            },
                            update = { wv -> wv.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(360.dp)
                                .clip(MaterialTheme.shapes.medium)
                        )
                    }
                } else {
                    RenderTextStudioState(
                        state = state,
                        title = tool.label(language),
                        strings = strings,
                        monospace = true,
                        onRetry = { studioViewModel.runTextStudioTool("builder", tool.id, tool.systemPrompt, prompt, null, appConfig) },
                        onSave = { output, model ->
                            scope.launch {
                                val res = studioViewModel.saveProjectToCloud("builder", tool.id, "${tool.label(language)}: ${prompt.take(36)}", prompt, output, tool.ext, model)
                                Toast.makeText(context, if (res.isSuccess) strings.savedToLibrary else "Error", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onExport = { output ->
                            val clean = output.removePrefix("```html").removePrefix("```").removeSuffix("```").trim()
                            FileExportHelper.shareTextFile(context, clean, "ai_master_${tool.id}.${tool.ext}", tool.mime)
                        }
                    )
                }
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
fun StudioFilesPane(
    language: AppLanguage,
    strings: AppStrings,
    appConfig: AppConfig,
    studioViewModel: StudioViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by studioViewModel.filesState.collectAsStateWithLifecycle()

    var selectedId by rememberSaveable { mutableStateOf("pdf_read") }
    var prompt by rememberSaveable { mutableStateOf("") }
    var attachment by remember { mutableStateOf<LoadedAttachment?>(null) }

    val tool = fileTools.firstOrNull { it.id == selectedId } ?: fileTools.first()

    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = FileExportHelper.loadAttachment(context, uri, "application/pdf")
                res.onSuccess { attachment = it }
                    .onFailure { Toast.makeText(context, it.localizedMessage ?: "Error", Toast.LENGTH_SHORT).show() }
            }
        }
    }
    val imgPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = FileExportHelper.loadAttachment(context, uri, "image/jpeg")
                res.onSuccess { attachment = it }
                    .onFailure { Toast.makeText(context, it.localizedMessage ?: "Error", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(fileTools, key = { it.id }) { t ->
                    FilterChip(
                        selected = t.id == tool.id,
                        onClick = { selectedId = t.id },
                        label = { Text(t.label(language), maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }
        item {
            AtelierCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            if (tool.id == "ocr") {
                                imgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            } else {
                                docPicker.launch(arrayOf("application/pdf", "text/*", "application/json"))
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("files_attach_button")
                    ) {
                        Icon(if (tool.id == "ocr") Icons.Default.ImageSearch else Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (tool.id == "ocr") strings.attachImage else strings.uploadDocument)
                    }
                    Text(
                        text = attachment?.name ?: strings.noFileSelected,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (attachment != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text(strings.promptLabel) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().testTag("files_prompt_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        studioViewModel.runTextStudioTool("files", tool.id, tool.systemPrompt, prompt, attachment, appConfig)
                    },
                    enabled = state !is AiUiState.Loading && state !is AiUiState.Streaming,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("files_generate_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.generate, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            RenderTextStudioState(
                state = state,
                title = tool.label(language),
                strings = strings,
                monospace = tool.ext in listOf("csv", "html", "doc"),
                onRetry = { studioViewModel.runTextStudioTool("files", tool.id, tool.systemPrompt, prompt, attachment, appConfig) },
                onSave = { output, model ->
                    scope.launch {
                        val res = studioViewModel.saveProjectToCloud("files", tool.id, "${tool.label(language)}: ${attachment?.name ?: prompt.take(30)}", prompt, output, tool.ext, model)
                        Toast.makeText(context, if (res.isSuccess) strings.savedToLibrary else "Error", Toast.LENGTH_SHORT).show()
                    }
                },
                onExport = { output ->
                    FileExportHelper.shareTextFile(context, output, "ai_master_${tool.id}.${tool.ext}", tool.mime)
                }
            )
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
