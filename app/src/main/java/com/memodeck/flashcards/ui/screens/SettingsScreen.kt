package com.memodeck.flashcards.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.memodeck.flashcards.model.StudyMode
import com.memodeck.flashcards.model.ThemePreference
import com.memodeck.flashcards.model.UserPreferencesState
import com.memodeck.flashcards.worker.StudyReminderWorker

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferencesState,
    onPickApkg: () -> Unit,
    onSetTheme: (ThemePreference) -> Unit,
    onSetSpacedRepetitionEnabled: (Boolean) -> Unit,
    onSetDefaultMode: (StudyMode) -> Unit,
    onSetTextScale: (Float) -> Unit,
    onSetAnimations: (Boolean) -> Unit,
    onSetReminders: (Boolean) -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onClearAllData: () -> Unit
) {
    val context = LocalContext.current
    var showClearConfirm by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onSetReminders(granted)
        if (granted) {
            StudyReminderWorker.scheduleDaily(context, preferences.reminderHour, preferences.reminderMinute)
        } else {
            StudyReminderWorker.cancel(context)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Settings & Data", fontWeight = FontWeight.Bold) })
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Appearance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemePreference.entries.forEach { t ->
                                FilterChip(
                                    selected = preferences.themePreference == t,
                                    onClick = { onSetTheme(t) },
                                    label = { Text(t.label) }
                                )
                            }
                        }

                        Text(
                            "Card Text Size: ${(preferences.cardTextScale * 100).toInt()}%",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = preferences.cardTextScale,
                            onValueChange = onSetTextScale,
                            valueRange = 0.85f..1.5f
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Card Animations", fontWeight = FontWeight.Medium)
                                Text(
                                    "Disable for lighter battery usage",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.animationsEnabled,
                                onCheckedChange = onSetAnimations
                            )
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Study System", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Spaced Repetition Scheduling", fontWeight = FontWeight.Medium)
                                Text(
                                    "Turning OFF preserves all review history and lets you study in Normal mode",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.spacedRepetitionEnabled,
                                onCheckedChange = onSetSpacedRepetitionEnabled
                            )
                        }

                        Text("Default Study Mode", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = preferences.defaultStudyMode == StudyMode.SPACED_REPETITION,
                                enabled = preferences.spacedRepetitionEnabled,
                                onClick = { onSetDefaultMode(StudyMode.SPACED_REPETITION) },
                                label = { Text("Spaced Repetition") }
                            )
                            FilterChip(
                                selected = preferences.defaultStudyMode == StudyMode.NORMAL,
                                onClick = { onSetDefaultMode(StudyMode.NORMAL) },
                                label = { Text("Normal Study") }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Daily Study Reminder (19:00)", fontWeight = FontWeight.Medium)
                                Text(
                                    "Scheduled offline via WorkManager",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.remindersEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        onSetReminders(enabled)
                                        if (enabled) {
                                            StudyReminderWorker.scheduleDaily(context, preferences.reminderHour, preferences.reminderMinute)
                                        } else {
                                            StudyReminderWorker.cancel(context)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Import, Backup & Data", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Button(onClick = onPickApkg, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.FileOpen, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Import Anki Package (.apkg)")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = onExportBackup, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Backup, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Backup JSON")
                            }
                            OutlinedButton(onClick = onRestoreBackup, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Restore, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Restore JSON")
                            }
                        }
                        Button(
                            onClick = { showClearConfirm = true },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Erase All Local Data")
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Erase All Local Data?") },
            text = { Text("This permanently deletes all local decks, flashcards, media files, and review logs on this device.") },
            confirmButton = {
                TextButton(onClick = {
                    onClearAllData()
                    showClearConfirm = false
                }) { Text("Erase") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
