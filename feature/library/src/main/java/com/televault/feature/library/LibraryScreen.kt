package com.televault.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.televault.core.ui.component.TeleVaultTopBar
import com.televault.core.ui.theme.BorderHighlight
import com.televault.core.ui.theme.BorderSubtle
import com.televault.core.ui.theme.CardShape
import com.televault.core.ui.theme.CyanSecondary
import com.televault.core.ui.theme.ObsidianSurfaceElevated
import com.televault.core.ui.theme.TeleVaultDimens
import com.televault.core.ui.theme.TeleVaultGradients
import com.televault.core.ui.theme.VioletPrimary
import com.televault.core.ui.theme.semanticColors
import com.televault.core.ui.util.springPressFeedback

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    CAMERA("Camera"),
    PHOTOS("Photos"),
    MOVIES("Videos"),
    WHATSAPP("WhatsApp"),
    ENCRYPTED("Encrypted")
}

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedFilter by remember { mutableStateOf(LibraryFilter.ALL) }

    val filteredFiles = remember(uiState.files, selectedFilter) {
        when (selectedFilter) {
            LibraryFilter.ALL -> uiState.files
            LibraryFilter.CAMERA -> uiState.files.filter {
                it.destinationTopic.equals("Camera", ignoreCase = true) ||
                    it.relativePath.contains("Camera", ignoreCase = true) ||
                    it.relativePath.contains("DCIM", ignoreCase = true) ||
                    it.fileName.startsWith("IMG_", ignoreCase = true) ||
                    it.fileName.startsWith("PXL_", ignoreCase = true) ||
                    it.fileName.startsWith("DSC_", ignoreCase = true)
            }
            LibraryFilter.PHOTOS -> uiState.files.filter { it.mimeType.startsWith("image/", ignoreCase = true) }
            LibraryFilter.MOVIES -> uiState.files.filter { it.mimeType.startsWith("video/", ignoreCase = true) }
            LibraryFilter.WHATSAPP -> uiState.files.filter {
                it.destinationTopic.equals("WhatsApp", ignoreCase = true) ||
                    it.relativePath.contains("WhatsApp", ignoreCase = true) ||
                    it.fileName.contains("WhatsApp", ignoreCase = true)
            }
            LibraryFilter.ENCRYPTED -> uiState.files.filter { it.fileName.endsWith(".enc", ignoreCase = true) }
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
                subtitle = "${uiState.files.size} items (${uiState.uploadedFiles.size} synced)",
                actions = {
                    IconButton(
                        onClick = { viewModel.triggerScan() },
                        enabled = !uiState.isScanning
                    ) {
                        if (uiState.isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Scan Media Now",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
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
                        LibraryFilter.ALL -> uiState.files.size
                        LibraryFilter.CAMERA -> uiState.files.count {
                            it.destinationTopic.equals("Camera", ignoreCase = true) ||
                                it.relativePath.contains("Camera", ignoreCase = true) ||
                                it.relativePath.contains("DCIM", ignoreCase = true) ||
                                it.fileName.startsWith("IMG_", ignoreCase = true) ||
                                it.fileName.startsWith("PXL_", ignoreCase = true) ||
                                it.fileName.startsWith("DSC_", ignoreCase = true)
                        }
                        LibraryFilter.PHOTOS -> uiState.files.count { it.mimeType.startsWith("image/", ignoreCase = true) }
                        LibraryFilter.MOVIES -> uiState.files.count { it.mimeType.startsWith("video/", ignoreCase = true) }
                        LibraryFilter.WHATSAPP -> uiState.files.count {
                            it.destinationTopic.equals("WhatsApp", ignoreCase = true) ||
                                it.relativePath.contains("WhatsApp", ignoreCase = true) ||
                                it.fileName.contains("WhatsApp", ignoreCase = true)
                        }
                        LibraryFilter.ENCRYPTED -> uiState.files.count { it.fileName.endsWith(".enc", ignoreCase = true) }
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
                    if (uiState.files.isEmpty()) {
                        EmptyState(
                            icon = Icons.Default.PhotoLibrary,
                            title = "No Media Found",
                            description = "Take photos or import files. TeleVault will automatically detect, categorize, and back them up."
                        )
                    } else {
                        EmptyState(
                            icon = Icons.Default.FilterList,
                            title = "No ${selectedFilter.label} Items",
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
                    // Hero Spotlight Banner for the latest item (when viewing All or Camera or Movies)
                    if (selectedFilter == LibraryFilter.ALL || selectedFilter == LibraryFilter.CAMERA || selectedFilter == LibraryFilter.MOVIES) {
                        val heroItem = filteredFiles.firstOrNull()
                        if (heroItem != null) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "hero_${heroItem.id}") {
                                LibraryHeroCard(
                                    file = heroItem,
                                    onClick = { viewModel.selectIndex(0) }
                                )
                            }
                        }
                    }

                    // Remaining items in 2:3 Movie Poster Grid
                    val gridItems = if (selectedFilter == LibraryFilter.ALL || selectedFilter == LibraryFilter.CAMERA || selectedFilter == LibraryFilter.MOVIES) {
                        filteredFiles.drop(1)
                    } else {
                        filteredFiles
                    }

                    items(gridItems, key = { it.id }) { file ->
                        val isVideo = file.mimeType.startsWith("video/", ignoreCase = true)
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
                            onClick = {
                                val itemIdx = filteredFiles.indexOf(file)
                                viewModel.selectIndex(itemIdx.takeIf { it >= 0 })
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    // Full-screen interactive MediaViewer with pinch zoom, pan, and swipe navigation
    if (uiState.selectedIndex != null && uiState.selectedIndex!! in filteredFiles.indices) {
        MediaViewer(
            items = filteredFiles,
            initialIndex = uiState.selectedIndex!!,
            supergroupChatId = uiState.supergroupChatId,
            decryptMessage = uiState.decryptMessage,
            onDecryptAndSave = { viewModel.decryptAndSave(it) },
            onDismiss = { viewModel.selectIndex(null) }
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
    val isVideo = file.mimeType.startsWith("video/", ignoreCase = true)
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
                    text = if (file.isUploaded) "SYNCED" else "RECENT",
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
