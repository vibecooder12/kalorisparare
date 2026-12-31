package com.kalorisparare.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.SQLiteConnection
import com.kalorisparare.app.data.AppDatabase
import com.kalorisparare.app.data.OpenFoodFacts
import com.kalorisparare.app.data.AppSettings
import com.kalorisparare.app.data.Repository
import com.kalorisparare.app.data.SettingsStore
import com.kalorisparare.app.data.SwedishFoods
import com.kalorisparare.app.data.WeightsMigration
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.time.LocalDate

class CalorieApp : Application() {
    val repository: Repository by lazy {
        val settings = SettingsStore(this)
        Repository(
            diaryDatabase(this, settings).diary(),
            settings,
            SwedishFoods { assets.open("livsmedel.tsv") },
            OpenFoodFacts(),
            feverTest = AppSettings(this).feverTest,
            counting = AppSettings(this).counting,
        )
    }
}

/**
 * The diary in the database file [name].
 *
 * Version 0.2.0 kept the user's weight in [settings]. When a diary of that version is opened, the weight moves into
 * it, and after that it is taken out of the settings: in that order, so that it is always in one of the two.
 */
fun diaryDatabase(
    context: Context,
    settings: SettingsStore,
    name: String = "diary.db",
    today: () -> LocalDate = LocalDate::now,
): AppDatabase =
    Room.databaseBuilder(context, AppDatabase::class.java, name)
        // Writes every change to storage at once. The default mode can lose the latest entries if the phone
        // is cut off, for example when the battery dies.
        .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
        // Room opens the database on a background thread, which may wait for the settings file.
        .addAutoMigrationSpec(WeightsMigration({ runBlocking { settings.legacyWeightKg() } }, today))
        .addCallback(object : RoomDatabase.Callback() {
            override fun onOpen(connection: SQLiteConnection) {
                try {
                    runBlocking { settings.forgetLegacyWeight() }
                } catch (_: IOException) {
                    // The settings file can't be written now. Nothing reads the old weight any more, and the next
                    // start tries again.
                }
            }
        })
        .build()
