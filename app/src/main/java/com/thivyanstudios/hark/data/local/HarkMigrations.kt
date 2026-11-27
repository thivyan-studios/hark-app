package com.thivyanstudios.hark.data.local

import androidx.room.migration.Migration

/**
 * Steps that upgrade an existing History database to a newer layout, keeping everyone's saved
 * transcripts. Each one moves the database up a single version (1 → 2, 2 → 3...), and Room
 * runs them in order for people who skipped updates.
 *
 * None yet: the database is still at version 1.
 *
 * Adding one, for example a new "title" column in version 2:
 *
 *     val MIGRATION_1_2 = object : Migration(1, 2) {
 *         override fun migrate(db: SupportSQLiteDatabase) {
 *             db.execSQL("ALTER TABLE transcriptions ADD COLUMN title TEXT")
 *         }
 *     }
 *
 * then list it in [ALL]. For simple changes like adding a column, Room can also generate the
 * migration itself: add `autoMigrations = [AutoMigration(from = 1, to = 2)]` to @Database
 * in HarkDatabase instead.
 */
object HarkMigrations {
    val ALL: Array<Migration> = arrayOf()
}
