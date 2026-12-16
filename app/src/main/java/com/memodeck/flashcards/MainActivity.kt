package com.memodeck.flashcards

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.memodeck.flashcards.model.StudyMode
import com.memodeck.flashcards.ui.MemoDeckViewModel
import com.memodeck.flashcards.ui.screens.DecksScreen
import com.memodeck.flashcards.ui.screens.HomeScreen
import com.memodeck.flashcards.ui.screens.SettingsScreen
import com.memodeck.flashcards.ui.screens.StatisticsScreen
import com.memodeck.flashcards.ui.screens.StudyScreen
import com.memodeck.flashcards.ui.theme.MemoDeckTheme

private enum class AppRoute(val route: String, val labelRes: Int, val icon: ImageVector) {
    HOME("home", R.string.nav_home, Icons.Default.Home),
    DECKS("decks", R.string.nav_decks, Icons.Default.Folder),
    STUDY("study", R.string.nav_study, Icons.Default.MenuBook),
    STATS("stats", R.string.nav_stats, Icons.Default.BarChart),
    SETTINGS("settings", R.string.nav_settings, Icons.Default.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as MemoDeckApplication

        setContent {
            val vm: MemoDeckViewModel = viewModel(
                factory = MemoDeckViewModel.Factory(app.repository, app.preferencesManager)
            )
            val preferences by vm.preferences.collectAsState()

            MemoDeckTheme(themePreference = preferences.themePreference) {
                MemoDeckAppRoot(vm = vm)
            }
        }
    }
}

@Composable
private fun MemoDeckAppRoot(vm: MemoDeckViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val preferences by vm.preferences.collectAsState()
    val decks by vm.decks.collectAsState()
    val statistics by vm.statistics.collectAsState()
    val cards by vm.filteredCards.collectAsState()
    val searchQuery by vm.searchQuery.collectAsState()
    val studySession by vm.studySession.collectAsState()
    val importState by vm.importState.collectAsState()
    val snackbarMessage by vm.snackbarMessage.collectAsState()

    var pendingRestoreUri by rememberSaveable { mutableStateOf<String?>(null) }

    val apkgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importApkg(uri)
    }

    val backupExportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }

    val backupRestorePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pendingRestoreUri = uri.toString()
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            vm.consumeSnackbar()
        }
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: AppRoute.HOME.route

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                AppRoute.entries.forEach { item ->
                    NavigationBarItem(
                        selected = currentRoute == item.route,
                        onClick = { navigateTo(item.route) },
                        icon = { Icon(item.icon, contentDescription = stringResource(item.labelRes)) },
                        label = { Text(stringResource(item.labelRes)) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppRoute.HOME.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(AppRoute.HOME.route) {
                HomeScreen(
                    stats = statistics,
                    decks = decks,
                    preferences = preferences,
                    onQuickStudy = { mode ->
                        vm.startStudySession(
                            deckId = null,
                            deckName = if (mode == StudyMode.SPACED_REPETITION) "Due Cards" else "All Cards",
                            requestedMode = mode
                        )
                        navigateTo(AppRoute.STUDY.route)
                    },
                    onStudyDeck = { deck ->
                        val mode = if (preferences.spacedRepetitionEnabled) {
                            deck.studyModeOverride ?: preferences.defaultStudyMode
                        } else StudyMode.NORMAL
                        vm.startStudySession(
                            deckId = deck.id,
                            deckName = deck.fullPath,
                            requestedMode = mode,
                            shuffle = deck.shuffleCards,
                            sessionLimit = deck.sessionCardLimit
                        )
                        navigateTo(AppRoute.STUDY.route)
                    },
                    onPickApkg = { apkgPicker.launch(arrayOf("*/*")) }
                )
            }

            composable(AppRoute.DECKS.route) {
                DecksScreen(
                    decks = decks,
                    cards = cards,
                    searchQuery = searchQuery,
                    onSearchQueryChange = vm::updateSearchQuery,
                    onPickApkg = { apkgPicker.launch(arrayOf("*/*")) },
                    onCreateDeck = vm::createDeck,
                    onRenameDeck = vm::renameDeck,
                    onDeleteDeck = vm::deleteDeck,
                    onDuplicateDeck = vm::duplicateDeck,
                    onUpdateDeckSettings = vm::updateDeckSettings,
                    onCreateCard = vm::createCard,
                    onUpdateCard = vm::updateCard,
                    onDeleteCard = vm::deleteCard,
                    onMoveCard = vm::moveCard,
                    onStudyDeck = { deck ->
                        val mode = if (preferences.spacedRepetitionEnabled) {
                            deck.studyModeOverride ?: preferences.defaultStudyMode
                        } else StudyMode.NORMAL
                        vm.startStudySession(
                            deckId = deck.id,
                            deckName = deck.fullPath,
                            requestedMode = mode,
                            shuffle = deck.shuffleCards,
                            sessionLimit = deck.sessionCardLimit
                        )
                        navigateTo(AppRoute.STUDY.route)
                    }
                )
            }

            composable(AppRoute.STUDY.route) {
                StudyScreen(
                    session = studySession,
                    decks = decks,
                    preferences = preferences,
                    onStartDeckSession = { dId, dName, mode, shuf ->
                        vm.startStudySession(dId, dName, mode, shuf)
                    },
                    onRevealAnswer = vm::revealAnswer,
                    onNavigateCard = vm::navigateCard,
                    onRateSr = vm::rateSpacedRepetitionCard,
                    onMarkNormal = vm::markNormalStudyCard,
                    onSwitchMode = vm::switchStudyModeInSession,
                    onRestartSession = vm::restartStudySession
                )
            }

            composable(AppRoute.STATS.route) {
                StatisticsScreen(stats = statistics)
            }

            composable(AppRoute.SETTINGS.route) {
                SettingsScreen(
                    preferences = preferences,
                    onPickApkg = { apkgPicker.launch(arrayOf("*/*")) },
                    onSetTheme = vm::setThemePreference,
                    onSetSpacedRepetitionEnabled = vm::setSpacedRepetitionEnabled,
                    onSetDefaultMode = vm::setDefaultStudyMode,
                    onSetTextScale = vm::setCardTextScale,
                    onSetAnimations = vm::setAnimationsEnabled,
                    onSetReminders = vm::setRemindersEnabled,
                    onExportBackup = { backupExportPicker.launch("memodeck_backup.json") },
                    onRestoreBackup = { backupRestorePicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    onClearAllData = vm::clearAllData
                )
            }
        }
    }

    if (importState.isImporting || importState.lastReport != null) {
        AlertDialog(
            onDismissRequest = { if (!importState.isImporting) vm.clearImportReport() },
            title = {
                Text(
                    when {
                        importState.isImporting -> "Importing Anki Package..."
                        importState.lastReport?.success == true -> "Import Complete"
                        else -> "Import Failed"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (importState.isImporting) {
                        LinearProgressIndicator(
                            progress = { importState.progress },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        )
                        Text(importState.statusText, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        val rep = importState.lastReport!!
                        Text(rep.message, style = MaterialTheme.typography.bodyMedium)
                        if (rep.success) {
                            Text(
                                "New Decks: ${rep.decksImported}\nCards Imported: ${rep.cardsImported}\nDuplicates Skipped: ${rep.duplicatesSkipped}\nMedia Extracted: ${rep.mediaExtracted}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (rep.warnings.isNotEmpty()) {
                            Text(
                                "Warnings:\n" + rep.warnings.joinToString("\n"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (!importState.isImporting) {
                    TextButton(onClick = vm::clearImportReport) { Text("Done") }
                }
            }
        )
    }

    pendingRestoreUri?.let { uriStr ->
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            title = { Text("Restore Backup") },
            text = { Text("Replace existing local decks and progress, or merge with current data?") },
            confirmButton = {
                TextButton(onClick = {
                    vm.restoreBackup(android.net.Uri.parse(uriStr), replaceExisting = true)
                    pendingRestoreUri = null
                }) { Text("Replace") }
            },
            dismissButton = {
                TextButton(onClick = {
                    vm.restoreBackup(android.net.Uri.parse(uriStr), replaceExisting = false)
                    pendingRestoreUri = null
                }) { Text("Merge") }
            }
        )
    }
}
