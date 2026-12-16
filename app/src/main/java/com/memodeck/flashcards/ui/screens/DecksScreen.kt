package com.memodeck.flashcards.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.memodeck.flashcards.model.CardNoteType
import com.memodeck.flashcards.model.DeckUiModel
import com.memodeck.flashcards.model.FlashcardWithDeck
import com.memodeck.flashcards.model.StudyMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DecksScreen(
    decks: List<DeckUiModel>,
    cards: List<FlashcardWithDeck>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onPickApkg: () -> Unit,
    onCreateDeck: (String, Long?) -> Unit,
    onRenameDeck: (Long, String) -> Unit,
    onDeleteDeck: (Long) -> Unit,
    onDuplicateDeck: (Long) -> Unit,
    onUpdateDeckSettings: (Long, StudyMode?, Int, Int, Boolean, Int) -> Unit,
    onCreateCard: (Long, String, String, String, CardNoteType, Uri?) -> Unit,
    onUpdateCard: (Long, String, String, String) -> Unit,
    onDeleteCard: (Long) -> Unit,
    onMoveCard: (Long, Long) -> Unit,
    onStudyDeck: (DeckUiModel) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateDeckDialog by remember { mutableStateOf(false) }
    var showCreateCardDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DeckUiModel?>(null) }
    var settingsTarget by remember { mutableStateOf<DeckUiModel?>(null) }
    var editCardTarget by remember { mutableStateOf<FlashcardWithDeck?>(null) }

    val filteredDecks = remember(decks, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) decks else decks.filter { it.fullPath.lowercase().contains(q) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Decks & Cards", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onPickApkg) {
                        Icon(Icons.Default.FileOpen, contentDescription = "Import .apkg")
                    }
                    IconButton(onClick = { showCreateCardDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "New Flashcard")
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(onClick = { showCreateDeckDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Create Deck")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text("Decks (${filteredDecks.size})") }
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { Text("Cards (${cards.size})") }
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Search decks, cards, or tags...") }
            )

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredDecks, key = { it.id }) { deck ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            deck.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (deck.depth > 0) {
                                            Text(
                                                deck.fullPath,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            "New: ${deck.newCount} • Learn: ${deck.learningCount} • Due: ${deck.dueTodayCount} • Total: ${deck.totalCards}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Button(
                                        onClick = { onStudyDeck(deck) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Study")
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(onClick = { settingsTarget = deck }) {
                                        Icon(Icons.Default.Settings, contentDescription = "Deck Settings")
                                    }
                                    IconButton(onClick = { renameTarget = deck }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Rename Deck")
                                    }
                                    IconButton(onClick = { onDuplicateDeck(deck.id) }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate Deck")
                                    }
                                    IconButton(onClick = { onDeleteDeck(deck.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Deck")
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(cards, key = { it.cardId }) { card ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    card.deckName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    card.frontHtml,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    card.backHtml,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (card.tags.isNotBlank()) {
                                    Text(
                                        "Tags: ${card.tags}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                    IconButton(onClick = { editCardTarget = card }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit Card")
                                    }
                                    IconButton(onClick = { onDeleteCard(card.cardId) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Card")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDeckDialog) {
        CreateDeckDialog(
            decks = decks,
            onDismiss = { showCreateDeckDialog = false },
            onConfirm = { name, parentId ->
                onCreateDeck(name, parentId)
                showCreateDeckDialog = false
            }
        )
    }

    renameTarget?.let { target ->
        var nameInput by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Deck") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    singleLine = true,
                    label = { Text("Deck Name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameDeck(target.id, nameInput)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    settingsTarget?.let { target ->
        DeckSettingsDialog(
            deck = target,
            onDismiss = { settingsTarget = null },
            onSave = { mode, newLim, revLim, shuf, sessLim ->
                onUpdateDeckSettings(target.id, mode, newLim, revLim, shuf, sessLim)
                settingsTarget = null
            }
        )
    }

    if (showCreateCardDialog) {
        CardEditorDialog(
            title = "Create Flashcard",
            decks = decks,
            initialDeckId = decks.firstOrNull()?.id,
            allowTypeAndImage = true,
            initialFront = "",
            initialBack = "",
            initialTags = "",
            onDismiss = { showCreateCardDialog = false },
            onSave = { deckId, front, back, tags, type, imgUri ->
                if (deckId != null) {
                    onCreateCard(deckId, front, back, tags, type, imgUri)
                }
                showCreateCardDialog = false
            }
        )
    }

    editCardTarget?.let { card ->
        CardEditorDialog(
            title = "Edit Flashcard",
            decks = decks,
            initialDeckId = card.deckId,
            allowTypeAndImage = false,
            initialFront = card.frontHtml,
            initialBack = card.backHtml,
            initialTags = card.tags,
            onDismiss = { editCardTarget = null },
            onSave = { deckId, front, back, tags, _, _ ->
                onUpdateCard(card.cardId, front, back, tags)
                if (deckId != null && deckId != card.deckId) {
                    onMoveCard(card.cardId, deckId)
                }
                editCardTarget = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateDeckDialog(
    decks: List<DeckUiModel>,
    onDismiss: () -> Unit,
    onConfirm: (String, Long?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var selectedParent by remember { mutableStateOf<DeckUiModel?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Deck") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Deck or Subdeck Name") }
                )
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                    OutlinedTextField(
                        value = selectedParent?.fullPath ?: "Top-level Deck",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Parent Deck (Optional)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Top-level Deck") },
                            onClick = {
                                selectedParent = null
                                expanded = false
                            }
                        )
                        decks.forEach { d ->
                            DropdownMenuItem(
                                text = { Text(d.fullPath) },
                                onClick = {
                                    selectedParent = d
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, selectedParent?.id) }) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeckSettingsDialog(
    deck: DeckUiModel,
    onDismiss: () -> Unit,
    onSave: (StudyMode?, Int, Int, Boolean, Int) -> Unit
) {
    var modeOverride by remember { mutableStateOf(deck.studyModeOverride) }
    var newLimit by remember { mutableStateOf(deck.newCardLimit.toString()) }
    var reviewLimit by remember { mutableStateOf(deck.reviewLimit.toString()) }
    var shuffle by remember { mutableStateOf(deck.shuffleCards) }
    var sessionLimit by remember { mutableStateOf(deck.sessionCardLimit.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Deck Settings: ${deck.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Study Mode Override", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = modeOverride == null,
                        onClick = { modeOverride = null },
                        label = { Text("Default") }
                    )
                    FilterChip(
                        selected = modeOverride == StudyMode.SPACED_REPETITION,
                        onClick = { modeOverride = StudyMode.SPACED_REPETITION },
                        label = { Text("SR") }
                    )
                    FilterChip(
                        selected = modeOverride == StudyMode.NORMAL,
                        onClick = { modeOverride = StudyMode.NORMAL },
                        label = { Text("Normal") }
                    )
                }
                OutlinedTextField(
                    value = newLimit,
                    onValueChange = { newLimit = it.filter { ch -> ch.isDigit() } },
                    singleLine = true,
                    label = { Text("Daily New Card Limit") }
                )
                OutlinedTextField(
                    value = reviewLimit,
                    onValueChange = { reviewLimit = it.filter { ch -> ch.isDigit() } },
                    singleLine = true,
                    label = { Text("Daily Review Limit") }
                )
                OutlinedTextField(
                    value = sessionLimit,
                    onValueChange = { sessionLimit = it.filter { ch -> ch.isDigit() } },
                    singleLine = true,
                    label = { Text("Session Card Limit (0 = All)") }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Shuffle Cards")
                    Switch(checked = shuffle, onCheckedChange = { shuffle = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    modeOverride,
                    newLimit.toIntOrNull() ?: deck.newCardLimit,
                    reviewLimit.toIntOrNull() ?: deck.reviewLimit,
                    shuffle,
                    sessionLimit.toIntOrNull() ?: deck.sessionCardLimit
                )
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardEditorDialog(
    title: String,
    decks: List<DeckUiModel>,
    initialDeckId: Long?,
    allowTypeAndImage: Boolean,
    initialFront: String,
    initialBack: String,
    initialTags: String,
    onDismiss: () -> Unit,
    onSave: (Long?, String, String, String, CardNoteType, Uri?) -> Unit
) {
    var front by remember { mutableStateOf(initialFront) }
    var back by remember { mutableStateOf(initialBack) }
    var tags by remember { mutableStateOf(initialTags) }
    var noteType by remember { mutableStateOf(CardNoteType.BASIC) }
    var selectedDeckId by remember { mutableStateOf(initialDeckId ?: decks.firstOrNull()?.id) }
    var deckDropdownOpen by remember { mutableStateOf(false) }
    var pickedImageUri by remember { mutableStateOf<Uri?>(null) }
    var previewMode by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri -> pickedImageUri = uri }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title)
                FilterChip(
                    selected = previewMode,
                    onClick = { previewMode = !previewMode },
                    label = { Text(if (previewMode) "Edit" else "Preview") }
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExposedDropdownMenuBox(
                    expanded = deckDropdownOpen,
                    onExpandedChange = { deckDropdownOpen = !deckDropdownOpen }
                ) {
                    val currentDeckName = decks.find { it.id == selectedDeckId }?.fullPath ?: "Select Deck"
                    OutlinedTextField(
                        value = currentDeckName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Deck") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = deckDropdownOpen) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = deckDropdownOpen,
                        onDismissRequest = { deckDropdownOpen = false }
                    ) {
                        decks.forEach { d ->
                            DropdownMenuItem(
                                text = { Text(d.fullPath) },
                                onClick = {
                                    selectedDeckId = d.id
                                    deckDropdownOpen = false
                                }
                            )
                        }
                    }
                }

                if (allowTypeAndImage) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CardNoteType.entries.forEach { type ->
                            FilterChip(
                                selected = noteType == type,
                                onClick = { noteType = type },
                                label = { Text(type.label.substringBefore(" ")) }
                            )
                        }
                    }
                }

                if (previewMode) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Front Preview:", style = MaterialTheme.typography.labelSmall)
                            Text(front.ifBlank { "(Empty)" }, fontWeight = FontWeight.SemiBold)
                            Text("Back Preview:", style = MaterialTheme.typography.labelSmall)
                            Text(back.ifBlank { "(Empty)" })
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = front,
                        onValueChange = { front = it },
                        label = { Text(if (noteType == CardNoteType.CLOZE) "Cloze Text (e.g. {{c1::Paris}} is France's capital)" else "Front (Question)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = back,
                        onValueChange = { back = it },
                        label = { Text("Back (Answer / Extra)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = tags,
                        onValueChange = { tags = it },
                        singleLine = true,
                        label = { Text("Tags (space or comma separated)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (allowTypeAndImage) {
                        OutlinedButton(onClick = { imagePicker.launch("image/*") }) {
                            Icon(Icons.Default.Image, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (pickedImageUri != null) "Image Selected" else "Attach Image")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(selectedDeckId, front, back, tags, noteType, pickedImageUri)
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
