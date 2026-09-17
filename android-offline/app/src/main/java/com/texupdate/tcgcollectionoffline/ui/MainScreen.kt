package com.texupdate.tcgcollectionoffline.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.texupdate.tcgcollectionoffline.BuildConfig
import com.texupdate.tcgcollectionoffline.data.CardEntity
import kotlinx.coroutines.launch

private fun resolveImageModel(card: CardEntity): String? {
    if (!BuildConfig.USE_OFFLINE_ASSETS) {
        val passCode = card.cardNumber?.trim().orEmpty()
        if (passCode.isNotBlank()) {
            return "https://images.ygoprodeck.com/images/cards/${passCode}.jpg"
        }

        val imageUrl = card.imagePath?.trim().orEmpty()
        if (imageUrl.startsWith("http://") || imageUrl.startsWith("https://")) {
            return imageUrl
        }

        return null
    }

    val raw = card.imagePath?.trim().orEmpty()
    if (raw.isBlank()) return null
    if (raw.startsWith("http://") || raw.startsWith("https://") || raw.startsWith("file:///")) return raw
    return "file:///android_asset/${raw.removePrefix("/")}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.errorMessage) {
        val message = state.errorMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        vm.clearError()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(if (BuildConfig.USE_OFFLINE_ASSETS) "TCG Offline" else "TCG Online")
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbar) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .padding(12.dp)
        ) {
            CollectionPicker(
                selectedCollectionId = state.selectedCollectionId,
                state = state,
                onSelect = vm::selectCollection
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (state.loading) {
                Text("Carregando base offline...")
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = vm::retryLoadSeed) {
                    Text("Recarregar Base")
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (!state.ready) {
                return@Column
            }

            if (state.collections.isEmpty()) {
                Text("Nenhuma colecao carregada na base offline.")
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = vm::retryLoadSeed) {
                    Text("Tentar Novamente")
                }
                return@Column
            }

            if (state.cards.isEmpty()) {
                Text("Nenhuma carta encontrada para a colecao selecionada.")
                return@Column
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.cards, key = { it.id }) { card ->
                    CardRow(
                        card = card,
                        onIncrement = {
                            vm.incrementCard(card.id)
                            scope.launch { snackbar.showSnackbar("+1 em ${card.name}") }
                        },
                        onDecrement = {
                            vm.decrementCard(card.id)
                            scope.launch { snackbar.showSnackbar("-1 em ${card.name}") }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CollectionPicker(
    selectedCollectionId: Int?,
    state: MainUiState,
    onSelect: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = state.collections.firstOrNull { it.id == selectedCollectionId }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text("Colecao", style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(selected?.name ?: "Selecione")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            state.collections.forEach { collection ->
                DropdownMenuItem(
                    text = { Text("${collection.name} (${collection.totalCards})") },
                    onClick = {
                        onSelect(collection.id)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun CardRow(
    card: CardEntity,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AsyncImage(
                model = resolveImageModel(card),
                contentDescription = card.name,
                modifier = Modifier
                    .height(96.dp)
                    .fillMaxWidth(0.30f),
                contentScale = ContentScale.Fit
            )

            Column(modifier = Modifier.weight(1f)) {
                Text("#${card.collectionNumber} ${card.name}", fontWeight = FontWeight.SemiBold)
                Text("Origem: ${card.tipoOrigem}")
                Text("Qtd: ${card.quantity}")
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = onDecrement) { Text("-") }
                Button(onClick = onIncrement) { Text("+") }
            }
        }
    }
}
