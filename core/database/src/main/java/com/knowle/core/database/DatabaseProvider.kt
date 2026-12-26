package com.knowle.core.database

import android.content.Context
import androidx.room.Room

object DatabaseProvider {
    @Volatile private var instance: KnowleDatabase? = null

    fun get(context: Context): KnowleDatabase =
        instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                KnowleDatabase::class.java,
                "knowle.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build().also { instance = it }
        }
}
