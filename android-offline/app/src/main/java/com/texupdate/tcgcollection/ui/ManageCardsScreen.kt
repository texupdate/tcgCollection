package com.texupdate.tcgcollection.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.texupdate.tcgcollection.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageCardsScreen(onBack: () -> Unit, vm: MainViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var selectedCardId by rememberSaveable { mutableStateOf<Int?>(null) }
    val pageCount = ((state.managedCardsCount + MANAGED_CARDS_PAGE_SIZE - 1) / MANAGED_CARDS_PAGE_SIZE).coerceAtLeast(1)

    LaunchedEffect(state.errorMessage) {
        val message = state.errorMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        vm.clearError()
    }
    LaunchedEffect(state.managedCardsPage, pageCount) {
        if (state.managedCardsPage > pageCount) vm.setManagedCardsPage(pageCount)
    }
    LaunchedEffect(selectedCardId, state.managedCards) {
        if (selectedCardId != null && state.managedCards.none { it.id == selectedCardId }) selectedCardId = null
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.manage_cards_title)) },
                actions = { TextButton(onClick = onBack) { Text(stringResource(R.string.navigation_home)) } }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbar) }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
            Image(painterResource(R.drawable.yugioh_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
            Column(Modifier.fillMaxSize().padding(innerPadding).padding(12.dp)) {
                ManualTotalText("yugioh", color = Color.White)
                OutlinedTextField(
                    value = state.managedCardsQuery,
                    onValueChange = vm::setManagedCardsQuery,
                    label = { Text(stringResource(R.string.manage_cards_search_label)) },
                    singleLine = true,
                    trailingIcon = {
                        if (state.managedCardsQuery.isNotEmpty()) TextButton(onClick = { vm.setManagedCardsQuery("") }) {
                            Text(stringResource(R.string.cards_search_clear))
                        }
                    },
                    colors = searchFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                when {
                    !state.ready || state.loading -> Text(stringResource(R.string.collections_loading), color = Color.White)
                    state.managedCardsCount == 0 -> Text(
                        if (state.managedCardsQuery.isBlank()) stringResource(R.string.manage_cards_empty)
                        else stringResource(R.string.manage_cards_empty_search, state.managedCardsQuery.trim()),
                        color = Color.White
                    )
                    else -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(state.managedCards, key = { it.id }) { card ->
                                val collection = state.collections.firstOrNull { it.id == card.collectionId }
                                CardRow(
                                    card = card,
                                    subtitle = buildString {
                                        collection?.let { append("${it.name} - ${it.folderName} ? ") }
                                        append("Passcode: ${card.cardNumber ?: "-"} | Raridade: ${card.rarity ?: "-"}")
                                    },
                                    onClick = { selectedCardId = card.id },
                                    onIncrement = { vm.incrementCard(card.id) },
                                    onDecrement = { vm.decrementCard(card.id) },
                                    compact = true
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Button(
                                onClick = { vm.setManagedCardsPage(state.managedCardsPage - 1) },
                                enabled = state.managedCardsPage > 1
                            ) { Text(stringResource(R.string.manage_cards_previous)) }
                            Text(
                                stringResource(R.string.manage_cards_page, state.managedCardsPage, pageCount),
                                modifier = Modifier.padding(top = 12.dp),
                                color = Color.White
                            )
                            Button(
                                onClick = { vm.setManagedCardsPage(state.managedCardsPage + 1) },
                                enabled = state.managedCardsPage < pageCount
                            ) { Text(stringResource(R.string.manage_cards_next)) }
                        }
                    }
                }
            }
        }
    }
    selectedCardId?.let { cardId ->
        CardZoomDialog(state.managedCards, cardId, { selectedCardId = it }, { selectedCardId = null },
            vm::incrementCard, vm::decrementCard, vm::toggleCardOrigem)
    }
}
