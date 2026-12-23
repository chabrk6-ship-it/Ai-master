package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FileExportHelper
import com.example.core.LoadedAttachment
import com.example.i18n.AppStrings
import com.example.model.AiUiState
import com.example.model.AppConfig
import com.example.model.AppLanguage
import com.example.ui.components.AiErrorBanner
import com.example.ui.components.AiOutputCard
import com.example.ui.components.AtelierCard
import com.example.ui.components.LoadingPulseCard
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private data class SimpleTool(
    val id: String,
    val labelAr: String,
    val labelFr: String,
    val labelEn: String,
    val systemPrompt: String,
    val exportExt: String = "txt"
) {
    fun label(lang: AppLanguage) = when (lang) {
        AppLanguage.AR -> labelAr
        AppLanguage.FR -> labelFr
        AppLanguage.EN -> labelEn
    }
}

private val videoTools = listOf(
    SimpleTool("video_analyze", "تحليل الفيديو", "Analyser vidéo", "Analyze Video", "You are AI Master Video Analyst. Inspect the attached video carefully: list key scenes with approximate timestamps, summarize dialogue/action, evaluate pacing/lighting, and suggest improvements."),
    SimpleTool("storyboard", "نص ولوحة تصويرية", "Storyboard", "Script & Storyboard", "You are AI Master Film Director. From the user's text concept, produce a complete production package: Concept Logline, Scene-by-Scene Shotlist (camera angles, motion, lighting, duration), Voiceover script, and ready-to-use visual prompts for each frame."),
    SimpleTool("img_to_motion", "تحريك الصور", "Image en mouvement", "Image Motion Plan", "You are AI Master Motion Director. Analyze the attached image and design a multi-second animation sequence: camera motion paths, subject micro-movements, atmospheric effects, lighting shift, and transition cues."),
    SimpleTool("ad_director", "فيديو إعلاني", "Vidéo publicitaire", "Ad Director", "You are AI Master Commercial Creative Director. Produce a high-converting 15s/30s ad video blueprint: scroll-stopping 3-second hook, storyboard shots, persuasive voiceover script, CTA screen, and audio mood cues."),
    SimpleTool("subtitles_srt", "ترجمة SRT ومؤثرات", "Sous-titres SRT", "SRT & Effects", "Generate valid SubRip (.srt) timed captions and a separate concise VFX/SFX cue sheet based on the provided video or script.", "srt"),
    SimpleTool("enhance_plan", "تحسين الفيديو", "Optimiser vidéo", "Enhance Guide", "Analyze the attached video or description and provide a concrete color grading, stabilization, audio cleanup, bitrate, and export checklist.")
)

private val audioTools = listOf(
    SimpleTool("tts", "نص إلى صوت", "Texte en audio", "Text to Speech", "Polish the user's script slightly for crisp spoken delivery, natural pauses, and pronunciation before TTS playback."),
    SimpleTool("stt", "صوت إلى نص", "Audio en texte", "Speech to Text", "Transcribe the attached audio accurately in its original language with punctuation and speaker labels where detectable."),
    SimpleTool("clean_transcript", "تنظيف الصوت والنص", "Nettoyer audio", "Clean & Polish", "Transcribe and clean the attached audio/text: remove filler words, stutters, and noise artifacts, and produce a crystal-clear studio transcript plus summary."),
    SimpleTool("dubbing", "الدبلجة والترجمة", "Doublage", "Dubbing & Translate", "Translate and adapt the attached audio or script for natural lip-sync dubbing into Arabic, French, and English preserving emotional pacing and tone."),
    SimpleTool("music_composer", "موسيقى أصلية", "Musique originale", "Music Composer", "You are AI Master Songwriter & Music Producer. Create original song lyrics, tempo (BPM), key, chord progression, instrumentation arrangement, and production notes.")
)

@Composable
fun StudioVideoPane(
    language: AppLanguage,
    strings: AppStrings,
    appConfig: AppConfig,
    studioViewModel: StudioViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by studioViewModel.videoState.collectAsStateWithLifecycle()

    var selectedId by rememberSaveable { mutableStateOf("storyboard") }
    var prompt by rememberSaveable { mutableStateOf("") }
    var attachment by remember { mutableStateOf<LoadedAttachment?>(null) }

    val tool = videoTools.firstOrNull { it.id == selectedId } ?: videoTools.first()

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = FileExportHelper.loadAttachment(context, uri, "video/mp4")
                res.onSuccess { attachment = it }
                    .onFailure { Toast.makeText(context, it.localizedMessage ?: "Error", Toast.LENGTH_SHORT).show() }
            }
        }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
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
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                    Text(strings.videoHonestNote, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(videoTools, key = { it.id }) { t ->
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
                            if (tool.id == "img_to_motion") {
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            } else {
                                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("video_attach_button")
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (tool.id == "img_to_motion") strings.attachImage else strings.attachVideo)
                    }
                    if (attachment != null) {
                        Text(
                            text = attachment!!.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text(strings.promptLabel) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().testTag("video_prompt_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        studioViewModel.runTextStudioTool(
                            studioType = "video",
                            toolId = tool.id,
                            systemInstruction = tool.systemPrompt,
                            prompt = prompt,
                            attachment = attachment,
                            appConfig = appConfig
                        )
                    },
                    enabled = state !is AiUiState.Loading && state !is AiUiState.Streaming,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("video_generate_button")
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
                monospace = tool.exportExt == "srt",
                onRetry = {
                    studioViewModel.runTextStudioTool("video", tool.id, tool.systemPrompt, prompt, attachment, appConfig)
                },
                onSave = { output, model ->
                    scope.launch {
                        val res = studioViewModel.saveProjectToCloud("video", tool.id, "${tool.label(language)}: ${prompt.take(36)}", prompt, output, tool.exportExt, model)
                        Toast.makeText(context, if (res.isSuccess) strings.savedToLibrary else "Error", Toast.LENGTH_SHORT).show()
                    }
                },
                onExport = { output ->
                    FileExportHelper.shareTextFile(context, output, "ai_master_${tool.id}.${tool.exportExt}", "text/plain")
                }
            )
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
fun StudioAudioPane(
    language: AppLanguage,
    strings: AppStrings,
    appConfig: AppConfig,
    studioViewModel: StudioViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by studioViewModel.audioState.collectAsStateWithLifecycle()

    var selectedId by rememberSaveable { mutableStateOf("tts") }
    var prompt by rememberSaveable { mutableStateOf("") }
    var speechRate by remember { mutableFloatStateOf(1.0f) }
    var isSpeaking by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var recordedFile by remember { mutableStateOf<File?>(null) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var attachment by remember { mutableStateOf<LoadedAttachment?>(null) }

    val tts = remember(context) {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                instance?.language = when (language) {
                    AppLanguage.AR -> Locale("ar")
                    AppLanguage.FR -> Locale.FRENCH
                    AppLanguage.EN -> Locale.ENGLISH
                }
            }
        }
        instance
    }
    DisposableEffect(Unit) {
        onDispose {
            tts?.stop()
            tts?.shutdown()
            try { recorder?.stop(); recorder?.release() } catch (_: Exception) {}
        }
    }

    val tool = audioTools.firstOrNull { it.id == selectedId } ?: audioTools.first()

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = FileExportHelper.loadAttachment(context, uri, "audio/mpeg")
                res.onSuccess { attachment = it }
                    .onFailure { Toast.makeText(context, it.localizedMessage ?: "Error", Toast.LENGTH_SHORT).show() }
            }
        }
    }

    fun startRecordingInternal() {
        try {
            val outFile = File(context.cacheDir, "ai_master_voice_${System.currentTimeMillis()}.m4a")
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setOutputFile(outFile.absolutePath)
            r.prepare()
            r.start()
            recordedFile = outFile
            recorder = r
            isRecording = true
        } catch (e: Exception) {
            Toast.makeText(context, e.localizedMessage ?: "Recording failed", Toast.LENGTH_SHORT).show()
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecordingInternal()
        else Toast.makeText(context, strings.micPermissionDenied, Toast.LENGTH_SHORT).show()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(audioTools, key = { it.id }) { t ->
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
                if (tool.id == "tts") {
                    Text("${strings.speakTts} (${String.format(Locale.US, "%.1fx", speechRate)})", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = speechRate,
                        onValueChange = { speechRate = it },
                        valueRange = 0.6f..1.6f
                    )
                } else if (tool.id in listOf("stt", "clean_transcript", "dubbing")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (isRecording) {
                                    try {
                                        recorder?.stop()
                                        recorder?.release()
                                    } catch (_: Exception) {}
                                    recorder = null
                                    isRecording = false
                                    recordedFile?.let { file ->
                                        attachment = LoadedAttachment(file.name, "audio/mp4", file.readBytes())
                                    }
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (granted) startRecordingInternal()
                                    else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("audio_record_button")
                        ) {
                            Icon(if (isRecording) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isRecording) strings.stopRecording else strings.recordAudio, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { audioPicker.launch(arrayOf("audio/*")) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("audio_upload_button")
                        ) {
                            Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.uploadAudio, maxLines = 1)
                        }
                    }
                    if (attachment != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(attachment!!.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text(strings.promptLabel) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().testTag("audio_prompt_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (tool.id == "tts") {
                        Button(
                            onClick = {
                                if (isSpeaking) {
                                    tts?.stop()
                                    isSpeaking = false
                                } else {
                                    val spoken = prompt.trim()
                                    if (spoken.isNotEmpty()) {
                                        tts?.language = when (language) {
                                            AppLanguage.AR -> Locale("ar")
                                            AppLanguage.FR -> Locale.FRENCH
                                            AppLanguage.EN -> Locale.ENGLISH
                                        }
                                        tts?.setSpeechRate(speechRate)
                                        tts?.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "ai_master_tts")
                                        isSpeaking = true
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            ),
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("audio_tts_play_button")
                        ) {
                            Icon(if (isSpeaking) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isSpeaking) strings.stopTts else strings.speakTts, maxLines = 1)
                        }
                    }
                    Button(
                        onClick = {
                            studioViewModel.runTextStudioTool("audio", tool.id, tool.systemPrompt, prompt, attachment, appConfig)
                        },
                        enabled = state !is AiUiState.Loading && state !is AiUiState.Streaming,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("audio_generate_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.generate, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
        item {
            RenderTextStudioState(
                state = state,
                title = tool.label(language),
                strings = strings,
                monospace = false,
                onRetry = { studioViewModel.runTextStudioTool("audio", tool.id, tool.systemPrompt, prompt, attachment, appConfig) },
                onSave = { output, model ->
                    scope.launch {
                        val res = studioViewModel.saveProjectToCloud("audio", tool.id, "${tool.label(language)}: ${prompt.take(36)}", prompt, output, "txt", model)
                        Toast.makeText(context, if (res.isSuccess) strings.savedToLibrary else "Error", Toast.LENGTH_SHORT).show()
                    }
                },
                onExport = { output ->
                    FileExportHelper.shareTextFile(context, output, "ai_master_${tool.id}.txt", "text/plain")
                }
            )
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
fun RenderTextStudioState(
    state: AiUiState,
    title: String,
    strings: AppStrings,
    monospace: Boolean,
    onRetry: () -> Unit,
    onSave: (String, String) -> Unit,
    onExport: (String) -> Unit
) {
    when (state) {
        is AiUiState.Idle -> Unit
        is AiUiState.Loading -> LoadingPulseCard(label = strings.processing)
        is AiUiState.Streaming -> AiOutputCard(
            title = title,
            text = state.text,
            strings = strings,
            isStreaming = true,
            monospace = monospace
        )
        is AiUiState.Success -> AiOutputCard(
            title = title,
            text = state.text,
            strings = strings,
            isStreaming = false,
            monospace = monospace,
            onSaveToLibrary = { onSave(state.text, state.modelUsed) },
            onExport = { onExport(state.text) }
        )
        is AiUiState.Error -> AiErrorBanner(
            message = state.message,
            retryLabel = strings.retry,
            onRetry = onRetry
        )
    }
}
