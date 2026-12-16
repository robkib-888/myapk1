package com.memodeck.flashcards.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.memodeck.flashcards.data.prefs.PreferencesManager
import com.memodeck.flashcards.data.repository.FlashcardRepository
import com.memodeck.flashcards.model.CardNoteType
import com.memodeck.flashcards.model.DeckUiModel
import com.memodeck.flashcards.model.FlashcardWithDeck
import com.memodeck.flashcards.model.ImportReport
import com.memodeck.flashcards.model.ReviewRating
import com.memodeck.flashcards.model.StudyMode
import com.memodeck.flashcards.model.StudyStatistics
import com.memodeck.flashcards.model.ThemePreference
import com.memodeck.flashcards.model.UserPreferencesState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StudySessionUiState(
    val activeDeckId: Long? = null,
    val activeDeckName: String = "All Due Cards",
    val mode: StudyMode = StudyMode.SPACED_REPETITION,
    val queue: List<FlashcardWithDeck> = emptyList(),
    val currentIndex: Int = 0,
    val isAnswerRevealed: Boolean = false,
    val sessionReviewedCount: Int = 0,
    val knownCount: Int = 0,
    val unknownCount: Int = 0,
    val shuffleEnabled: Boolean = false,
    val sessionLimit: Int = 0,
    val isFinished: Boolean = false
)

data class ImportUiState(
    val isImporting: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "",
    val lastReport: ImportReport? = null
)

class MemoDeckViewModel(
    private val repository: FlashcardRepository,
    private val prefs: PreferencesManager
) : ViewModel() {

    val preferences: StateFlow<UserPreferencesState> = prefs.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferencesState())

    val decks: StateFlow<List<DeckUiModel>> = repository.observeDeckUiModels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val statistics: StateFlow<StudyStatistics> = prefs.preferencesFlow
        .flatMapLatest { pref -> repository.observeStatistics(pref.currentStreak) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StudyStatistics())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _allCards = MutableStateFlow<List<FlashcardWithDeck>>(emptyList())
    val filteredCards: StateFlow<List<FlashcardWithDeck>> = combine(_allCards, _searchQuery) { cards, q ->
        val query = q.trim().lowercase()
        if (query.isEmpty()) cards
        else cards.filter {
            it.frontHtml.lowercase().contains(query) ||
                it.backHtml.lowercase().contains(query) ||
                it.tags.lowercase().contains(query) ||
                it.deckName.lowercase().contains(query)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _studySession = MutableStateFlow(StudySessionUiState())
    val studySession: StateFlow<StudySessionUiState> = _studySession.asStateFlow()

    private val _importState = MutableStateFlow(ImportUiState())
    val importState: StateFlow<ImportUiState> = _importState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        refreshCards()
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun refreshCards() {
        viewModelScope.launch {
            _allCards.value = repository.getAllCardsWithDecks()
        }
    }

    fun createDeck(name: String, parentId: Long? = null) {
        viewModelScope.launch {
            runCatching {
                repository.createDeck(name, parentId)
                _snackbarMessage.value = "Deck created."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Could not create deck."
            }
        }
    }

    fun renameDeck(deckId: Long, newName: String) {
        viewModelScope.launch {
            repository.renameDeck(deckId, newName)
            refreshCards()
            _snackbarMessage.value = "Deck renamed."
        }
    }

    fun deleteDeck(deckId: Long) {
        viewModelScope.launch {
            repository.deleteDeck(deckId)
            refreshCards()
            _snackbarMessage.value = "Deck deleted."
        }
    }

    fun duplicateDeck(deckId: Long) {
        viewModelScope.launch {
            repository.duplicateDeck(deckId)
            refreshCards()
            _snackbarMessage.value = "Deck duplicated."
        }
    }

    fun updateDeckSettings(
        deckId: Long,
        modeOverride: StudyMode?,
        newLimit: Int,
        reviewLimit: Int,
        shuffle: Boolean,
        sessionLimit: Int
    ) {
        viewModelScope.launch {
            repository.updateDeckSettings(deckId, modeOverride, newLimit, reviewLimit, shuffle, sessionLimit)
            _snackbarMessage.value = "Deck settings saved."
        }
    }

    fun createCard(
        deckId: Long,
        front: String,
        back: String,
        tags: String,
        noteType: CardNoteType,
        imageUri: Uri?
    ) {
        viewModelScope.launch {
            runCatching {
                val savedMedia = imageUri?.let { repository.copyMediaToAppStorage(it) }
                repository.createFlashcard(deckId, front, back, tags, noteType, savedMedia)
                refreshCards()
                _snackbarMessage.value = "Flashcard saved."
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Failed to save flashcard."
            }
        }
    }

    fun updateCard(cardId: Long, front: String, back: String, tags: String) {
        viewModelScope.launch {
            repository.updateFlashcard(cardId, front, back, tags)
            refreshCards()
            _snackbarMessage.value = "Flashcard updated."
        }
    }

    fun deleteCard(cardId: Long) {
        viewModelScope.launch {
            repository.deleteFlashcard(cardId)
            refreshCards()
            _snackbarMessage.value = "Flashcard deleted."
        }
    }

    fun moveCard(cardId: Long, targetDeckId: Long) {
        viewModelScope.launch {
            repository.moveCardToDeck(cardId, targetDeckId)
            refreshCards()
            _snackbarMessage.value = "Card moved."
        }
    }

    fun startStudySession(
        deckId: Long? = null,
        deckName: String = "All Due Cards",
        requestedMode: StudyMode? = null,
        shuffle: Boolean? = null,
        sessionLimit: Int? = null
    ) {
        viewModelScope.launch {
            val pref = preferences.value
            val deckModel = decks.value.find { it.id == deckId }
            val chosenMode = if (!pref.spacedRepetitionEnabled) {
                StudyMode.NORMAL
            } else {
                requestedMode
                    ?: deckModel?.studyModeOverride
                    ?: pref.defaultStudyMode
            }
            val effectiveShuffle = shuffle ?: (deckModel?.shuffleCards ?: false)
            val effectiveLimit = sessionLimit ?: (deckModel?.sessionCardLimit ?: 0)

            val queue = repository.buildStudyQueue(
                deckId = deckId,
                mode = chosenMode,
                shuffle = effectiveShuffle,
                sessionLimit = effectiveLimit,
                defaultNewLimit = pref.defaultNewCardLimit,
                defaultReviewLimit = pref.defaultReviewLimit
            )

            _studySession.value = StudySessionUiState(
                activeDeckId = deckId,
                activeDeckName = deckName,
                mode = chosenMode,
                queue = queue,
                currentIndex = 0,
                isAnswerRevealed = false,
                sessionReviewedCount = 0,
                knownCount = 0,
                unknownCount = 0,
                shuffleEnabled = effectiveShuffle,
                sessionLimit = effectiveLimit,
                isFinished = queue.isEmpty()
            )
        }
    }

    fun revealAnswer() {
        _studySession.update { it.copy(isAnswerRevealed = true) }
    }

    fun navigateCard(delta: Int) {
        _studySession.update { state ->
            if (state.queue.isEmpty()) return@update state
            val nextIdx = (state.currentIndex + delta).coerceIn(0, state.queue.lastIndex)
            state.copy(currentIndex = nextIdx, isAnswerRevealed = false)
        }
    }

    fun rateSpacedRepetitionCard(rating: ReviewRating) {
        viewModelScope.launch {
            val state = _studySession.value
            val currentCard = state.queue.getOrNull(state.currentIndex) ?: return@launch

            repository.recordSpacedRepetitionReview(currentCard.cardId, rating)
            prefs.recordStudyActivityToday(FlashcardRepository.currentDayEpoch())

            val updatedQueue = state.queue.toMutableList()
            if (rating == ReviewRating.AGAIN) {
                val removed = updatedQueue.removeAt(state.currentIndex)
                val insertPos = (state.currentIndex + 2).coerceAtMost(updatedQueue.size)
                updatedQueue.add(insertPos, removed)
                _studySession.update {
                    it.copy(
                        queue = updatedQueue,
                        currentIndex = state.currentIndex.coerceAtMost(updatedQueue.lastIndex),
                        isAnswerRevealed = false,
                        sessionReviewedCount = it.sessionReviewedCount + 1,
                        isFinished = updatedQueue.isEmpty()
                    )
                }
            } else {
                val nextIndex = state.currentIndex + 1
                _studySession.update {
                    it.copy(
                        currentIndex = nextIndex,
                        isAnswerRevealed = false,
                        sessionReviewedCount = it.sessionReviewedCount + 1,
                        isFinished = nextIndex >= it.queue.size
                    )
                }
            }
            refreshCards()
        }
    }

    fun markNormalStudyCard(known: Boolean) {
        viewModelScope.launch {
            val state = _studySession.value
            val currentCard = state.queue.getOrNull(state.currentIndex) ?: return@launch

            repository.recordNormalStudyMark(currentCard.cardId, known)
            prefs.recordStudyActivityToday(FlashcardRepository.currentDayEpoch())

            val nextIndex = state.currentIndex + 1
            _studySession.update {
                it.copy(
                    currentIndex = nextIndex,
                    isAnswerRevealed = false,
                    sessionReviewedCount = it.sessionReviewedCount + 1,
                    knownCount = if (known) it.knownCount + 1 else it.knownCount,
                    unknownCount = if (!known) it.unknownCount + 1 else it.unknownCount,
                    isFinished = nextIndex >= it.queue.size
                )
            }
            refreshCards()
        }
    }

    fun switchStudyModeInSession(targetMode: StudyMode) {
        val current = _studySession.value
        val allowedMode = if (!preferences.value.spacedRepetitionEnabled) StudyMode.NORMAL else targetMode
        startStudySession(
            deckId = current.activeDeckId,
            deckName = current.activeDeckName,
            requestedMode = allowedMode,
            shuffle = current.shuffleEnabled,
            sessionLimit = current.sessionLimit
        )
    }

    fun restartStudySession() {
        val current = _studySession.value
        startStudySession(
            deckId = current.activeDeckId,
            deckName = current.activeDeckName,
            requestedMode = current.mode,
            shuffle = current.shuffleEnabled,
            sessionLimit = current.sessionLimit
        )
    }

    fun importApkg(uri: Uri) {
        viewModelScope.launch {
            _importState.value = ImportUiState(
                isImporting = true,
                progress = 0.05f,
                statusText = "Starting import...",
                lastReport = null
            )
            val report = repository.importApkgFromUri(uri) { progress, status ->
                _importState.update { it.copy(progress = progress, statusText = status) }
            }
            _importState.value = ImportUiState(
                isImporting = false,
                progress = if (report.success) 1f else 0f,
                statusText = report.message,
                lastReport = report
            )
            if (report.success) {
                refreshCards()
            }
        }
    }

    fun clearImportReport() {
        _importState.value = ImportUiState()
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            repository.exportBackupJsonToUri(uri).fold(
                onSuccess = { _snackbarMessage.value = it },
                onFailure = { _snackbarMessage.value = "Backup failed: ${it.message}" }
            )
        }
    }

    fun restoreBackup(uri: Uri, replaceExisting: Boolean) {
        viewModelScope.launch {
            repository.restoreBackupJsonFromUri(uri, replaceExisting).fold(
                onSuccess = {
                    refreshCards()
                    _snackbarMessage.value = it
                },
                onFailure = { _snackbarMessage.value = "Restore failed: ${it.message}" }
            )
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            repository.clearAllUserData()
            refreshCards()
            _snackbarMessage.value = "All local deck data cleared."
        }
    }

    fun setThemePreference(theme: ThemePreference) = viewModelScope.launch { prefs.setThemePreference(theme) }
    fun setSpacedRepetitionEnabled(enabled: Boolean) = viewModelScope.launch { prefs.setSpacedRepetitionEnabled(enabled) }
    fun setDefaultStudyMode(mode: StudyMode) = viewModelScope.launch { prefs.setDefaultStudyMode(mode) }
    fun setDefaultNewCardLimit(limit: Int) = viewModelScope.launch { prefs.setDefaultNewCardLimit(limit) }
    fun setDefaultReviewLimit(limit: Int) = viewModelScope.launch { prefs.setDefaultReviewLimit(limit) }
    fun setCardTextScale(scale: Float) = viewModelScope.launch { prefs.setCardTextScale(scale) }
    fun setAnimationsEnabled(enabled: Boolean) = viewModelScope.launch { prefs.setAnimationsEnabled(enabled) }
    fun setRemindersEnabled(enabled: Boolean) = viewModelScope.launch { prefs.setRemindersEnabled(enabled) }
    fun setReminderTime(hour: Int, minute: Int) = viewModelScope.launch { prefs.setReminderTime(hour, minute) }

    class Factory(
        private val repository: FlashcardRepository,
        private val prefs: PreferencesManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(MemoDeckViewModel::class.java)) {
                return MemoDeckViewModel(repository, prefs) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
