package com.texupdate.tcgcollection.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

private const val COLLECTION_SUMMARY_SELECT =
    "SELECT c.id AS id, c.name AS name, c.description AS description, c.serie AS serie, " +
        "c.folder_name AS folderName, c.total_cards AS totalCards, " +
        "COUNT(k.id) AS cardCount, " +
        "COALESCE(SUM(CASE WHEN k.quantity > 0 THEN 1 ELSE 0 END), 0) AS ownedCount, " +
        "COALESCE(SUM(k.quantity), 0) AS totalQuantity, " +
        "CASE WHEN COUNT(k.id) = 0 THEN 0.0 " +
        "ELSE ROUND(100.0 * SUM(CASE WHEN k.quantity > 0 THEN 1 ELSE 0 END) / COUNT(k.id), 1) " +
        "END AS completionPercent " +
        "FROM collections c LEFT JOIN cards k ON k.collection_id = c.id"

@Dao
interface TcgDao {
    @Query("SELECT * FROM collections ORDER BY serie, name")
    fun observeCollections(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM cards WHERE collection_id = :collectionId ORDER BY collection_number")
    fun observeCards(collectionId: Int): Flow<List<CardEntity>>

    @Query(
        "SELECT * FROM cards WHERE collection_id = :collectionId " +
            "AND (:query = '' OR name LIKE '%' || :query || '%' " +
            "OR COALESCE(card_number, '') LIKE '%' || :query || '%') " +
            "ORDER BY collection_number"
    )
    fun searchCardsInCollection(collectionId: Int, query: String): Flow<List<CardEntity>>

    @Query(
        "SELECT cards.* FROM cards INNER JOIN collections ON collections.id = cards.collection_id " +
            "WHERE collections.folder_name = :folderName " +
            "AND (:query = '' OR cards.name LIKE '%' || :query || '%' " +
            "OR COALESCE(cards.card_number, '') LIKE '%' || :query || '%') " +
            "ORDER BY collections.serie, collections.name, cards.collection_number, cards.id"
    )
    fun observeCardsInFolder(folderName: String, query: String): Flow<List<CardEntity>>

    @Query(
        "SELECT cards.* FROM cards INNER JOIN collections ON collections.id = cards.collection_id " +
            "WHERE (:query = '' OR cards.name LIKE '%' || :query || '%' " +
            "OR COALESCE(cards.card_number, '') LIKE '%' || :query || '%') " +
            "ORDER BY collections.serie, collections.name, cards.collection_number, cards.id " +
            "LIMIT :limit OFFSET :offset"
    )
    fun observeManagedCards(query: String, limit: Int, offset: Int): Flow<List<CardEntity>>

    @Query(
        "SELECT COUNT(*) FROM cards WHERE (:query = '' OR name LIKE '%' || :query || '%' " +
            "OR COALESCE(card_number, '') LIKE '%' || :query || '%')"
    )
    fun observeManagedCardCount(query: String): Flow<Int>

    @Query(COLLECTION_SUMMARY_SELECT + " GROUP BY c.id ORDER BY c.serie, c.name")
    fun observeCollectionSummaries(): Flow<List<CollectionSummary>>

    @Query(
        COLLECTION_SUMMARY_SELECT +
            " WHERE c.name LIKE '%' || :query || '%' OR c.folder_name LIKE '%' || :query || '%'" +
            " GROUP BY c.id ORDER BY c.serie, c.name"
    )
    fun searchCollectionSummaries(query: String): Flow<List<CollectionSummary>>

    @Query(COLLECTION_SUMMARY_SELECT + " WHERE c.id = :collectionId GROUP BY c.id")
    fun observeCollectionSummary(collectionId: Int): Flow<CollectionSummary?>

    @Query("SELECT DISTINCT folder_name FROM collections ORDER BY folder_name")
    fun observeFolderNames(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM collections")
    suspend fun countCollections(): Int

    @Query("SELECT * FROM collections")
    suspend fun getAllCollections(): List<CollectionEntity>

    @Query("SELECT * FROM cards")
    suspend fun getAllCards(): List<CardEntity>

    // IGNORE (e nao REPLACE) para nao disparar ON DELETE CASCADE nas cartas existentes.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCollectionsIfMissing(items: List<CollectionEntity>)

    @Update
    suspend fun updateCollections(items: List<CollectionEntity>)

    @Upsert
    suspend fun upsertCards(items: List<CardEntity>)

    /** Le e mescla ambos os jogos na mesma transacao, sem sobrescrever dados pessoais. */
    @Transaction
    suspend fun applySeedMerge(
        collections: List<CollectionEntity>,
        cards: List<CardEntity>,
        pokemonSets: List<PokemonSetEntity>,
        pokemonCards: List<PokemonCardEntity>
    ) {
        val existingCollections = getAllCollections().associateBy { it.id }
        val existingCards = getAllCards().associateBy { it.id }
        val existingPokemon = getPokemonCards().associateBy { it.id }

        val mergedCollections = collections.map { incoming ->
            existingCollections[incoming.id]?.let { current ->
                incoming.copy(description = current.description, folderName = current.folderName, notes = current.notes)
            } ?: incoming
        }
        val mergedCards = cards.map { incoming ->
            existingCards[incoming.id]?.let { current ->
                require(current.collectionId == incoming.collectionId) {
                    "ID de carta existente pertence a outra colecao"
                }
                incoming.copy(
                    quantity = current.quantity,
                    tipoOrigem = current.tipoOrigem,
                    language = current.language,
                    condition = current.condition,
                    notes = current.notes,
                    purchasePrice = current.purchasePrice,
                    currentValue = current.currentValue
                )
            } ?: incoming
        }
        insertCollectionsIfMissing(mergedCollections)
        updateCollections(mergedCollections)
        upsertCards(mergedCards)
        upsertPokemonSets(pokemonSets)
        upsertPokemonCards(pokemonCards.map { incoming ->
            existingPokemon[incoming.id]?.let { current ->
                require(current.setId == incoming.setId) {
                    "ID de carta Pokemon existente pertence a outro set"
                }
                incoming.copy(quantity = current.quantity, notes = current.notes,
                    purchasePrice = current.purchasePrice, currentValue = current.currentValue)
            } ?: incoming
        })
    }

    @Query("UPDATE cards SET quantity = CASE WHEN quantity < 2147483647 THEN quantity + 1 ELSE quantity END WHERE id = :cardId")
    suspend fun incrementCard(cardId: Int)

    @Query("UPDATE cards SET quantity = CASE WHEN quantity > 0 THEN quantity - 1 ELSE 0 END WHERE id = :cardId")
    suspend fun decrementCard(cardId: Int)

    @Query("UPDATE cards SET tipo_origem = :tipoOrigem WHERE id = :cardId")
    suspend fun updateCardOrigem(cardId: Int, tipoOrigem: String)

    @Query("UPDATE cards SET quantity = :quantity WHERE id = :id")
    suspend fun setCardQuantity(id: Int, quantity: Int): Int

    @Query("UPDATE cards SET purchase_price = CASE WHEN :setPurchase THEN :purchase ELSE purchase_price END, " +
        "current_value = CASE WHEN :setCurrent THEN :current ELSE current_value END WHERE id = :id")
    suspend fun setCardPrices(id: Int, setPurchase: Boolean, purchase: Double?,
                              setCurrent: Boolean, current: Double?): Int

    @Query("UPDATE cards SET quantity = CASE WHEN :quantity IS NULL THEN quantity ELSE :quantity END, " +
        "purchase_price = CASE WHEN :setPurchase THEN :purchase ELSE purchase_price END, " +
        "current_value = CASE WHEN :setCurrent THEN :current ELSE current_value END WHERE id = :id")
    suspend fun updateCardInventory(id: Int, quantity: Int?, setPurchase: Boolean, purchase: Double?,
                                    setCurrent: Boolean, current: Double?): Int

    @Query("SELECT * FROM cards")
    fun observeAllCards(): Flow<List<CardEntity>>

    @Query("SELECT * FROM pokemon_sets ORDER BY release_date, id")
    fun observePokemonSets(): Flow<List<PokemonSetEntity>>

    @Query("SELECT * FROM pokemon_sets WHERE release_date LIKE :year || '-%' ORDER BY release_date, id")
    fun observePokemonSetsByYear(year: Int): Flow<List<PokemonSetEntity>>

    @Query(
        "SELECT s.id, s.name, s.release_date AS releaseDate, s.total_cards AS totalCards, " +
            "COUNT(c.id) AS cardsCount, " +
            "COALESCE(SUM(CASE WHEN c.quantity > 0 THEN 1 ELSE 0 END), 0) AS ownedCards " +
            "FROM pokemon_sets s LEFT JOIN pokemon_cards c ON c.set_id = s.id " +
            "WHERE (:year IS NULL OR s.release_date LIKE :year || '-%') " +
            "GROUP BY s.id ORDER BY s.release_date, s.id"
    )
    fun observePokemonSummaries(year: Int?): Flow<List<PokemonSetSummary>>

    @Query("SELECT * FROM pokemon_cards WHERE set_id = :setId ORDER BY position, id")
    fun observePokemonCards(setId: String): Flow<List<PokemonCardEntity>>

    @Query("SELECT * FROM pokemon_cards WHERE id = :id")
    fun observePokemonCard(id: String): Flow<PokemonCardEntity?>

    @Query("SELECT * FROM pokemon_cards")
    suspend fun getPokemonCards(): List<PokemonCardEntity>

    @Upsert
    suspend fun upsertPokemonSets(items: List<PokemonSetEntity>)

    @Upsert
    suspend fun upsertPokemonCards(items: List<PokemonCardEntity>)

    @Query("UPDATE pokemon_cards SET quantity = :quantity, notes = :notes WHERE id = :id")
    suspend fun updatePokemonInventory(id: String, quantity: Int, notes: String)

    @Query("UPDATE pokemon_cards SET quantity = :quantity WHERE id = :id")
    suspend fun setPokemonQuantity(id: String, quantity: Int): Int

    @Query("UPDATE pokemon_cards SET quantity = CASE WHEN quantity < 2147483647 THEN quantity + 1 ELSE quantity END WHERE id = :id")
    suspend fun incrementPokemon(id: String): Int

    @Query("UPDATE pokemon_cards SET quantity = CASE WHEN quantity > 0 THEN quantity - 1 ELSE 0 END WHERE id = :id")
    suspend fun decrementPokemon(id: String): Int

    @Query("UPDATE pokemon_cards SET notes = :notes WHERE id = :id")
    suspend fun setPokemonNotes(id: String, notes: String): Int

    @Query("UPDATE pokemon_cards SET purchase_price = CASE WHEN :setPurchase THEN :purchase ELSE purchase_price END, " +
        "current_value = CASE WHEN :setCurrent THEN :current ELSE current_value END WHERE id = :id")
    suspend fun setPokemonPrices(id: String, setPurchase: Boolean, purchase: Double?,
                                 setCurrent: Boolean, current: Double?): Int

    @Query("UPDATE pokemon_cards SET quantity = CASE WHEN :quantity IS NULL THEN quantity ELSE :quantity END, " +
        "purchase_price = CASE WHEN :setPurchase THEN :purchase ELSE purchase_price END, " +
        "current_value = CASE WHEN :setCurrent THEN :current ELSE current_value END WHERE id = :id")
    suspend fun updatePokemonValues(id: String, quantity: Int?, setPurchase: Boolean, purchase: Double?,
                                    setCurrent: Boolean, current: Double?): Int

    @Query("SELECT * FROM pokemon_cards")
    fun observeAllPokemonCards(): Flow<List<PokemonCardEntity>>
}
