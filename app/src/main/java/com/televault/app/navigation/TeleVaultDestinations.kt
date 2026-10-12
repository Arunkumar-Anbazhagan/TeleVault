package com.televault.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Queue
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable

@Serializable
object OnboardingDestination

@Serializable
object DashboardDestination

@Serializable
object FoldersDestination

@Serializable
object BotsDestination

@Serializable
object QueueDestination

@Serializable
object LibraryDestination

@Serializable
object BackupsDestination

@Serializable
object SettingsDestination

@Serializable
object ImportWizardDestination

enum class TopLevelDestination(
    val title: String,
    val icon: ImageVector,
    val destination: Any
) {
    DASHBOARD("Dashboard", Icons.Default.Dashboard, DashboardDestination),
    FOLDERS("Folders", Icons.Default.Folder, FoldersDestination),
    BOTS("Bots", Icons.Default.SmartToy, BotsDestination),
    QUEUE("Queue", Icons.Default.Queue, QueueDestination),
    LIBRARY("Library", Icons.Default.PhotoLibrary, LibraryDestination),
    BACKUPS("Backups", Icons.Default.Backup, BackupsDestination),
    SETTINGS("Settings", Icons.Default.Settings, SettingsDestination)
}
