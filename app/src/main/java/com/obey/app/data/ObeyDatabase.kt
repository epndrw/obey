package com.obey.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.obey.app.data.apps.AppDao
import com.obey.app.data.apps.AppPrefsEntity
import com.obey.app.data.apps.CachedAppEntity

@Database(
    entities = [CachedAppEntity::class, AppPrefsEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class ObeyDatabase : RoomDatabase() {

    abstract fun appDao(): AppDao

    companion object {
        fun create(context: Context): ObeyDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                ObeyDatabase::class.java,
                "obey.db",
            ).build()
    }
}
