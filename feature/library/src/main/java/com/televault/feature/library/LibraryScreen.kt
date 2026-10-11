package com.televault.feature.library

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.televault.core.common.util.CaptionBuilder
import com.televault.core.data.database.entity.MediaFileEntity

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp)
        ) {
            Text("Library", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text("${uiState.uploadedFiles.size} files synced to Telegram", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Spacer(modifier = Modifier.height(16.dp))

            if (uiState.uploadedFiles.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.Photo, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("No Uploaded Files Yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Uploaded files will appear here with preview thumbnails and Telegram links.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 100.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.uploadedFiles, key = { it.id }) { file ->
                        MediaGridTile(
                            file = file,
                            onClick = { viewModel.selectItem(file) }
                        )
                    }
                }
            }
        }
    }

    if (uiState.selectedItem != null) {
        val item = uiState.selectedItem!!
        val isEncrypted = item.fileName.endsWith(".enc", ignoreCase = true)

        AlertDialog(
            onDismissRequest = { viewModel.selectItem(null) },
            title = { Text(item.fileName, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("📍 Path: ${item.relativePath}", style = MaterialTheme.typography.bodySmall)
                    Text("💾 Size: ${CaptionBuilder.formatFileSize(item.fileSizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    if (item.width > 0 && item.height > 0) {
                        Text("🖼️ Resolution: ${item.width}×${item.height}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("#hash: ${item.sha256Hash.take(16)}...", style = MaterialTheme.typography.bodySmall)

                    if (uiState.decryptMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(uiState.decryptMessage!!, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                Row {
                    if (item.telegramMessageId != null) {
                        Button(
                            onClick = {
                                val cleanId = uiState.supergroupChatId.removePrefix("-100")
                                val link = "https://t.me/c/$cleanId/${item.telegramMessageId}"
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                            }
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Open in TG")
                        }
                    }

                    if (isEncrypted) {
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(onClick = { viewModel.decryptAndSave(item) }) {
                            Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Decrypt & Save")
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.selectItem(null) }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun MediaGridTile(
    file: MediaFileEntity,
    onClick: () -> Unit
) {
    val isVideo = file.mimeType.startsWith("video/")
    val isEncrypted = file.fileName.endsWith(".enc", ignoreCase = true)

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = file.uri,
            contentDescription = file.fileName,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        if (isVideo) {
            Icon(
                imageVector = Icons.Default.Videocam,
                contentDescription = "Video",
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(20.dp),
                tint = Color.White
            )
        }

        if (isEncrypted) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "Encrypted",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(16.dp),
                tint = MaterialTheme.colorScheme.tertiary
            )
        }
    }
}
