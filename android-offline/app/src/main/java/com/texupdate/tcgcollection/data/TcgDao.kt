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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollections(items: List<CollectionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCards(items: List<CardEntity>)

    @Query("SELECT * FROM cards")
    suspend fun getAllCards(): List<CardEntity>

    // IGNORE (e nao REPLACE) para nao disparar ON DELETE CASCADE nas cartas existentes.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCollectionsIfMissing(items: List<CollectionEntity>)

    @Update
    suspend fun updateCollections(items: List<CollectionEntity>)

    @Upsert
    suspend fun upsertCards(items: List<CardEntity>)

    /** Aplica a seed em uma base existente sem apagar nenhuma linha (atomico). */
    @Transaction
    suspend fun applySeedMerge(collections: List<CollectionEntity>, cards: List<CardEntity>) {
        insertCollectionsIfMissing(collections)
        updateCollections(collections)
        upsertCards(cards)
    }

    @Query("UPDATE cards SET quantity = quantity + 1 WHERE id = :cardId")
    suspend fun incrementCard(cardId: Int)

    @Query("UPDATE cards SET quantity = CASE WHEN quantity > 0 THEN quantity - 1 ELSE 0 END WHERE id = :cardId")
    suspend fun decrementCard(cardId: Int)

    @Query("UPDATE cards SET tipo_origem = :tipoOrigem WHERE id = :cardId")
    suspend fun updateCardOrigem(cardId: Int, tipoOrigem: String)
}
