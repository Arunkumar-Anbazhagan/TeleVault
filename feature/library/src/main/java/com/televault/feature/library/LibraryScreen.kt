package com.televault.feature.library

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import com.televault.core.common.util.CaptionBuilder
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.ui.component.EmptyState
import com.televault.core.ui.component.MovieCard
import com.televault.core.ui.component.PrimaryButton
import com.televault.core.ui.component.TeleVaultTopBar
import com.televault.core.ui.theme.BorderHighlight
import com.televault.core.ui.theme.BorderSubtle
import com.televault.core.ui.theme.CardShape
import com.televault.core.ui.theme.CyanSecondary
import com.televault.core.ui.theme.DialogShape
import com.televault.core.ui.theme.ObsidianBlack
import com.televault.core.ui.theme.ObsidianSurface
import com.televault.core.ui.theme.ObsidianSurfaceElevated
import com.televault.core.ui.theme.PosterShape
import com.televault.core.ui.theme.TeleVaultDimens
import com.televault.core.ui.theme.TeleVaultGradients
import com.televault.core.ui.theme.VioletPrimary
import com.televault.core.ui.theme.semanticColors
import com.televault.core.ui.util.springPressFeedback

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    MOVIES("Videos"),
    PHOTOS("Photos"),
    ENCRYPTED("Encrypted")
}

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf(LibraryFilter.ALL) }

    val filteredFiles = remember(uiState.uploadedFiles, selectedFilter) {
        when (selectedFilter) {
            LibraryFilter.ALL -> uiState.uploadedFiles
            LibraryFilter.MOVIES -> uiState.uploadedFiles.filter { it.mimeType.startsWith("video/") }
            LibraryFilter.PHOTOS -> uiState.uploadedFiles.filter { it.mimeType.startsWith("image/") }
            LibraryFilter.ENCRYPTED -> uiState.uploadedFiles.filter { it.fileName.endsWith(".enc", ignoreCase = true) }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Cinematic Edge-to-edge TopBar
            TeleVaultTopBar(
                title = "Vault Library",
                subtitle = "${uiState.uploadedFiles.size} cloud media items synced"
            )

            // Category Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = TeleVaultDimens.Space16, vertical = TeleVaultDimens.Space8),
                horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)
            ) {
                LibraryFilter.entries.forEach { filter ->
                    val isSelected = selectedFilter == filter
                    val count = when (filter) {
                        LibraryFilter.ALL -> uiState.uploadedFiles.size
                        LibraryFilter.MOVIES -> uiState.uploadedFiles.count { it.mimeType.startsWith("video/") }
                        LibraryFilter.PHOTOS -> uiState.uploadedFiles.count { it.mimeType.startsWith("image/") }
                        LibraryFilter.ENCRYPTED -> uiState.uploadedFiles.count { it.fileName.endsWith(".enc", ignoreCase = true) }
                    }

                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedFilter = filter },
                        label = {
                            Text(
                                text = "${filter.label} ($count)",
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = if (isSelected) VioletPrimary else BorderSubtle
                        )
                    )
                }
            }

            // Main Content Area
            if (filteredFiles.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(TeleVaultDimens.Space24),
                    contentAlignment = Alignment.Center
                ) {
                    if (uiState.uploadedFiles.isEmpty()) {
                        EmptyState(
                            icon = Icons.Default.Movie,
                            title = "No Cloud Media Yet",
                            description = "Files uploaded directly or via auto-sync will appear here with rich movie posters and streaming previews."
                        )
                    } else {
                        EmptyState(
                            icon = Icons.Default.FilterList,
                            title = "No ${selectedFilter.label} Found",
                            description = "Try selecting 'All' or adjusting your category filter to see your media."
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 140.dp),
                    contentPadding = PaddingValues(
                        start = TeleVaultDimens.Space16,
                        end = TeleVaultDimens.Space16,
                        top = TeleVaultDimens.Space8,
                        bottom = TeleVaultDimens.Space32
                    ),
                    horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space12),
                    verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space12),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Hero Spotlight Banner for the latest item (when viewing All or Movies)
                    if (selectedFilter == LibraryFilter.ALL || selectedFilter == LibraryFilter.MOVIES) {
                        val heroItem = filteredFiles.firstOrNull()
                        if (heroItem != null) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "hero_${heroItem.id}") {
                                LibraryHeroCard(
                                    file = heroItem,
                                    onClick = { viewModel.selectItem(heroItem) }
                                )
                            }
                        }
                    }

                    // Remaining items in 2:3 Movie Poster Grid
                    val gridItems = if (selectedFilter == LibraryFilter.ALL || selectedFilter == LibraryFilter.MOVIES) {
                        filteredFiles.drop(1)
                    } else {
                        filteredFiles
                    }

                    items(gridItems, key = { it.id }) { file ->
                        val isVideo = file.mimeType.startsWith("video/")
                        val isEncrypted = file.fileName.endsWith(".enc", ignoreCase = true)
                        val resolution = formatResolution(file.width, file.height)
                        val sizeText = CaptionBuilder.formatFileSize(file.fileSizeBytes)

                        MovieCard(
                            title = file.fileName,
                            model = file.uri,
                            isVideo = isVideo,
                            isEncrypted = isEncrypted,
                            fileSizeText = sizeText,
                            resolutionText = resolution,
                            onClick = { viewModel.selectItem(file) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    // Modern Cinematic Detail & Decryption Modal Dialog
    if (uiState.selectedItem != null) {
        val item = uiState.selectedItem!!
        val isEncrypted = item.fileName.endsWith(".enc", ignoreCase = true)
        val isVideo = item.mimeType.startsWith("video/")
        val cleanGroupId = uiState.supergroupChatId.removePrefix("-100")

        AlertDialog(
            onDismissRequest = { viewModel.selectItem(null) },
            shape = DialogShape,
            containerColor = ObsidianSurfaceElevated,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = if (isVideo) Icons.Default.Movie else Icons.Default.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize()
                ) {
                    // Preview Banner
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(PosterShape)
                            .background(ObsidianBlack)
                            .border(TeleVaultDimens.BorderThin, BorderSubtle, PosterShape)
                    ) {
                        val imageRequest = remember(item.uri) {
                            ImageRequest.Builder(context)
                                .data(item.uri)
                                .decoderFactory(VideoFrameDecoder.Factory())
                                .crossfade(true)
                                .build()
                        }

                        AsyncImage(
                            model = imageRequest,
                            contentDescription = item.fileName,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(TeleVaultGradients.PosterScrim)
                        )

                        if (isVideo) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0x99000000),
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = CyanSecondary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

                    // Metadata Summary Chips
                    Column(
                        verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space6),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        DetailRow(label = "Topic", value = "#${item.destinationTopic ?: "General"}")
                        DetailRow(label = "File Size", value = CaptionBuilder.formatFileSize(item.fileSizeBytes))
                        if (item.width > 0 && item.height > 0) {
                            DetailRow(label = "Resolution", value = "${item.width} × ${item.height} (${formatResolution(item.width, item.height)})")
                        }
                        DetailRow(label = "Format", value = item.mimeType)
                        DetailRow(label = "Path", value = item.relativePath)
                        DetailRow(label = "SHA-256", value = "${item.sha256Hash.take(16)}…")
                    }

                    // Decryption Status Banner
                    if (uiState.decryptMessage != null) {
                        Spacer(modifier = Modifier.height(TeleVaultDimens.Space12))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(TeleVaultDimens.Space12),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (uiState.decryptMessage == "Decrypting...") {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.CloudDone,
                                        contentDescription = null,
                                        tint = MaterialTheme.semanticColors.success,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                                }
                                Text(
                                    text = uiState.decryptMessage!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)
                ) {
                    if (item.telegramMessageId != null && cleanGroupId.isNotBlank()) {
                        Button(
                            onClick = {
                                val link = "https://t.me/c/$cleanGroupId/${item.telegramMessageId}"
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                            },
                            shape = CardShape,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))
                            Text("Open in TG", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (isEncrypted) {
                        OutlinedButton(
                            onClick = { viewModel.decryptAndSave(item) },
                            shape = CardShape
                        ) {
                            Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))
                            Text("Decrypt & Save")
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.selectItem(null) }) {
                    Text("Close", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}

/**
 * Featured Spotlight Hero Card at the top of the Library.
 */
@Composable
private fun LibraryHeroCard(
    file: MediaFileEntity,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val isVideo = file.mimeType.startsWith("video/")
    val isEncrypted = file.fileName.endsWith(".enc", ignoreCase = true)
    val resolution = formatResolution(file.width, file.height)

    val imageRequest = remember(file.uri) {
        ImageRequest.Builder(context)
            .data(file.uri)
            .decoderFactory(VideoFrameDecoder.Factory())
            .crossfade(true)
            .build()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .clip(CardShape)
            .background(ObsidianSurfaceElevated)
            .border(TeleVaultDimens.BorderThin, BorderHighlight, CardShape)
            .springPressFeedback(onClick = onClick)
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = file.fileName,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        // Gradient Scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(TeleVaultGradients.PosterScrim)
        )

        // Top Badges
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TeleVaultDimens.Space12),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
            ) {
                Text(
                    text = "LATEST SYNC",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            if (isEncrypted) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xCCFF9100),
                    modifier = Modifier.size(24.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Encrypted",
                            tint = Color.Black,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        // Bottom Info
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(TeleVaultDimens.Space16)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isVideo) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = CyanSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))
                }
                Text(
                    text = resolution ?: (if (isVideo) "VIDEO" else "IMAGE"),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = CyanSecondary
                )
                Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                Text(
                    text = "•  ${CaptionBuilder.formatFileSize(file.fileSizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.7f)
                )
                if (file.destinationTopic != null) {
                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                    Text(
                        text = "•  #${file.destinationTopic}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(TeleVaultDimens.Space4))

            Text(
                text = file.fileName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatResolution(width: Int, height: Int): String? {
    if (width <= 0 || height <= 0) return null
    val maxDim = maxOf(width, height)
    return when {
        maxDim >= 3840 -> "4K UHD"
        maxDim >= 1920 -> "1080p FHD"
        maxDim >= 1280 -> "720p HD"
        else -> "${width}×${height}"
    }
}
