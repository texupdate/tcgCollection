package com.texupdate.tcgcollection.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.texupdate.tcgcollection.R
import com.texupdate.tcgcollection.data.CardEntity
import kotlinx.coroutines.launch

internal fun resolveCardImageModel(card: CardEntity): String? {
    val passCode = card.cardNumber?.trim().orEmpty()
    if (passCode.isNotBlank()) return "https://images.ygoprodeck.com/images/cards/${passCode}.jpg"
    val imageUrl = card.imagePath?.trim().orEmpty()
    return imageUrl.takeIf { it.startsWith("http://") || it.startsWith("https://") }
}

@Composable
internal fun searchFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    disabledTextColor = Color.White,
    focusedPlaceholderColor = Color.White,
    unfocusedPlaceholderColor = Color.White,
    disabledPlaceholderColor = Color.White,
    focusedLabelColor = Color.White,
    unfocusedLabelColor = Color.White,
    disabledLabelColor = Color.White,
    cursorColor = Color.White,
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    disabledContainerColor = Color.Transparent
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    vm: MainViewModel = viewModel(),
    onOpenCollections: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    val state by vm.uiState.collectAsState()
    var selectedCardId by rememberSaveable { mutableStateOf<Int?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.errorMessage) {
        val message = state.errorMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        vm.clearError()
    }
    LaunchedEffect(selectedCardId, state.cards) {
        if (selectedCardId != null && state.cards.none { it.id == selectedCardId }) selectedCardId = null
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.launcher_collection_cards)) },
                actions = {
                    TextButton(onClick = onOpenCollections) { Text(stringResource(R.string.collections_open_action)) }
                    TextButton(onClick = onBack) { Text(stringResource(R.string.navigation_home)) }
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbar) }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            Image(painterResource(R.drawable.yugioh_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
            Column(Modifier.fillMaxSize().padding(innerPadding).padding(12.dp)) {
                CollectionPicker(state.selectedCollectionId, state, vm::selectCollection)
                state.selectedCollectionId?.let { ManualTotalText("yugioh", it.toString(), Color.White) }
                Spacer(Modifier.height(8.dp))
                if (state.loading) {
                    Text(stringResource(R.string.collections_loading))
                    OutlinedButton(onClick = vm::retryLoadSeed) { Text("Recarregar Base") }
                }
                if (!state.ready) return@Column
                if (state.collections.isEmpty()) {
                    Text(stringResource(R.string.collections_empty))
                    OutlinedButton(onClick = vm::retryLoadSeed) { Text("Tentar Novamente") }
                    return@Column
                }
                if (state.cards.isEmpty()) {
                    Text("Nenhuma carta encontrada para a colecao selecionada.", color = Color.White)
                    return@Column
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.cards, key = { it.id }) { card ->
                        CardRow(
                            card, { selectedCardId = card.id },
                            { vm.incrementCard(card.id); scope.launch { snackbar.showSnackbar("+1 em ${card.name}") } },
                            { vm.decrementCard(card.id); scope.launch { snackbar.showSnackbar("-1 em ${card.name}") } },
                            compact = true
                        )
                    }
                }
            }
        }
    }
    selectedCardId?.let { cardId ->
        CardZoomDialog(state.cards, cardId, { selectedCardId = it }, { selectedCardId = null },
            vm::incrementCard, vm::decrementCard, vm::toggleCardOrigem)
    }
}

@Composable
private fun CollectionPicker(selectedCollectionId: Int?, state: MainUiState, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selected = state.collections.firstOrNull { it.id == selectedCollectionId }
    Column(Modifier.fillMaxWidth()) {
        Text("Colecao", style = MaterialTheme.typography.labelLarge, color = Color.White)
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(selected?.name ?: "Selecione", color = Color.White)
        }
        DropdownMenu(
            expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(Color(0xFF1B1B1F))
        ) {
            state.collections.forEach { collection ->
                DropdownMenuItem(
                    text = { Text("${collection.name} (${collection.totalCards})", color = Color.White) },
                    onClick = { onSelect(collection.id); expanded = false }
                )
            }
        }
    }
}

@Composable
internal fun CardRow(
    card: CardEntity,
    onClick: () -> Unit,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    subtitle: String? = null,
    compact: Boolean = false
) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().padding(if (compact) 8.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
        ) {
            AsyncImage(
                model = resolveCardImageModel(card),
                contentDescription = card.name,
                modifier = if (compact) Modifier.size(width = 64.dp, height = 84.dp)
                else Modifier.height(96.dp).fillMaxWidth(0.30f),
                contentScale = ContentScale.Fit
            )
            Column(Modifier.weight(1f)) {
                Text(
                    "#${card.collectionNumber} ${card.name}",
                    style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (compact) 2 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis
                )
                subtitle?.let {
                    Text(
                        it,
                        style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge,
                        maxLines = if (compact) 2 else Int.MAX_VALUE,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    "Origem: ${card.tipoOrigem}",
                    style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge
                )
                Text(
                    "Qtd: ${card.quantity}",
                    style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge
                )
            }
            if (compact) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Button(onClick = onDecrement) { Text("-") }
                    Button(onClick = onIncrement) { Text("+") }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = onDecrement) { Text("-") }
                    Button(onClick = onIncrement) { Text("+") }
                }
            }
        }
    }
}

@Composable
internal fun CardZoomDialog(
    cards: List<CardEntity>,
    selectedCardId: Int,
    onSelectCard: (Int) -> Unit,
    onDismiss: () -> Unit,
    onIncrement: (Int) -> Unit,
    onDecrement: (Int) -> Unit,
    onToggleOrigem: (CardEntity) -> Unit
) {
    val selectedIndex = cards.indexOfFirst { it.id == selectedCardId }
    val card = cards.getOrNull(selectedIndex) ?: return
    val cardIds = remember(cards) { cards.map { it.id } }
    val selectCardState = rememberUpdatedState(onSelectCard)
    val repository = uiRepository()
    var editingValues by rememberSaveable(card.id) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(card.name, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                AsyncImage(
                    model = resolveCardImageModel(card),
                    contentDescription = card.name,
                    modifier = Modifier.size(width = 220.dp, height = 310.dp).pointerInput(cardIds, selectedIndex) {
                        var dragDistance = 0f
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, amount -> change.consume(); dragDistance += amount },
                            onDragEnd = {
                                val threshold = 64.dp.toPx()
                                if (dragDistance > threshold && selectedIndex > 0) {
                                    selectCardState.value(cardIds[selectedIndex - 1])
                                } else if (dragDistance < -threshold && selectedIndex < cardIds.lastIndex) {
                                    selectCardState.value(cardIds[selectedIndex + 1])
                                }
                                dragDistance = 0f
                            },
                            onDragCancel = { dragDistance = 0f }
                        )
                    },
                    contentScale = ContentScale.Fit
                )
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.card_zoom_position, selectedIndex + 1, cards.size))
                Text(stringResource(R.string.card_zoom_swipe_hint))
                Text("Numero: #${card.collectionNumber}")
                Text(stringResource(R.string.card_zoom_passcode, card.cardNumber ?: "-"))
                Text("Origem: ${card.tipoOrigem}")
                Text("Compra por unidade: ${formatUnit(card.purchasePrice)}")
                Text("Atual por unidade: ${formatUnit(card.currentValue)}")
                TextButton(onClick = { editingValues = true }) { Text("Editar valores") }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { onSelectCard(cardIds[selectedIndex - 1]) },
                        enabled = selectedIndex > 0
                    ) { Text(stringResource(R.string.manage_cards_previous)) }
                    Button(
                        onClick = { onSelectCard(cardIds[selectedIndex + 1]) },
                        enabled = selectedIndex < cardIds.lastIndex
                    ) { Text(stringResource(R.string.manage_cards_next)) }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(onClick = { onDecrement(card.id) }) { Text("-") }
                    Text("Qtd: ${card.quantity}", fontWeight = FontWeight.SemiBold)
                    Button(onClick = { onIncrement(card.id) }) { Text("+") }
                }
                OutlinedButton(onClick = { onToggleOrigem(card) }) { Text("Alternar Orica/Konami") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } }
    )
    if (editingValues) {
        ManualValuesDialog(
            id = card.id.toString(), name = card.name,
            purchasePrice = card.purchasePrice, currentValue = card.currentValue,
            onDismiss = { editingValues = false },
            onSave = { purchase, current ->
                check(repository.updateCardInventory(card.id, purchase = purchase, current = current) == 1) { "Carta não encontrada." }
            }
        )
    }
}
