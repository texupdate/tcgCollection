package com.texupdate.tcgcollection.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.texupdate.tcgcollection.data.SeedRepository
import com.texupdate.tcgcollection.data.TcgDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
private fun pokemonRepository(): SeedRepository {
    val context = LocalContext.current.applicationContext
    return remember(context) { SeedRepository(TcgDatabase.getInstance(context).tcgDao()) }
}

@Composable
fun PokemonCollectionsRoute(
    selectedYear: Int,
    seedStatus: SeedLoadStatus,
    onYearSelected: (Int) -> Unit,
    onCollectionSelected: (String, String) -> Unit,
    onBack: () -> Unit,
    onRetrySeed: () -> Unit
) {
    val repository = pokemonRepository()
    var retry by remember { mutableIntStateOf(0) }
    var content by remember(selectedYear) {
        mutableStateOf<PokemonCollectionsContent>(PokemonCollectionsContent.Loading)
    }

    LaunchedEffect(selectedYear, seedStatus, retry) {
        content = when (seedStatus) {
            SeedLoadStatus.LOADING -> PokemonCollectionsContent.Loading
            SeedLoadStatus.ERROR -> PokemonCollectionsContent.Error
            SeedLoadStatus.READY -> PokemonCollectionsContent.Loading
        }
        if (seedStatus == SeedLoadStatus.READY) {
            try {
                repository.observePokemonSummaries(selectedYear).collect { summaries ->
                    content = PokemonCollectionsContent.Ready(summaries.mapNotNull { summary ->
                        val year = summary.releaseDate.take(4).toIntOrNull()
                        if (year == null) null else PokemonCollectionItem(
                            id = summary.id,
                            name = summary.name,
                            year = year,
                            totalCards = summary.totalCards,
                            ownedCards = summary.ownedCards
                        )
                    })
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                content = PokemonCollectionsContent.Error
            }
        }
    }
    PokemonCollectionsScreen(
        selectedYear = selectedYear,
        content = content,
        onYearSelected = onYearSelected,
        onCollectionSelected = { id ->
            val collection = (content as? PokemonCollectionsContent.Ready)
                ?.collections?.firstOrNull { it.id == id }
            if (collection != null) onCollectionSelected(collection.id, collection.name)
        },
        onBack = onBack,
        onRetry = { if (seedStatus == SeedLoadStatus.ERROR) onRetrySeed() else retry++ }
    )
}

@Composable
fun PokemonCardsRoute(
    collectionId: String,
    collectionName: String,
    seedStatus: SeedLoadStatus,
    onBack: () -> Unit,
    onRetrySeed: () -> Unit
) {
    val repository = pokemonRepository()
    val scope = rememberCoroutineScope()
    var operationError by remember(collectionId) { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var content by remember(collectionId) {
        mutableStateOf<PokemonCardsContent>(PokemonCardsContent.Loading)
    }

    LaunchedEffect(collectionId, seedStatus, retry) {
        content = when (seedStatus) {
            SeedLoadStatus.LOADING -> PokemonCardsContent.Loading
            SeedLoadStatus.ERROR -> PokemonCardsContent.Error
            SeedLoadStatus.READY -> PokemonCardsContent.Loading
        }
        if (seedStatus == SeedLoadStatus.READY) {
            try {
                repository.observePokemonCards(collectionId).collect { cards ->
                    content = PokemonCardsContent.Ready(cards.map {
                        PokemonCardItem(it.id, it.name, it.localId, it.imageUrl, it.quantity, it.purchasePrice, it.currentValue)
                    })
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                content = PokemonCardsContent.Error
            }
        }
    }
    PokemonCardsScreen(
        collectionId = collectionId,
        collectionName = collectionName,
        content = content,
        onBack = onBack,
        onRetry = { if (seedStatus == SeedLoadStatus.ERROR) onRetrySeed() else retry++ },
        onQuantityChange = { id, delta ->
            scope.launch {
                try {
                    operationError = null
                    val count = if (delta > 0) repository.incrementPokemon(id) else repository.decrementPokemon(id)
                    check(count == 1) { "Carta não encontrada." }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    operationError = "Não foi possível atualizar a quantidade. Tente novamente."
                }
            }
        },
        onSaveValues = { id, purchase, current ->
            check(repository.updatePokemonValues(id, purchase = purchase, current = current) == 1) { "Carta não encontrada." }
        },
        operationError = operationError,
        onDismissError = { operationError = null }
    )
}
