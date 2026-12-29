package com.texupdate.tcgcollection.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.texupdate.tcgcollection.R
import com.texupdate.tcgcollection.data.MoneyUpdate

/** UI-only representation; the host maps Pokémon data to this type. */
data class PokemonCollectionItem(
    val id: String,
    val name: String,
    val year: Int,
    val totalCards: Int? = null,
    val ownedCards: Int? = null
)

sealed interface PokemonCollectionsContent {
    data object Loading : PokemonCollectionsContent
    data object Error : PokemonCollectionsContent
    data class Ready(val collections: List<PokemonCollectionItem>) : PokemonCollectionsContent
}

data class PokemonCardItem(
    val id: String,
    val name: String,
    val localId: String,
    val imageUrl: String?,
    val quantity: Int,
    val purchasePrice: Double? = null,
    val currentValue: Double? = null
)

sealed interface PokemonCardsContent {
    data object Loading : PokemonCardsContent
    data object Error : PokemonCardsContent
    data class Ready(val cards: List<PokemonCardItem>) : PokemonCardsContent
}

@Composable
fun GameChoiceScreen(onOpenYugioh: () -> Unit, onOpenPokemon: () -> Unit) {
    PokemonBackground {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                stringResource(R.string.game_choice_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Text(
                stringResource(R.string.game_choice_prompt),
                modifier = Modifier.padding(vertical = 24.dp),
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Button(onClick = onOpenYugioh, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(stringResource(R.string.game_choice_yugioh))
            }
            Text("Yu-Gi-Oh!", color = Color.White)
            ManualTotalText("yugioh", color = Color.White)
            Button(onClick = onOpenPokemon, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(stringResource(R.string.game_choice_pokemon))
            }
            Text("Pokémon", color = Color.White)
            ManualTotalText("pokemon", color = Color.White)
        }
    }
}

/**
 * The host owns the selected year and loading state, and handles Pokémon-only navigation.
 * Only collections belonging to the selected year are displayed.
 */
@Composable
fun PokemonCollectionsScreen(
    selectedYear: Int,
    content: PokemonCollectionsContent,
    onYearSelected: (Int) -> Unit,
    onCollectionSelected: (String) -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit
) {
    val yearListState = rememberLazyListState(
        initialFirstVisibleItemIndex = (selectedYear - 2014).coerceIn(0, 12)
    )
    LaunchedEffect(selectedYear) {
        yearListState.animateScrollToItem((selectedYear - 2014).coerceIn(0, 12))
    }
    Scaffold(containerColor = Color.Transparent) { innerPadding ->
        PokemonBackground {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text(
                        stringResource(R.string.pokemon_collections_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(stringResource(R.string.pokemon_collections_years), color = Color.White)
                    TextButton(onClick = onBack) {
                        Text(stringResource(R.string.pokemon_collections_home), color = Color.White)
                    }
                }
                item {
                    LazyRow(state = yearListState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items((2014..2026).toList()) { year ->
                            FilterChip(
                                selected = year == selectedYear,
                                onClick = { onYearSelected(year) },
                                label = { Text(year.toString()) }
                            )
                        }
                    }
                }
                item {
                    Text(
                        stringResource(R.string.pokemon_collections_year, selectedYear),
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                }
                when (content) {
                    PokemonCollectionsContent.Loading -> item {
                        Text(stringResource(R.string.pokemon_collections_loading), color = Color.White)
                    }
                    PokemonCollectionsContent.Error -> item {
                        Column {
                            Text(stringResource(R.string.pokemon_collections_error), color = Color.White)
                            Button(onClick = onRetry) {
                                Text(stringResource(R.string.pokemon_collections_retry))
                            }
                        }
                    }
                    is PokemonCollectionsContent.Ready -> {
                        val collections = content.collections.filter { it.year == selectedYear }
                        if (collections.isEmpty()) {
                            item { Text(stringResource(R.string.pokemon_collections_empty), color = Color.White) }
                        } else {
                            items(collections, key = { it.id }) { collection ->
                                Card(Modifier.fillMaxWidth().clickable { onCollectionSelected(collection.id) }) {
                                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                        Text(collection.name, style = MaterialTheme.typography.titleMedium)
                                        collection.totalCards?.let {
                                            Text(stringResource(R.string.pokemon_collections_card_count, it))
                                        }
                                        collection.ownedCards?.let {
                                            Text(stringResource(R.string.pokemon_collections_owned_count, it))
                                        }
                                        ManualTotalText("pokemon", collection.id)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PokemonCardsScreen(
    collectionId: String,
    collectionName: String,
    content: PokemonCardsContent,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onQuantityChange: (String, Int) -> Unit,
    onSaveValues: suspend (String, MoneyUpdate, MoneyUpdate) -> Unit,
    operationError: String?,
    onDismissError: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingValues by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf(1) }
    val pageSize = 50
    val visibleCards = remember(content, query) {
        (content as? PokemonCardsContent.Ready)?.cards.orEmpty().filter {
            it.name.contains(query.trim(), ignoreCase = true) ||
                it.localId.contains(query.trim(), ignoreCase = true)
        }
    }
    val pageCount = ((visibleCards.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val currentPage = page.coerceIn(1, pageCount)
    val pageCards = visibleCards.drop((currentPage - 1) * pageSize).take(pageSize)
    Scaffold(containerColor = Color.Transparent) { innerPadding ->
        PokemonBackground {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text(
                        collectionName,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    TextButton(onClick = onBack) {
                        Text(stringResource(R.string.pokemon_cards_back), color = Color.White)
                    }
                    Text("Gerenciar cartas Pokémon", color = Color.White)
                    // O total inclui toda a coleção, não apenas a busca/página.
                    ManualTotalText("pokemon", collectionId, Color.White)
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it; page = 1 },
                        label = { Text(stringResource(R.string.pokemon_cards_search)) },
                        singleLine = true,
                        colors = searchFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    operationError?.let {
                        Text(it, color = Color.White)
                        TextButton(onClick = onDismissError) { Text("Fechar", color = Color.White) }
                    }
                }
                when (content) {
                    PokemonCardsContent.Loading -> item {
                        Text(stringResource(R.string.pokemon_cards_loading), color = Color.White)
                    }
                    PokemonCardsContent.Error -> item {
                        Column {
                            Text(stringResource(R.string.pokemon_cards_error), color = Color.White)
                            Button(onClick = onRetry) {
                                Text(stringResource(R.string.pokemon_collections_retry))
                            }
                        }
                    }
                    is PokemonCardsContent.Ready -> {
                        if (visibleCards.isEmpty()) {
                            item {
                                Text(
                                    stringResource(if (content.cards.isEmpty()) R.string.pokemon_cards_empty else R.string.pokemon_cards_empty_search),
                                    color = Color.White
                                )
                            }
                        } else {
                            items(pageCards, key = { it.id }) { card ->
                                Card(Modifier.fillMaxWidth().clickable { selectedId = card.id }) {
                                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        if (!card.imageUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = card.imageUrl,
                                                contentDescription = card.name,
                                                modifier = Modifier.weight(0.3f).height(125.dp),
                                                contentScale = ContentScale.Fit
                                            )
                                        }
                                        Column(Modifier.weight(0.7f)) {
                                            Text(card.name, style = MaterialTheme.typography.titleMedium)
                                            Text(stringResource(R.string.pokemon_cards_number, card.localId))
                                            Text(stringResource(R.string.pokemon_cards_quantity, card.quantity))
                                            Text("Compra/un.: ${formatUnit(card.purchasePrice)}")
                                            Text("Atual/un.: ${formatUnit(card.currentValue)}")
                                        }
                                    }
                                }
                            }
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (currentPage > 1) Button(onClick = { page = currentPage - 1 }) { Text("Anterior") }
                                    Text("Página $currentPage de $pageCount", color = Color.White)
                                    if (currentPage < pageCount) Button(onClick = { page = currentPage + 1 }) { Text("Próxima") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
                val selectedIndex = visibleCards.indexOfFirst { it.id == selectedId }
                val selected = visibleCards.getOrNull(selectedIndex)
                if (selected != null) {
                    AlertDialog(
                        onDismissRequest = { selectedId = null },
                        title = { Text(selected.name) },
                        text = {
                            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                                AsyncImage(
                                    model = selected.imageUrl,
                                    contentDescription = selected.name,
                                    modifier = Modifier.fillMaxWidth().height(260.dp).pointerInput(visibleCards, selectedIndex) {
                                        var distance = 0f
                                        detectHorizontalDragGestures(
                                            onHorizontalDrag = { change, amount -> change.consume(); distance += amount },
                                            onDragEnd = {
                                                if (distance > 64.dp.toPx() && selectedIndex > 0) selectedId = visibleCards[selectedIndex - 1].id
                                                else if (distance < -64.dp.toPx() && selectedIndex < visibleCards.lastIndex) selectedId = visibleCards[selectedIndex + 1].id
                                                distance = 0f
                                            },
                                            onDragCancel = { distance = 0f }
                                        )
                                    },
                                    contentScale = ContentScale.Fit
                                )
                                Text(stringResource(R.string.card_zoom_position, selectedIndex + 1, visibleCards.size))
                                Text(stringResource(R.string.card_zoom_swipe_hint))
                                Text(stringResource(R.string.pokemon_cards_number, selected.localId))
                                Text(stringResource(R.string.pokemon_cards_quantity, selected.quantity))
                                Text("Compra por unidade: ${formatUnit(selected.purchasePrice)}")
                                Text("Atual por unidade: ${formatUnit(selected.currentValue)}")
                                TextButton(onClick = { editingValues = true }) { Text("Editar valores") }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (selectedIndex > 0) Button(onClick = { selectedId = visibleCards[selectedIndex - 1].id }) { Text("Anterior") }
                                    if (selectedIndex < visibleCards.lastIndex) Button(onClick = { selectedId = visibleCards[selectedIndex + 1].id }) { Text("Próxima") }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (selected.quantity > 0) Button(onClick = { onQuantityChange(selected.id, -1) }) { Text("−") }
                                    if (selected.quantity < Int.MAX_VALUE) Button(onClick = { onQuantityChange(selected.id, 1) }) {
                                        Text(stringResource(R.string.pokemon_cards_add))
                                    }
                                }
                                operationError?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
                            }
                        },
                        confirmButton = { TextButton(onClick = { selectedId = null }) { Text(stringResource(R.string.pokemon_cards_close)) } }
                    )
                    if (editingValues) {
                        ManualValuesDialog(
                            id = selected.id, name = selected.name,
                            purchasePrice = selected.purchasePrice, currentValue = selected.currentValue,
                            onDismiss = { editingValues = false },
                            onSave = { purchase, current -> onSaveValues(selected.id, purchase, current) }
                        )
        }
    }
}

@Composable
private fun PokemonBackground(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.yugioh_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)))
        content()
    }
}
