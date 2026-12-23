package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.i18n.AppStrings
import com.example.model.AppConfig
import com.example.model.AppLanguage
import com.example.model.StudioType
import com.example.viewmodel.StudioViewModel

private data class StudioTabSpec(
    val type: StudioType,
    val label: String,
    val icon: ImageVector
)

@Composable
fun StudioScreen(
    language: AppLanguage,
    strings: AppStrings,
    appConfig: AppConfig,
    selectedStudio: StudioType,
    onSelectStudio: (StudioType) -> Unit,
    studioViewModel: StudioViewModel
) {
    val tabs = listOf(
        StudioTabSpec(StudioType.IMAGE, strings.studioImage, Icons.Default.Image),
        StudioTabSpec(StudioType.VIDEO, strings.studioVideo, Icons.Default.Videocam),
        StudioTabSpec(StudioType.AUDIO, strings.studioAudio, Icons.Default.GraphicEq),
        StudioTabSpec(StudioType.BUILDER, strings.studioBuilder, Icons.Default.Terminal),
        StudioTabSpec(StudioType.FILES, strings.studioFiles, Icons.Default.FolderCopy)
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tabs, key = { it.type.key }) { tab ->
                    FilterChip(
                        selected = selectedStudio == tab.type,
                        onClick = { onSelectStudio(tab.type) },
                        label = { Text(tab.label, maxLines = 1) },
                        leadingIcon = { Icon(tab.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("studio_tab_${tab.type.key}")
                    )
                }
            }
        }

        when (selectedStudio) {
            StudioType.IMAGE -> StudioImagePane(language, strings, appConfig, studioViewModel)
            StudioType.VIDEO -> StudioVideoPane(language, strings, appConfig, studioViewModel)
            StudioType.AUDIO -> StudioAudioPane(language, strings, appConfig, studioViewModel)
            StudioType.BUILDER -> StudioBuilderPane(language, strings, appConfig, studioViewModel)
            StudioType.FILES -> StudioFilesPane(language, strings, appConfig, studioViewModel)
            else -> StudioImagePane(language, strings, appConfig, studioViewModel)
        }
    }
}
