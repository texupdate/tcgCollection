package com.texupdate.tcgcollection.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.texupdate.tcgcollection.data.CardEntity
import com.texupdate.tcgcollection.data.CollectionEntity
import com.texupdate.tcgcollection.data.CollectionSummary
import com.texupdate.tcgcollection.data.SeedRepository
import com.texupdate.tcgcollection.data.TcgDatabase
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

internal const val MANAGED_CARDS_PAGE_SIZE = 50

enum class SeedLoadStatus { LOADING, READY, ERROR }

data class MainUiState(
    val collections: List<CollectionEntity> = emptyList(),
    val selectedCollectionId: Int? = null,
    val cards: List<CardEntity> = emptyList(),
    val collectionSummaries: List<CollectionSummary> = emptyList(),
    val collectionQuery: String = "",
    val folderNames: List<String> = emptyList(),
    val selectedFolderName: String? = null,
    val folderCards: List<CardEntity> = emptyList(),
    val folderCardsQuery: String = "",
    val managedCards: List<CardEntity> = emptyList(),
    val managedCardsQuery: String = "",
    val managedCardsPage: Int = 1,
    val managedCardsCount: Int = 0,
    val ready: Boolean = false,
    val loading: Boolean = false,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SeedRepository(TcgDatabase.getInstance(application).tcgDao())
    private val exceptionHandler = CoroutineExceptionHandler { _, exception ->
        loading.value = false
        ready.value = true
        errorMessage.value = "Falha inesperada: ${exception.message ?: "erro desconhecido"}"
    }

    private val selectedCollectionId = MutableStateFlow<Int?>(null)
    private val collectionQuery = MutableStateFlow("")
    private val selectedFolderName = MutableStateFlow<String?>(null)
    private val folderCardsQuery = MutableStateFlow("")
    private val managedCardsQuery = MutableStateFlow("")
    private val managedCardsPage = MutableStateFlow(1)
    private val ready = MutableStateFlow(false)
    private val loading = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val mutableSeedStatus = MutableStateFlow(SeedLoadStatus.LOADING)
    val seedStatus: StateFlow<SeedLoadStatus> = mutableSeedStatus

    private val collections = repository.observeCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val cards = selectedCollectionId.flatMapLatest { collectionId ->
        if (collectionId == null) {
            kotlinx.coroutines.flow.flowOf(emptyList())
        } else {
            repository.observeCards(collectionId)
        }
    }.catch { exception ->
        errorMessage.value = "Falha ao carregar cartas da colecao: ${exception.message ?: "erro desconhecido"}"
        emit(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val folderNames = repository.observeFolderNames()
        .catch { exception ->
            errorMessage.value = "Falha ao carregar pastas: ${exception.message ?: "erro desconhecido"}"
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val folderCards = combine(selectedFolderName, folderCardsQuery) { folderName, query ->
        folderName to query
    }.flatMapLatest { (folderName, query) ->
        if (folderName == null) {
            kotlinx.coroutines.flow.flowOf(emptyList())
        } else {
            repository.observeCardsInFolder(folderName, query)
        }
    }.catch { exception ->
        errorMessage.value = "Falha ao carregar cartas da pasta: ${exception.message ?: "erro desconhecido"}"
        emit(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val managedCards = combine(managedCardsQuery, managedCardsPage) { query, page ->
        query to page
    }.flatMapLatest { (query, page) ->
        repository.observeManagedCards(query, MANAGED_CARDS_PAGE_SIZE, (page - 1) * MANAGED_CARDS_PAGE_SIZE)
    }.catch { exception ->
        errorMessage.value = "Falha ao carregar cartas para gerenciamento: ${exception.message ?: "erro desconhecido"}"
        emit(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val managedCardsCount = managedCardsQuery.flatMapLatest(repository::observeManagedCardCount)
        .catch { exception ->
            errorMessage.value = "Falha ao contar cartas: ${exception.message ?: "erro desconhecido"}"
            emit(0)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    // Lista plana de colecoes com agregados (sem agrupar por pasta), filtrada pela busca.
    private val collectionSummaries = collectionQuery.flatMapLatest { query ->
        repository.observeCollectionSummaries(query).catch { exception ->
            errorMessage.value = "Falha ao carregar resumo das colecoes: ${exception.message ?: "erro desconhecido"}"
            emit(emptyList())
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<MainUiState> = combine(
        listOf<Flow<*>>(
            collections,
            selectedCollectionId,
            cards,
            collectionSummaries,
            collectionQuery,
            folderNames,
            selectedFolderName,
            folderCards,
            folderCardsQuery,
            managedCards,
            managedCardsQuery,
            managedCardsPage,
            managedCardsCount,
            ready,
            loading,
            errorMessage
        )
    ) { values ->
        MainUiState(
            collections = values[0] as List<CollectionEntity>,
            selectedCollectionId = values[1] as Int?,
            cards = values[2] as List<CardEntity>,
            collectionSummaries = values[3] as List<CollectionSummary>,
            collectionQuery = values[4] as String,
            folderNames = values[5] as List<String>,
            selectedFolderName = values[6] as String?,
            folderCards = values[7] as List<CardEntity>,
            folderCardsQuery = values[8] as String,
            managedCards = values[9] as List<CardEntity>,
            managedCardsQuery = values[10] as String,
            managedCardsPage = values[11] as Int,
            managedCardsCount = values[12] as Int,
            ready = values[13] as Boolean,
            loading = values[14] as Boolean,
            errorMessage = values[15] as String?
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MainUiState())

    init {
        bootstrapSeed()

        viewModelScope.launch(exceptionHandler) {
            folderNames.collect { list ->
                if (list.isNotEmpty() && selectedFolderName.value == null) {
                    selectedFolderName.value = list.first()
                }
            }
        }

        viewModelScope.launch(exceptionHandler) {
            collections
                .catch { exception ->
                    errorMessage.value = "Falha ao observar colecoes: ${exception.message ?: "erro desconhecido"}"
                }
                .collect { list ->
                if (list.isNotEmpty() && selectedCollectionId.value == null) {
                    selectedCollectionId.value = list.first().id
                }
            }
        }
    }

    private fun bootstrapSeed() {
        viewModelScope.launch(exceptionHandler) {
            loading.value = true
            mutableSeedStatus.value = SeedLoadStatus.LOADING
            errorMessage.value = null
            try {
                withTimeout(45000L) {
                    repository.ensureSeedLoaded(getApplication())
                }
                mutableSeedStatus.value = SeedLoadStatus.READY
            } catch (_: TimeoutCancellationException) {
                mutableSeedStatus.value = SeedLoadStatus.ERROR
                errorMessage.value = "Tempo limite ao carregar a base local. Toque em Recarregar Base."
            } catch (exception: Exception) {
                mutableSeedStatus.value = SeedLoadStatus.ERROR
                errorMessage.value = "Falha ao carregar a base inicial: ${exception.message}"
            } finally {
                // Evita tela travada em loading infinito.
                loading.value = false
                ready.value = true
            }
        }
    }

    fun retryLoadSeed() {
        bootstrapSeed()
    }

    fun selectCollection(collectionId: Int) {
        selectedCollectionId.value = collectionId
    }

    fun setCollectionQuery(query: String) {
        collectionQuery.value = query
    }

    fun selectFolder(folderName: String) {
        selectedFolderName.value = folderName
    }

    fun setFolderCardsQuery(query: String) {
        folderCardsQuery.value = query
    }

    fun setManagedCardsQuery(query: String) {
        managedCardsQuery.value = query
        managedCardsPage.value = 1
    }

    fun setManagedCardsPage(page: Int) {
        managedCardsPage.value = page.coerceAtLeast(1)
    }

    fun incrementCard(cardId: Int) {
        viewModelScope.launch(exceptionHandler) {
            try {
                repository.incrementCard(cardId)
            } catch (exception: Exception) {
                errorMessage.value = "Falha ao incrementar carta: ${exception.message ?: "erro desconhecido"}"
            }
        }
    }

    fun decrementCard(cardId: Int) {
        viewModelScope.launch(exceptionHandler) {
            try {
                repository.decrementCard(cardId)
            } catch (exception: Exception) {
                errorMessage.value = "Falha ao decrementar carta: ${exception.message ?: "erro desconhecido"}"
            }
        }
    }

    fun toggleCardOrigem(card: CardEntity) {
        val nextOrigem = if (card.tipoOrigem.equals("Orica", ignoreCase = true)) {
            "Konami"
        } else {
            "Orica"
        }
        viewModelScope.launch(exceptionHandler) {
            try {
                repository.updateCardOrigem(card.id, nextOrigem)
            } catch (exception: Exception) {
                errorMessage.value = "Falha ao alterar origem: ${exception.message ?: "erro desconhecido"}"
            }
        }
    }

    fun clearError() {
        errorMessage.update { null }
    }
}
