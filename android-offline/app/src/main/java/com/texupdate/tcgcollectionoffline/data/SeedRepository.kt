package com.texupdate.tcgcollectionoffline.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class SeedRepository(private val dao: TcgDao) {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun observeCollections(): Flow<List<CollectionEntity>> = dao.observeCollections()

    fun observeCards(collectionId: Int): Flow<List<CardEntity>> = dao.observeCards(collectionId)

    suspend fun incrementCard(cardId: Int) {
        dao.incrementCard(cardId)
    }

    suspend fun decrementCard(cardId: Int) {
        dao.decrementCard(cardId)
    }

    suspend fun ensureSeedLoaded(context: Context) = withContext(Dispatchers.IO) {
        if (dao.countCollections() > 0) {
            return@withContext
        }

        val content = context.assets.open("offline_seed.json")
            .bufferedReader()
            .use { it.readText() }

        val payload = try {
            json.decodeFromString(OfflineSeedPayload.serializer(), content)
        } catch (exception: SerializationException) {
            throw IllegalStateException("offline_seed.json invalido para OfflineSeedPayload", exception)
        }

        dao.insertCollections(
            payload.collections.map {
                CollectionEntity(
                    id = it.id,
                    name = it.name,
                    description = it.description,
                    totalCards = it.totalCards,
                    serie = it.serie,
                    folderName = it.folderName,
                    notes = it.notes ?: ""
                )
            }
        )

        dao.insertCards(
            payload.cards.map {
                CardEntity(
                    id = it.id,
                    collectionId = it.collectionId,
                    collectionNumber = it.collectionNumber,
                    name = it.name,
                    tipoOrigem = it.tipoOrigem ?: "Konami",
                    quantity = it.quantity ?: 0,
                    language = it.language ?: "Portugues",
                    imagePath = it.imagePath,
                    rarity = it.rarity,
                    setName = it.setName,
                    cardNumber = it.cardNumber,
                    cardType = it.cardType,
                    condition = it.condition,
                    notes = it.notes,
                    purchasePrice = it.purchasePrice,
                    currentValue = it.currentValue
                )
            }
        )
    }
}

@Serializable
data class OfflineSeedPayload(
    val collections: List<SeedCollection>,
    val cards: List<SeedCard>
)

@Serializable
data class SeedCollection(
    val id: Int,
    val name: String,
    val description: String? = null,
    @SerialName("total_cards") val totalCards: Int = 0,
    val serie: Int = 1,
    @SerialName("folder_name") val folderName: String = "Sem Pasta",
    val notes: String? = ""
)

@Serializable
data class SeedCard(
    val id: Int,
    @SerialName("collection_id") val collectionId: Int,
    @SerialName("collection_number") val collectionNumber: Int,
    val name: String,
    val tipoOrigem: String? = "Konami",
    val quantity: Int? = 0,
    val language: String? = "Portugues",
    @SerialName("image_path") val imagePath: String? = null,
    val rarity: String? = null,
    @SerialName("set_name") val setName: String? = null,
    @SerialName("card_number") val cardNumber: String? = null,
    @SerialName("card_type") val cardType: String? = null,
    val condition: String? = null,
    val notes: String? = null,
    @SerialName("purchase_price") val purchasePrice: Double? = null,
    @SerialName("current_value") val currentValue: Double? = null
)
