package com.televault.feature.library

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import com.televault.core.common.util.CaptionBuilder
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.ui.theme.CardShape
import com.televault.core.ui.theme.CyanSecondary
import com.televault.core.ui.theme.ObsidianBlack
import com.televault.core.ui.theme.ObsidianSurfaceElevated
import com.televault.core.ui.theme.TeleVaultDimens
import com.televault.core.ui.theme.VioletPrimary
import com.televault.core.ui.theme.semanticColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MediaViewer(
    items: List<MediaFileEntity>,
    initialIndex: Int,
    supergroupChatId: String,
    decryptMessage: String?,
    onDecryptAndSave: (MediaFileEntity) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) {
        onDismiss()
        return
    }

    val safeInitial = initialIndex.coerceIn(0, items.size - 1)
    val pagerState = rememberPagerState(
        initialPage = safeInitial,
        pageCount = { items.size }
    )

    var showControls by remember { mutableStateOf(true) }
    var currentItemScale by remember { mutableFloatStateOf(1f) }

    // Intercept back button to dismiss the viewer
    BackHandler {
        onDismiss()
    }

    val currentItem = items.getOrNull(pagerState.currentPage) ?: items[safeInitial]
    val context = LocalContext.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        // Horizontal Pager with pinch-zoom support
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = currentItemScale <= 1.05f,
            modifier = Modifier.fillMaxSize()
        ) { pageIndex ->
            val file = items[pageIndex]
            ZoomableMediaPage(
                file = file,
                isCurrentPage = pagerState.currentPage == pageIndex,
                onTap = { showControls = !showControls },
                onScaleChanged = { scale ->
                    if (pagerState.currentPage == pageIndex) {
                        currentItemScale = scale
                    }
                }
            )
        }

        // Top Bar Overlay
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { -it }),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.85f),
                                Color.Transparent
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = TeleVaultDimens.Space12, vertical = TeleVaultDimens.Space8)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Gallery",
                            tint = Color.White
                        )
                    }

                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space12))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentItem.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val topic = currentItem.destinationTopic ?: "Camera"
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = VioletPrimary.copy(alpha = 0.35f)
                            ) {
                                Text(
                                    text = "#$topic",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                            Text(
                                text = "${pagerState.currentPage + 1} of ${items.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }

        // Bottom Bar Overlay
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.9f)
                            )
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = TeleVaultDimens.Space16, vertical = TeleVaultDimens.Space16)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)
                ) {
                    // Metadata Details Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val sizeText = CaptionBuilder.formatFileSize(currentItem.fileSizeBytes)
                        val resText = if (currentItem.width > 0 && currentItem.height > 0) {
                            "${currentItem.width}×${currentItem.height}"
                        } else null

                        val dateFormatted = remember(currentItem.dateTakenEpochMs, currentItem.dateAddedEpochMs) {
                            val epoch = (currentItem.dateTakenEpochMs ?: 0L).takeIf { it > 0 }
                                ?: currentItem.dateAddedEpochMs.takeIf { it > 0 }
                            if (epoch != null) {
                                SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()).format(Date(epoch))
                            } else null
                        }

                        Column {
                            Text(
                                text = listOfNotNull(sizeText, resText, currentItem.mimeType.substringAfter('/')).joinToString("  •  "),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f),
                                fontWeight = FontWeight.Medium
                            )
                            if (dateFormatted != null) {
                                Text(
                                    text = dateFormatted,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.55f)
                                )
                            }
                        }

                        // Upload Status Pill
                        if (currentItem.isUploaded) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.semanticColors.success.copy(alpha = 0.2f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CloudDone,
                                        contentDescription = "Cloud Uploaded",
                                        tint = MaterialTheme.semanticColors.success,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Synced",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.semanticColors.success,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Decrypt Status if active
                    if (decryptMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(TeleVaultDimens.Space12),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (decryptMessage == "Decrypting...") {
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
                                    text = decryptMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    // Action Buttons Row
                    val isEncrypted = currentItem.fileName.endsWith(".enc", ignoreCase = true)
                    val cleanGroupId = supergroupChatId.removePrefix("-100")
                    val hasTgMessage = currentItem.telegramMessageId != null && cleanGroupId.isNotBlank()

                    if (hasTgMessage || isEncrypted) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isEncrypted) {
                                OutlinedButton(
                                    onClick = { onDecryptAndSave(currentItem) },
                                    shape = CardShape,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, VioletPrimary)
                                ) {
                                    Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))
                                    Text("Decrypt & Save", fontWeight = FontWeight.SemiBold, color = VioletPrimary)
                                }
                                Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                            }

                            if (hasTgMessage) {
                                Button(
                                    onClick = {
                                        val link = "https://t.me/c/$cleanGroupId/${currentItem.telegramMessageId}"
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                                    },
                                    shape = CardShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))
                                    Text("Open in TG", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableMediaPage(
    file: MediaFileEntity,
    isCurrentPage: Boolean,
    onTap: () -> Unit,
    onScaleChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    // Reset zoom when swiping away from this page
    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage) {
            scale = 1f
            offset = Offset.Zero
            onScaleChanged(1f)
        }
    }

    val isVideo = file.mimeType.startsWith("video/", ignoreCase = true)
    val context = LocalContext.current

    val imageRequest = remember(file.uri) {
        ImageRequest.Builder(context)
            .data(file.uri)
            .decoderFactory(VideoFrameDecoder.Factory())
            .crossfade(true)
            .build()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tapOffset ->
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                            onScaleChanged(1f)
                        } else {
                            scale = 2.5f
                            onScaleChanged(2.5f)
                            val centerX = size.width / 2f
                            val centerY = size.height / 2f
                            offset = Offset(
                                (centerX - tapOffset.x) * 1.5f,
                                (centerY - tapOffset.y) * 1.5f
                            )
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    if (newScale <= 1.02f) {
                        scale = 1f
                        offset = Offset.Zero
                        onScaleChanged(1f)
                    } else {
                        scale = newScale
                        onScaleChanged(newScale)
                        val maxOffsetX = (size.width * (scale - 1f)) / 2f
                        val maxOffsetY = (size.height * (scale - 1f)) / 2f
                        offset = Offset(
                            x = (offset.x + pan.x).coerceIn(-maxOffsetX, maxOffsetX),
                            y = (offset.y + pan.y).coerceIn(-maxOffsetY, maxOffsetY)
                        )
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = file.fileName,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                ),
            contentScale = ContentScale.Fit
        )

        if (isVideo && scale <= 1.05f) {
            Surface(
                shape = CircleShape,
                color = Color(0x99000000),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Video",
                        tint = CyanSecondary,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }
    }
}
