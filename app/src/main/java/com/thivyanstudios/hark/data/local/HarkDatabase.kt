package com.thivyanstudios.hark.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * The History database.
 *
 * Changing an entity (adding a field to [TranscriptionEntity], a new table...) changes the
 * database's layout. When you do:
 *  1. bump [version] by one,
 *  2. add a Migration for it in [HarkMigrations] (Room can write simple ones for you with
 *     AutoMigration, see the notes there),
 *  3. build, and commit the new file Room writes to app/schemas/.
 * Without a migration, people updating the app would crash on launch.
 */
@Database(entities = [TranscriptionEntity::class], version = 1, exportSchema = true)
abstract class HarkDatabase : RoomDatabase() {
    abstract fun transcriptionDao(): TranscriptionDao
}
