package com.texupdate.tcgcollection.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.security.MessageDigest

class SeedRepository(private val dao: TcgDao) {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun observeCollections(): Flow<List<CollectionEntity>> = dao.observeCollections()

    fun observeCards(collectionId: Int): Flow<List<CardEntity>> = dao.observeCards(collectionId)

    fun observeCards(collectionId: Int, query: String): Flow<List<CardEntity>> {
        val term = query.trim()
        return if (term.isEmpty()) dao.observeCards(collectionId) else dao.searchCardsInCollection(collectionId, term)
    }

    fun observeCardsInFolder(folderName: String, query: String): Flow<List<CardEntity>> =
        dao.observeCardsInFolder(folderName, query.trim())

    fun observeManagedCards(query: String, limit: Int, offset: Int): Flow<List<CardEntity>> =
        dao.observeManagedCards(query.trim(), limit, offset)

    fun observeManagedCardCount(query: String): Flow<Int> = dao.observeManagedCardCount(query.trim())

    fun observeCollectionSummaries(query: String? = null): Flow<List<CollectionSummary>> {
        val term = query?.trim().orEmpty()
        return if (term.isEmpty()) dao.observeCollectionSummaries() else dao.searchCollectionSummaries(term)
    }

    fun observeCollectionSummary(collectionId: Int): Flow<CollectionSummary?> =
        dao.observeCollectionSummary(collectionId)

    fun observeFolderNames(): Flow<List<String>> = dao.observeFolderNames()

    suspend fun incrementCard(cardId: Int) {
        dao.incrementCard(cardId)
    }

    suspend fun decrementCard(cardId: Int) {
        dao.decrementCard(cardId)
    }

    suspend fun updateCardOrigem(cardId: Int, tipoOrigem: String) {
        dao.updateCardOrigem(cardId, tipoOrigem)
    }

    suspend fun ensureSeedLoaded(context: Context) = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(SEED_PREFS, Context.MODE_PRIVATE)
        val alreadyLoaded = dao.countCollections() > 0

        val bytes = context.assets.open("offline_seed.json").use { it.readBytes() }
        val seedHash = MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

        // Base ja carregada com a mesma seed: nada a fazer.
        if (alreadyLoaded && prefs.getString(KEY_SEED_HASH, null) == seedHash) {
            return@withContext
        }

        val payload = try {
            json.decodeFromString(LocalSeedPayload.serializer(), bytes.toString(Charsets.UTF_8))
        } catch (exception: SerializationException) {
            throw IllegalStateException("offline_seed.json invalido para a base inicial", exception)
        }

        val collections = payload.collections.map {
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

        val cards = payload.cards.map {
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

        if (!alreadyLoaded) {
            dao.insertCollections(collections)
            dao.insertCards(cards)
        } else {
            // Instalacao existente com seed antiga/desconhecida: mescla sem apagar nada e
            // preserva os dados do usuario (quantity e tipo_origem) das cartas ja existentes.
            val existing = dao.getAllCards().associateBy { it.id }
            val merged = cards.map { seedCard ->
                val current = existing[seedCard.id]
                if (current == null) {
                    seedCard
                } else {
                    seedCard.copy(
                        quantity = current.quantity,
                        tipoOrigem = current.tipoOrigem
                    )
                }
            }
            dao.applySeedMerge(collections, merged)
        }

        prefs.edit().putString(KEY_SEED_HASH, seedHash).apply()
    }

    private companion object {
        const val SEED_PREFS = "seed_state"
        const val KEY_SEED_HASH = "seed_sha256"
    }
}

@Serializable
data class LocalSeedPayload(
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
