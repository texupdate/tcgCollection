package com.texupdate.tcgcollectionoffline.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TcgDao {
    @Query("SELECT * FROM collections ORDER BY serie, name")
    fun observeCollections(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM cards WHERE collection_id = :collectionId ORDER BY collection_number")
    fun observeCards(collectionId: Int): Flow<List<CardEntity>>

    @Query("SELECT COUNT(*) FROM collections")
    suspend fun countCollections(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollections(items: List<CollectionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCards(items: List<CardEntity>)

    @Query("UPDATE cards SET quantity = quantity + 1 WHERE id = :cardId")
    suspend fun incrementCard(cardId: Int)

    @Query("UPDATE cards SET quantity = CASE WHEN quantity > 0 THEN quantity - 1 ELSE 0 END WHERE id = :cardId")
    suspend fun decrementCard(cardId: Int)
}
