package com.kalorisparare.app

import android.app.Application
import androidx.room.Room
import androidx.room.RoomDatabase
import com.kalorisparare.app.data.AppDatabase
import com.kalorisparare.app.data.OpenFoodFacts
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.data.SettingsStore
import com.kalorisparare.app.data.SwedishFoods

class CalorieApp : Application() {
    val repository: Repository by lazy {
        val database = Room.databaseBuilder(this, AppDatabase::class.java, "diary.db")
            // Writes every change to storage at once. The default mode can lose the latest entries if the phone
            // is cut off, for example when the battery dies.
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .build()
        Repository(
            database.diary(),
            SettingsStore(this),
            SwedishFoods { assets.open("livsmedel.tsv") },
            OpenFoodFacts(),
        )
    }
}
