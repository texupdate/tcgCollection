package com.texupdate.tcgcollectionoffline.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.texupdate.tcgcollectionoffline.data.CardEntity
import com.texupdate.tcgcollectionoffline.data.CollectionEntity
import com.texupdate.tcgcollectionoffline.data.SeedRepository
import com.texupdate.tcgcollectionoffline.data.TcgDatabase
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.TimeoutCancellationException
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

data class MainUiState(
    val collections: List<CollectionEntity> = emptyList(),
    val selectedCollectionId: Int? = null,
    val cards: List<CardEntity> = emptyList(),
    val ready: Boolean = false,
    val loading: Boolean = false,
    val errorMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SeedRepository(TcgDatabase.getInstance(application).tcgDao())
    private val exceptionHandler = CoroutineExceptionHandler { _, exception ->
        loading.value = false
        ready.value = true
        errorMessage.value = "Falha inesperada: ${exception.message ?: "erro desconhecido"}"
    }

    private val selectedCollectionId = MutableStateFlow<Int?>(null)
    private val ready = MutableStateFlow(false)
    private val loading = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val collections = repository.observeCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val cards = selectedCollectionId.flatMapLatest { collectionId ->
        if (collectionId == null) {
            kotlinx.coroutines.flow.flowOf(emptyList())
        } else {
            repository.observeCards(collectionId)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<MainUiState> = combine(
        listOf<Flow<*>>(
            collections,
            selectedCollectionId,
            cards,
            ready,
            loading,
            errorMessage
        )
    ) { values ->
        MainUiState(
            collections = values[0] as List<CollectionEntity>,
            selectedCollectionId = values[1] as Int?,
            cards = values[2] as List<CardEntity>,
            ready = values[3] as Boolean,
            loading = values[4] as Boolean,
            errorMessage = values[5] as String?
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MainUiState())

    init {
        bootstrapSeed()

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
            errorMessage.value = null
            try {
                withTimeout(45000L) {
                    repository.ensureSeedLoaded(getApplication())
                }
            } catch (_: TimeoutCancellationException) {
                errorMessage.value = "Tempo limite ao carregar base offline. Toque em Recarregar Base."
            } catch (exception: Exception) {
                errorMessage.value = "Falha ao carregar offline_seed.json: ${exception.message}"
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

    fun clearError() {
        errorMessage.update { null }
    }
}
