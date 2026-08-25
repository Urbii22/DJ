package com.diego.dj.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

internal object DjDatabaseMigrations {
    /** Schema 2 adds prepared stem set persistence (M08). Non-destructive by contract. */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `prepared_sets` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `track_id` INTEGER NOT NULL,
                    `source_hash` TEXT NOT NULL,
                    `pipeline_id` TEXT NOT NULL,
                    `state` TEXT NOT NULL,
                    `sample_rate` INTEGER NOT NULL,
                    `channels` INTEGER NOT NULL,
                    `frame_count` INTEGER NOT NULL,
                    `directory` TEXT NOT NULL,
                    `created_at_ms` INTEGER NOT NULL,
                    `updated_at_ms` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_prepared_sets_source_hash_pipeline_id` " +
                    "ON `prepared_sets` (`source_hash`, `pipeline_id`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_prepared_sets_track_id` " +
                    "ON `prepared_sets` (`track_id`)",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `prepared_assets` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `set_id` INTEGER NOT NULL,
                    `stem` TEXT NOT NULL,
                    `relative_path` TEXT NOT NULL,
                    `size_bytes` INTEGER NOT NULL,
                    `checksum` TEXT NOT NULL,
                    FOREIGN KEY(`set_id`) REFERENCES `prepared_sets`(`id`)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_prepared_assets_set_id_stem` " +
                    "ON `prepared_assets` (`set_id`, `stem`)",
            )
        }
    }

    /** Schema 3 adds persisted tempo analysis (M10 baseline). Non-destructive by contract. */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `track_analysis` (
                    `track_id` INTEGER PRIMARY KEY NOT NULL,
                    `state` TEXT NOT NULL,
                    `bpm` REAL,
                    `first_beat_frame` INTEGER,
                    `grid_sample_rate` INTEGER,
                    `confidence` REAL,
                    `beats_per_bar` INTEGER,
                    `grid_origin` TEXT,
                    `source_hash` TEXT,
                    `analysis_version` INTEGER NOT NULL,
                    `grid_version` INTEGER NOT NULL,
                    `analyzed_at_ms` INTEGER NOT NULL,
                    `updated_at_ms` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_track_analysis_source_hash` " +
                    "ON `track_analysis` (`source_hash`)",
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
}
