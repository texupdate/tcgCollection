package com.texupdate.tcgcollection.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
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
fun FoldersScreen(onBack: () -> Unit, vm: MainViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var selectedCardId by rememberSaveable { mutableStateOf<Int?>(null) }
    var folderMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(state.errorMessage) {
        val message = state.errorMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        vm.clearError()
    }
    LaunchedEffect(selectedCardId, state.folderCards) {
        if (selectedCardId != null && state.folderCards.none { it.id == selectedCardId }) selectedCardId = null
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.folders_title)) },
                actions = { TextButton(onClick = onBack) { Text(stringResource(R.string.navigation_home)) } }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbar) }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
            Image(painterResource(R.drawable.yugioh_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
            Column(Modifier.fillMaxSize().padding(innerPadding).padding(12.dp)) {
                if (state.folderNames.isEmpty()) {
                    Text(
                        stringResource(if (!state.ready || state.loading) R.string.collections_loading else R.string.folders_empty),
                        color = Color.White
                    )
                    return@Column
                }
                OutlinedButton(onClick = { folderMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(state.selectedFolderName ?: stringResource(R.string.folders_select))
                }
                DropdownMenu(folderMenuExpanded, onDismissRequest = { folderMenuExpanded = false }) {
                    state.folderNames.forEach { folderName ->
                        DropdownMenuItem(
                            text = { Text(folderName) },
                            onClick = { vm.selectFolder(folderName); folderMenuExpanded = false }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.folderCardsQuery,
                    onValueChange = vm::setFolderCardsQuery,
                    label = { Text(stringResource(R.string.folders_search_label)) },
                    singleLine = true,
                    trailingIcon = {
                        if (state.folderCardsQuery.isNotEmpty()) TextButton(onClick = { vm.setFolderCardsQuery("") }) {
                            Text(stringResource(R.string.cards_search_clear))
                        }
                    },
                    colors = searchFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                when {
                    !state.ready || state.loading -> Text(stringResource(R.string.collections_loading), color = Color.White)
                    state.folderCards.isEmpty() -> Text(stringResource(R.string.folders_empty_cards), color = Color.White)
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.folderCards, key = { it.id }) { card ->
                            val collectionName = state.collections.firstOrNull { it.id == card.collectionId }?.name.orEmpty()
                            CardRow(
                                card = card,
                                subtitle = collectionName,
                                onClick = { selectedCardId = card.id },
                                onIncrement = { vm.incrementCard(card.id) },
                                onDecrement = { vm.decrementCard(card.id) }
                            )
                        }
                    }
                }
            }
        }
    }
    selectedCardId?.let { cardId ->
        CardZoomDialog(state.folderCards, cardId, { selectedCardId = it }, { selectedCardId = null },
            vm::incrementCard, vm::decrementCard, vm::toggleCardOrigem)
    }
}
