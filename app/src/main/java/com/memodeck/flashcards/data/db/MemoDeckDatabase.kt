package com.memodeck.flashcards.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DeckEntity::class,
        NoteEntity::class,
        CardEntity::class,
        ReviewLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MemoDeckDatabase : RoomDatabase() {
    abstract fun deckDao(): DeckDao
    abstract fun noteDao(): NoteDao
    abstract fun cardDao(): CardDao
    abstract fun reviewLogDao(): ReviewLogDao
    abstract fun transactionDao(): AppTransactionDao

    companion object {
        const val DB_NAME = "memodeck_database.db"

        @Volatile
        private var INSTANCE: MemoDeckDatabase? = null

        fun getInstance(context: Context): MemoDeckDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MemoDeckDatabase::class.java,
                    DB_NAME
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
