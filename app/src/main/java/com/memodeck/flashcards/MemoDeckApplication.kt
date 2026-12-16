package com.memodeck.flashcards

import android.app.Application
import com.memodeck.flashcards.data.db.MemoDeckDatabase
import com.memodeck.flashcards.data.prefs.PreferencesManager
import com.memodeck.flashcards.data.repository.FlashcardRepository

class MemoDeckApplication : Application() {
    val database: MemoDeckDatabase by lazy { MemoDeckDatabase.getInstance(this) }
    val preferencesManager: PreferencesManager by lazy { PreferencesManager(this) }
    val repository: FlashcardRepository by lazy {
        FlashcardRepository(
            context = this,
            deckDao = database.deckDao(),
            noteDao = database.noteDao(),
            cardDao = database.cardDao(),
            reviewLogDao = database.reviewLogDao(),
            transactionDao = database.transactionDao()
        )
    }
}
