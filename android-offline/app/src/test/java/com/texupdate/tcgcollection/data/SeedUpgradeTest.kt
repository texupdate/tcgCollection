package com.texupdate.tcgcollection.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SeedUpgradeTest {
    private lateinit var context: Context
    private lateinit var db: TcgDatabase
    private val dbName = "seed-upgrade-test.db"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(dbName)
        context.getSharedPreferences("test_seed", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After
    fun tearDown() {
        if (::db.isInitialized) db.close()
        context.deleteDatabase(dbName)
    }

    private fun openDatabase() {
        db = Room.databaseBuilder(context, TcgDatabase::class.java, dbName)
            .addMigrations(TcgDatabase.MIGRATION_1_2, TcgDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
    }

    private fun seedBytes(payload: LocalSeedPayload): ByteArray =
        Json.encodeToString(LocalSeedPayload.serializer(), payload).toByteArray(Charsets.UTF_8)

    @Test
    fun migrationAndChangedSeedPreserveLocalDataAndRefreshCatalog() = runBlocking {
        // Simula o banco Room v1 antes da instalação da seed Pokémon.
        context.openOrCreateDatabase(dbName, Context.MODE_PRIVATE, null).use { sql ->
            sql.execSQL("CREATE TABLE collections (id INTEGER NOT NULL PRIMARY KEY, name TEXT NOT NULL, description TEXT, total_cards INTEGER NOT NULL, serie INTEGER NOT NULL, folder_name TEXT NOT NULL, notes TEXT NOT NULL)")
            sql.execSQL("CREATE TABLE cards (id INTEGER NOT NULL PRIMARY KEY, collection_id INTEGER NOT NULL, collection_number INTEGER NOT NULL, name TEXT NOT NULL, tipo_origem TEXT NOT NULL, quantity INTEGER NOT NULL, language TEXT NOT NULL, image_path TEXT, rarity TEXT, set_name TEXT, card_number TEXT, card_type TEXT, `condition` TEXT, notes TEXT, purchase_price REAL, current_value REAL, FOREIGN KEY(collection_id) REFERENCES collections(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
            sql.execSQL("CREATE INDEX index_cards_collection_id ON cards(collection_id)")
            sql.execSQL("INSERT INTO collections VALUES (1,'Nome antigo','Descricao pessoal',1,1,'Pasta pessoal','Nota da colecao')")
            sql.execSQL("INSERT INTO collections VALUES (3,'Somente local',NULL,0,1,'Local','Nota local')")
            sql.execSQL("INSERT INTO cards VALUES (1,1,1,'Nome antigo','Orica',7,'Japones','old.png','Old','Old set','old','Old type','Boa','Nota da carta',12.5,30.0)")
            sql.execSQL("INSERT INTO cards VALUES (4,1,2,'Nulos','Konami',0,'Portugues',NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL)")
            sql.version = 1
        }
        openDatabase()
        val dao = db.tcgDao()
        // Força abertura/migração v1→v2 e simula um inventário Pokémon já existente.
        assertEquals(2, dao.getAllCollections().size)
        dao.upsertPokemonSets(listOf(PokemonSetEntity("p", "Antigo", "2024-01-01", null, 1, null)))
        dao.upsertPokemonCards(listOf(PokemonCardEntity("pc", "p", "01", "Antiga", null, 0, 4, "Nota Pokemon")))

        val payload = LocalSeedPayload(
            collections = listOf(
                SeedCollection(1, "Nome atualizado", "Descricao da seed", 12, 2, "Pasta da seed", "Nota da seed"),
                SeedCollection(2, "Colecao nova", "Inicial", 1, 1, "Nova", "Nota inicial")
            ),
            cards = listOf(
                SeedCard(1, 1, 9, "Carta atualizada", "Konami", 0, "Ingles", "new.png", "Rare",
                    "Novo set", "novo", "Novo tipo", "Ruim", "Nota da seed", 1.0, 2.0),
                SeedCard(2, 2, 1, "Carta nova", quantity = 2, notes = "Nota inicial"),
                SeedCard(4, 1, 2, "Nulos atualizados", condition = "Seed", notes = "Seed",
                    purchasePrice = 9.0, currentValue = 10.0)
            ),
            pokemonSets = listOf(SeedPokemonSet("p", "Pokemon atualizado", "2025-01-01", "Nova", 2, "logo")),
            pokemonCards = listOf(
                SeedPokemonCard("pc", "p", "02", "Pokemon atualizado", "img", 1, 0, "Nota da seed"),
                SeedPokemonCard("pc2", "p", "03", "Pokemon novo", null, 2, 2, "Nota inicial")
            )
        )
        val prefs = context.getSharedPreferences("test_seed", Context.MODE_PRIVATE)
        prefs.edit().putString("seed_sha256", "hash-antigo").commit()
        val repository = SeedRepository(dao)
        val bytes = seedBytes(payload)
        repository.applySeedIfNeeded(bytes, prefs)

        val collections = dao.getAllCollections().associateBy { it.id }
        val oldCollection = collections.getValue(1)
        assertEquals("Nome atualizado", oldCollection.name)
        assertEquals(12, oldCollection.totalCards)
        assertEquals(2, oldCollection.serie)
        assertEquals("Descricao pessoal", oldCollection.description)
        assertEquals("Pasta pessoal", oldCollection.folderName)
        assertEquals("Nota da colecao", oldCollection.notes)
        assertEquals("Nota inicial", collections.getValue(2).notes)
        assertEquals("Nota local", collections.getValue(3).notes)

        val cards = dao.getAllCards().associateBy { it.id }
        val old = cards.getValue(1)
        assertEquals("Carta atualizada", old.name)
        assertEquals(9, old.collectionNumber)
        assertEquals("new.png", old.imagePath)
        assertEquals("Rare", old.rarity)
        assertEquals("Novo set", old.setName)
        assertEquals("novo", old.cardNumber)
        assertEquals("Novo tipo", old.cardType)
        assertEquals(7, old.quantity)
        assertEquals("Orica", old.tipoOrigem)
        assertEquals("Japones", old.language)
        assertEquals("Boa", old.condition)
        assertEquals("Nota da carta", old.notes)
        assertEquals(12.5, old.purchasePrice!!, 0.0)
        assertEquals(30.0, old.currentValue!!, 0.0)
        assertEquals(2, cards.getValue(2).quantity)
        assertEquals("Nota inicial", cards.getValue(2).notes)
        assertNull(cards.getValue(4).condition)
        assertNull(cards.getValue(4).notes)
        assertNull(cards.getValue(4).purchasePrice)
        assertNull(cards.getValue(4).currentValue)

        val pokemon = dao.getPokemonCards().associateBy { it.id }
        assertEquals("Pokemon atualizado", dao.observePokemonSets().first().single().name)
        assertEquals("Pokemon atualizado", pokemon.getValue("pc").name)
        assertEquals("02", pokemon.getValue("pc").localId)
        assertEquals("img", pokemon.getValue("pc").imageUrl)
        assertEquals(4, pokemon.getValue("pc").quantity)
        assertEquals("Nota Pokemon", pokemon.getValue("pc").notes)
        assertEquals(2, pokemon.getValue("pc2").quantity)
        assertNotEquals("hash-antigo", prefs.getString("seed_sha256", null))

        // Mesmo hash não desfaz edições feitas depois do merge.
        dao.incrementCard(1)
        dao.updatePokemonInventory("pc", 5, "Editada")
        repository.applySeedIfNeeded(bytes, prefs)
        assertEquals(8, dao.getAllCards().first { it.id == 1 }.quantity)
        assertEquals("Editada", dao.getPokemonCards().first { it.id == "pc" }.notes)
    }

    @Test
    fun failedPokemonMergeRollsBackBothGamesAndDoesNotSaveHash() = runBlocking {
        openDatabase()
        val dao = db.tcgDao()
        dao.applySeedMerge(
            listOf(CollectionEntity(1, "Antes", null, 1, 1, "Pasta", "Nota")),
            listOf(CardEntity(1, 1, 1, "Antes", "Konami", 4, "Portugues", null, null, null, null, null, null, null, null, null)),
            emptyList(), emptyList()
        )
        val payload = LocalSeedPayload(
            collections = listOf(SeedCollection(1, "Depois")),
            cards = listOf(SeedCard(1, 1, 1, "Depois")),
            pokemonCards = listOf(SeedPokemonCard("orfa", "inexistente", "1", "Carta", null, 0, 0, ""))
        )
        val prefs = context.getSharedPreferences("test_seed", Context.MODE_PRIVATE)
        prefs.edit().putString("seed_sha256", "hash-antigo").commit()
        try {
            SeedRepository(dao).applySeedIfNeeded(seedBytes(payload), prefs)
            fail("A carta órfã deveria falhar")
        } catch (_: android.database.sqlite.SQLiteConstraintException) {
            // A transação só confirma depois de inserir os dois catálogos.
        }
        assertEquals("Antes", dao.getAllCards().single().name)
        assertEquals("Antes", dao.getAllCollections().single().name)
        assertTrue(dao.getPokemonCards().isEmpty())
        assertEquals("hash-antigo", prefs.getString("seed_sha256", null))
    }

    @Test
    fun missingLegacyCollectionsDoNotReplaceExistingPokemonInventory() = runBlocking {
        openDatabase()
        val dao = db.tcgDao()
        dao.upsertPokemonSets(listOf(PokemonSetEntity("p", "Antigo", "2024-01-01", null, 1, null)))
        dao.upsertPokemonCards(listOf(PokemonCardEntity("pc", "p", "1", "Antiga", null, 0, 6, "Local")))
        val payload = LocalSeedPayload(
            collections = emptyList(),
            cards = emptyList(),
            pokemonSets = listOf(SeedPokemonSet("p", "Novo", "2024-01-01", null, 1, null)),
            pokemonCards = listOf(SeedPokemonCard("pc", "p", "1", "Nova", null, 0, 0, "Seed"))
        )
        SeedRepository(dao).applySeedIfNeeded(seedBytes(payload), context.getSharedPreferences("test_seed", 0))
        val card = dao.getPokemonCards().single()
        assertEquals("Nova", card.name)
        assertEquals(6, card.quantity)
        assertEquals("Local", card.notes)
    }

    @Test
    fun shippedAssetUsesRealUpgradePathAndPreservesBothInventories() = runBlocking {
        openDatabase()
        val dao = db.tcgDao()
        dao.applySeedMerge(
            listOf(CollectionEntity(1, "Antiga", "Descricao local", 1, 1, "Pasta local", "Nota local")),
            listOf(CardEntity(1, 1, 1, "Antiga", "Orica", 7, "Japones", null, null, null,
                null, null, "Boa", "Minha nota", 10.0, 20.0)),
            listOf(PokemonSetEntity("2014xy", "Antiga", "2014-01-01", null, 1, null)),
            listOf(PokemonCardEntity("2014xy-1", "2014xy", "1", "Antiga", null, 0, 4, "Minha nota Pokemon"))
        )
        val prefs = context.getSharedPreferences("seed_state", Context.MODE_PRIVATE)
        prefs.edit().putString("seed_sha256", "seed-antiga").commit()

        SeedRepository(dao).ensureSeedLoaded(context)

        val collection = dao.getAllCollections().first { it.id == 1 }
        val card = dao.getAllCards().first { it.id == 1 }
        val pokemon = dao.getPokemonCards().first { it.id == "2014xy-1" }
        assertEquals("AST", collection.name)
        assertEquals("Nota local", collection.notes)
        assertEquals("Descricao local", collection.description)
        assertEquals("Pasta local", collection.folderName)
        assertEquals("The End of Anubis", card.name)
        assertEquals(7, card.quantity)
        assertEquals("Orica", card.tipoOrigem)
        assertEquals("Minha nota", card.notes)
        assertEquals(4, pokemon.quantity)
        assertEquals("Minha nota Pokemon", pokemon.notes)
        assertTrue(dao.getPokemonCards().size > 10000)
        assertNotEquals("seed-antiga", prefs.getString("seed_sha256", null))
    }

    @Test
    fun manualValuesMigrationMergeAndPartialUpdates() = runBlocking {
        openDatabase()
        val dao = db.tcgDao()
        val repository = SeedRepository(dao)
        dao.applySeedMerge(
            listOf(CollectionEntity(1, "C", null, 2, 1, "P", "")),
            listOf(CardEntity(1, 1, 1, "A", "Konami", 3, "PT", null,
                null, null, null, null, null, null, null, null)),
            listOf(PokemonSetEntity("s", "S", "2024-01-01", null, 1, null)),
            listOf(PokemonCardEntity("p", "s", "1", "P", null, 0, 2, "Local"))
        )
        repository.setCardPrices(1, MoneyUpdate.Set("2,345"), MoneyUpdate.Set("1.005"))
        repository.setPokemonPrices("p", MoneyUpdate.Set("0"), MoneyUpdate.Set("4.125"))
        repository.setCardQuantity(1, 2)
        assertEquals(1, repository.incrementPokemon("p"))
        assertEquals(1, repository.decrementPokemon("p"))
        assertEquals(1, repository.setPokemonNotes("p", "Local"))
        assertEquals(BigDecimal("2.02"), repository.observeYugiohCollectionTotal(1).first().totalValue)
        assertEquals(BigDecimal("8.26"), repository.observePokemonSetTotal("s").first().totalValue)
        repository.setPokemonPrices("p", current = MoneyUpdate.Set(null))
        assertEquals(2L, repository.observePokemonTotal().first().unpricedQuantity)
        try {
            repository.setCardPrices(1, MoneyUpdate.Set("5"), MoneyUpdate.Set("-1"))
            fail("Valor invalido deveria ser rejeitado")
        } catch (_: IllegalArgumentException) {}
        assertEquals(2.35, dao.getAllCards().single().purchasePrice!!, 0.0)
        dao.applySeedMerge(
            listOf(CollectionEntity(1, "C", null, 2, 1, "P", "")),
            listOf(CardEntity(1, 1, 1, "A", "Konami", 0, "PT", null,
                null, null, null, null, null, null, 9.0, 9.0)),
            listOf(PokemonSetEntity("s", "S", "2024-01-01", null, 1, null)),
            listOf(PokemonCardEntity("p", "s", "1", "P", null, 0, 0, "Seed", 9.0, 9.0))
        )
        assertEquals(1.01, dao.getAllCards().single().currentValue!!, 0.0)
        assertNull(dao.getPokemonCards().single().currentValue)
        assertEquals(0.0, dao.getPokemonCards().single().purchasePrice!!, 0.0)
        assertEquals("Local", dao.getPokemonCards().single().notes)
    }

    @Test
    fun migrationFromVersion2KeepsPokemonInventory() = runBlocking {
        context.openOrCreateDatabase(dbName, Context.MODE_PRIVATE, null).use { sql ->
            sql.execSQL("CREATE TABLE collections (id INTEGER NOT NULL PRIMARY KEY, name TEXT NOT NULL, description TEXT, total_cards INTEGER NOT NULL, serie INTEGER NOT NULL, folder_name TEXT NOT NULL, notes TEXT NOT NULL)")
            sql.execSQL("CREATE TABLE cards (id INTEGER NOT NULL PRIMARY KEY, collection_id INTEGER NOT NULL, collection_number INTEGER NOT NULL, name TEXT NOT NULL, tipo_origem TEXT NOT NULL, quantity INTEGER NOT NULL, language TEXT NOT NULL, image_path TEXT, rarity TEXT, set_name TEXT, card_number TEXT, card_type TEXT, `condition` TEXT, notes TEXT, purchase_price REAL, current_value REAL, FOREIGN KEY(collection_id) REFERENCES collections(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
            sql.execSQL("CREATE INDEX index_cards_collection_id ON cards(collection_id)")
            sql.execSQL("CREATE TABLE pokemon_sets (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, release_date TEXT NOT NULL, series TEXT, total_cards INTEGER NOT NULL, logo_url TEXT)")
            sql.execSQL("CREATE TABLE pokemon_cards (id TEXT NOT NULL PRIMARY KEY, set_id TEXT NOT NULL, local_id TEXT NOT NULL, name TEXT NOT NULL, image_url TEXT, position INTEGER NOT NULL, quantity INTEGER NOT NULL, notes TEXT NOT NULL, FOREIGN KEY(set_id) REFERENCES pokemon_sets(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
            sql.execSQL("CREATE INDEX index_pokemon_cards_set_id ON pokemon_cards(set_id)")
            sql.execSQL("INSERT INTO pokemon_sets VALUES ('s','S','2024-01-01',NULL,1,NULL)")
            sql.execSQL("INSERT INTO pokemon_cards VALUES ('p','s','1','P',NULL,0,7,'Local')")
            sql.version = 2
        }
        openDatabase()
        val card = db.tcgDao().getPokemonCards().single()
        assertEquals(7, card.quantity)
        assertEquals("Local", card.notes)
        assertNull(card.purchasePrice)
        assertNull(card.currentValue)
    }

    @Test
    fun conflictingSeedCardIdentityRollsBackMerge() = runBlocking {
        openDatabase()
        val dao = db.tcgDao()
        val first = CollectionEntity(1, "Original", null, 1, 1, "P", "")
        val second = CollectionEntity(2, "Outra", null, 1, 1, "P", "")
        val card = CardEntity(1, 1, 1, "Local", "Konami", 3, "PT", null,
            null, null, null, null, null, null, 2.0, 3.0)
        dao.applySeedMerge(listOf(first, second), listOf(card), emptyList(), emptyList())
        try {
            dao.applySeedMerge(listOf(first.copy(name = "Alterada")), listOf(card.copy(collectionId = 2)),
                emptyList(), emptyList())
            fail("ID de outra colecao deveria ser recusado")
        } catch (_: IllegalArgumentException) {}
        assertEquals("Original", dao.getAllCollections().first { it.id == 1 }.name)
        assertEquals(1, dao.getAllCards().single().collectionId)
        assertEquals(3.0, dao.getAllCards().single().currentValue!!, 0.0)
    }
}
