package com.texupdate.tcgcollection.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.texupdate.tcgcollection.R
import com.texupdate.tcgcollection.data.CollectionSummary
import java.util.Locale

private val PtBr = Locale("pt", "BR")

private const val COLLECTION_IMAGES_DIR = "collection_bkg"
private val COLLECTION_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

/**
 * Descobre dinamicamente as imagens em assets/collection_bkg.
 * Retorna mapa: nome em minusculas sem extensao -> nome real do arquivo.
 */
private fun loadCollectionImageIndex(context: android.content.Context): Map<String, String> {
    val files = runCatching { context.assets.list(COLLECTION_IMAGES_DIR) }.getOrNull().orEmpty()
    val index = HashMap<String, String>()
    for (file in files) {
        val ext = file.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext !in COLLECTION_IMAGE_EXTENSIONS) continue
        val key = file.substringBeforeLast('.').trim().lowercase(Locale.ROOT)
        if (key.isNotEmpty()) index.putIfAbsent(key, file)
    }
    return index
}

private fun formatPercent(value: Double): String = String.format(PtBr, "%.1f", value)

/**
 * Lista plana de colecoes (sem agrupar por pasta), com busca por nome/pasta.
 * Ao tocar numa colecao, ela e selecionada e a tela de cartas existente e aberta.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionsScreen(
    onBack: () -> Unit,
    onCollectionSelected: () -> Unit,
    vm: MainViewModel = viewModel()
) {
    val state by vm.uiState.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val collectionImages = remember { loadCollectionImageIndex(context) }
    var query by rememberSaveable { mutableStateOf(state.collectionQuery) }

    LaunchedEffect(Unit) {
        // Mantem VM e campo de busca alinhados apos recriacao da tela.
        vm.setCollectionQuery(query)
    }

    LaunchedEffect(state.errorMessage) {
        val message = state.errorMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        vm.clearError()
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.collections_title)) },
                actions = {
                    TextButton(onClick = onBack) {
                        Text(stringResource(R.string.collections_back))
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbar) }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(R.drawable.yugioh_bg),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f))
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(12.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        vm.setCollectionQuery(it)
                    },
                    label = { Text(stringResource(R.string.collections_search_label)) },
                    singleLine = true,
                    colors = searchFieldColors(),
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            TextButton(onClick = {
                                query = ""
                                vm.setCollectionQuery("")
                            }) {
                                Text(stringResource(R.string.collections_search_clear))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                val list = state.collectionSummaries
                val isSearching = query.isNotBlank()

                when {
                    !state.ready || (state.loading && list.isEmpty()) -> {
                        Text(
                            stringResource(R.string.collections_loading),
                            color = Color.White
                        )
                    }

                    list.isEmpty() -> {
                        Text(
                            text = if (isSearching) {
                                stringResource(R.string.collections_empty_search, query.trim())
                            } else {
                                stringResource(R.string.collections_empty)
                            },
                            color = Color.White
                        )
                    }

                    else -> {
                        Text(
                            stringResource(R.string.collections_count, list.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(list, key = { it.id }) { summary ->
                                CollectionSummaryRow(
                                    summary = summary,
                                    imageFile = collectionImages[summary.name.trim().lowercase(Locale.ROOT)],
                                    onClick = {
                                        vm.selectCollection(summary.id)
                                        onCollectionSelected()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionSummaryRow(
    summary: CollectionSummary,
    imageFile: String?,
    onClick: () -> Unit
) {
    val progress = (summary.completionPercent / 100.0).toFloat().coerceIn(0f, 1f)
    val missingRegistration = summary.totalCards - summary.cardCount

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = summary.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(
                            R.string.collections_folder_serie,
                            summary.folderName,
                            summary.serie
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    summary.description?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                CollectionThumbnail(
                    collectionName = summary.name,
                    imageFile = imageFile
                )
            }
            Spacer(modifier = Modifier.height(4.dp))

            ManualTotalText("yugioh", summary.id.toString())
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    stringResource(R.string.collections_cards_registered, summary.cardCount),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    stringResource(R.string.collections_cards_declared, summary.totalCards),
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    stringResource(R.string.collections_owned, summary.ownedCount, summary.cardCount),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    stringResource(R.string.collections_copies, summary.totalQuantity),
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            if (missingRegistration > 0) {
                Text(
                    stringResource(R.string.collections_missing_registration, missingRegistration),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    stringResource(
                        R.string.collections_completion,
                        formatPercent(summary.completionPercent)
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.collections_open_cards_hint),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

/**
 * Miniatura da colecao (80dp de largura, cantos arredondados). A altura acompanha as 3 primeiras
 * linhas de texto (ate 80dp) para nao esticar o card; a imagem e apenas cortada (Crop).
 * Sem arquivo correspondente em assets/collection_bkg, usa o placeholder yugioh_bg.
 */
@Composable
private fun CollectionThumbnail(
    collectionName: String,
    imageFile: String?
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .width(80.dp)
            .fillMaxHeight()
            .heightIn(max = 80.dp)
            .clip(shape)
    ) {
        if (imageFile != null) {
            AsyncImage(
                model = "file:///android_asset/$COLLECTION_IMAGES_DIR/$imageFile",
                contentDescription = stringResource(R.string.collections_image_description, collectionName),
                placeholder = painterResource(R.drawable.yugioh_bg),
                error = painterResource(R.drawable.yugioh_bg),
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        } else {
            Image(
                painter = painterResource(R.drawable.yugioh_bg),
                contentDescription = stringResource(R.string.collections_image_placeholder_description),
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}
