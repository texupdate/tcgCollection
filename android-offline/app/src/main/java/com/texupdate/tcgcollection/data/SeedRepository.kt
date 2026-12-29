package com.texupdate.tcgcollection.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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

    fun observePokemonSets(): Flow<List<PokemonSetEntity>> = dao.observePokemonSets()

    fun observePokemonSummaries(year: Int? = null): Flow<List<PokemonSetSummary>> {
        require(year == null || year in 2014..2026)
        return dao.observePokemonSummaries(year)
    }

    fun observePokemonSets(year: Int): Flow<List<PokemonSetEntity>> {
        require(year in 2014..2026)
        return dao.observePokemonSetsByYear(year)
    }

    fun observePokemonCards(setId: String): Flow<List<PokemonCardEntity>> = dao.observePokemonCards(setId)

    fun observePokemonCard(id: String): Flow<PokemonCardEntity?> = dao.observePokemonCard(id)

    suspend fun updatePokemonInventory(id: String, quantity: Int, notes: String) {
        require(quantity >= 0 && notes.length <= 10000)
        dao.updatePokemonInventory(id, quantity, notes)
    }

    suspend fun setPokemonQuantity(id: String, quantity: Int): Int {
        require(quantity >= 0)
        return dao.setPokemonQuantity(id, quantity)
    }

    suspend fun incrementPokemon(id: String): Int = dao.incrementPokemon(id)

    suspend fun decrementPokemon(id: String): Int = dao.decrementPokemon(id)

    suspend fun setPokemonNotes(id: String, notes: String): Int {
        require(notes.length <= 10000)
        return dao.setPokemonNotes(id, notes)
    }

    suspend fun setCardQuantity(id: Int, quantity: Int): Int {
        require(quantity >= 0)
        return dao.setCardQuantity(id, quantity)
    }

    suspend fun setCardPrices(id: Int, purchase: MoneyUpdate = MoneyUpdate.Keep,
                              current: MoneyUpdate = MoneyUpdate.Keep): Int =
        dao.setCardPrices(id, purchase is MoneyUpdate.Set, normalizeMoney(purchase),
            current is MoneyUpdate.Set, normalizeMoney(current))

    suspend fun setPokemonPrices(id: String, purchase: MoneyUpdate = MoneyUpdate.Keep,
                                 current: MoneyUpdate = MoneyUpdate.Keep): Int =
        dao.setPokemonPrices(id, purchase is MoneyUpdate.Set, normalizeMoney(purchase),
            current is MoneyUpdate.Set, normalizeMoney(current))

    suspend fun updateCardInventory(id: Int, quantity: Int? = null,
                                    purchase: MoneyUpdate = MoneyUpdate.Keep,
                                    current: MoneyUpdate = MoneyUpdate.Keep): Int {
        require(quantity == null || quantity >= 0)
        return dao.updateCardInventory(id, quantity, purchase is MoneyUpdate.Set, normalizeMoney(purchase),
            current is MoneyUpdate.Set, normalizeMoney(current))
    }

    suspend fun updatePokemonValues(id: String, quantity: Int? = null,
                                    purchase: MoneyUpdate = MoneyUpdate.Keep,
                                    current: MoneyUpdate = MoneyUpdate.Keep): Int {
        require(quantity == null || quantity >= 0)
        return dao.updatePokemonValues(id, quantity, purchase is MoneyUpdate.Set, normalizeMoney(purchase),
            current is MoneyUpdate.Set, normalizeMoney(current))
    }

    fun observeYugiohTotal(): Flow<ManualTotal> = dao.observeAllCards().map { cards ->
        manualTotal(cards.map { it.quantity to it.currentValue })
    }

    fun observeYugiohCollectionTotal(id: Int): Flow<ManualTotal> = dao.observeCards(id).map { cards ->
        manualTotal(cards.map { it.quantity to it.currentValue })
    }

    fun observePokemonTotal(): Flow<ManualTotal> = dao.observeAllPokemonCards().map { cards ->
        manualTotal(cards.map { it.quantity to it.currentValue })
    }

    fun observePokemonSetTotal(id: String): Flow<ManualTotal> = dao.observePokemonCards(id).map { cards ->
        manualTotal(cards.map { it.quantity to it.currentValue })
    }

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
        val bytes = context.assets.open("offline_seed.json").use { it.readBytes() }
        applySeedIfNeeded(bytes, prefs)
    }

    internal suspend fun applySeedIfNeeded(bytes: ByteArray, prefs: SharedPreferences) {
        val seedHash = MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

        // Base ja carregada com a mesma seed: nada a fazer.
        if (dao.countCollections() > 0 && prefs.getString(KEY_SEED_HASH, null) == seedHash) {
            return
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

        dao.applySeedMerge(
            collections,
            cards,
            payload.pokemonSets.map {
                PokemonSetEntity(it.id, it.name, it.releaseDate, it.series, it.totalCards, it.logoUrl)
            },
            payload.pokemonCards.map {
                PokemonCardEntity(it.id, it.setId, it.localId, it.name, it.imageUrl,
                    it.position, it.quantity, it.notes, it.purchasePrice, it.currentValue)
            }
        )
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
    val cards: List<SeedCard>,
    @SerialName("pokemon_sets") val pokemonSets: List<SeedPokemonSet> = emptyList(),
    @SerialName("pokemon_cards") val pokemonCards: List<SeedPokemonCard> = emptyList()
)

@Serializable
data class SeedPokemonSet(
    val id: String,
    val name: String,
    @SerialName("release_date") val releaseDate: String,
    val series: String? = null,
    @SerialName("total_cards") val totalCards: Int,
    @SerialName("logo_url") val logoUrl: String? = null
)

@Serializable
data class SeedPokemonCard(
    val id: String,
    @SerialName("set_id") val setId: String,
    @SerialName("local_id") val localId: String,
    val name: String,
    @SerialName("image_url") val imageUrl: String? = null,
    val position: Int,
    val quantity: Int,
    val notes: String,
    @SerialName("purchase_price") val purchasePrice: Double? = null,
    @SerialName("current_value") val currentValue: Double? = null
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
