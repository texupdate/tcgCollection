package com.texupdate.tcgcollection.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [CollectionEntity::class, CardEntity::class, PokemonSetEntity::class, PokemonCardEntity::class],
    version = 3,
    exportSchema = false
)
abstract class TcgDatabase : RoomDatabase() {
    abstract fun tcgDao(): TcgDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `pokemon_sets` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `release_date` TEXT NOT NULL, `series` TEXT, `total_cards` INTEGER NOT NULL, `logo_url` TEXT, PRIMARY KEY(`id`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `pokemon_cards` (`id` TEXT NOT NULL, `set_id` TEXT NOT NULL, `local_id` TEXT NOT NULL, `name` TEXT NOT NULL, `image_url` TEXT, `position` INTEGER NOT NULL, `quantity` INTEGER NOT NULL, `notes` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`set_id`) REFERENCES `pokemon_sets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pokemon_cards_set_id` ON `pokemon_cards` (`set_id`)")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE pokemon_cards ADD COLUMN purchase_price REAL")
                db.execSQL("ALTER TABLE pokemon_cards ADD COLUMN current_value REAL")
            }
        }
        @Volatile
        private var INSTANCE: TcgDatabase? = null

        fun getInstance(context: Context): TcgDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    TcgDatabase::class.java,
                    "tcg_collection.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
