package com.texupdate.tcgcollection

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.texupdate.tcgcollection.ui.CollectionsScreen
import com.texupdate.tcgcollection.ui.GameChoiceScreen
import com.texupdate.tcgcollection.ui.LauncherScreen
import com.texupdate.tcgcollection.ui.MainScreen
import com.texupdate.tcgcollection.ui.MainViewModel
import com.texupdate.tcgcollection.ui.ManageCardsScreen
import com.texupdate.tcgcollection.ui.PokemonCardsRoute
import com.texupdate.tcgcollection.ui.PokemonCollectionsRoute

private const val SCREEN_GAME_CHOICE = "game_choice"
private const val SCREEN_LAUNCHER = "launcher"
private const val SCREEN_COLLECTION_CARDS = "collection_cards"
private const val SCREEN_MANAGE_CARDS = "manage_cards"
private const val SCREEN_COLLECTIONS = "collections"
private const val SCREEN_POKEMON_COLLECTIONS = "pokemon_collections"
private const val SCREEN_POKEMON_CARDS = "pokemon_cards"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface {
                    var activeScreen by rememberSaveable { mutableStateOf(SCREEN_GAME_CHOICE) }
                    var collectionsReturnScreen by rememberSaveable { mutableStateOf(SCREEN_COLLECTION_CARDS) }
                    var pokemonYear by rememberSaveable { mutableStateOf(2026) }
                    var pokemonSetId by rememberSaveable { mutableStateOf("") }
                    var pokemonSetName by rememberSaveable { mutableStateOf("") }
                    val mainViewModel: MainViewModel = viewModel()
                    val seedStatus by mainViewModel.seedStatus.collectAsState()
                    BackHandler(enabled = activeScreen != SCREEN_GAME_CHOICE) {
                        activeScreen = when (activeScreen) {
                            SCREEN_COLLECTIONS -> collectionsReturnScreen
                            SCREEN_POKEMON_CARDS -> SCREEN_POKEMON_COLLECTIONS
                            SCREEN_POKEMON_COLLECTIONS, SCREEN_LAUNCHER -> SCREEN_GAME_CHOICE
                            else -> SCREEN_LAUNCHER
                        }
                    }
                    when (activeScreen) {
                        SCREEN_GAME_CHOICE -> GameChoiceScreen(
                            onOpenYugioh = { activeScreen = SCREEN_LAUNCHER },
                            onOpenPokemon = { activeScreen = SCREEN_POKEMON_COLLECTIONS }
                        )
                        SCREEN_POKEMON_COLLECTIONS -> PokemonCollectionsRoute(
                            selectedYear = pokemonYear,
                            seedStatus = seedStatus,
                            onYearSelected = { pokemonYear = it },
                            onCollectionSelected = { id, name ->
                                pokemonSetId = id
                                pokemonSetName = name
                                activeScreen = SCREEN_POKEMON_CARDS
                            },
                            onBack = { activeScreen = SCREEN_GAME_CHOICE },
                            onRetrySeed = mainViewModel::retryLoadSeed
                        )
                        SCREEN_POKEMON_CARDS -> PokemonCardsRoute(
                            collectionId = pokemonSetId,
                            collectionName = pokemonSetName,
                            seedStatus = seedStatus,
                            onBack = { activeScreen = SCREEN_POKEMON_COLLECTIONS },
                            onRetrySeed = mainViewModel::retryLoadSeed
                        )
                        SCREEN_COLLECTION_CARDS -> MainScreen(
                            onOpenCollections = {
                                collectionsReturnScreen = SCREEN_COLLECTION_CARDS
                                activeScreen = SCREEN_COLLECTIONS
                            },
                            onBack = { activeScreen = SCREEN_LAUNCHER }
                        )
                        SCREEN_MANAGE_CARDS -> ManageCardsScreen(onBack = { activeScreen = SCREEN_LAUNCHER })
                        SCREEN_COLLECTIONS -> CollectionsScreen(
                            onBack = { activeScreen = collectionsReturnScreen },
                            onCollectionSelected = { activeScreen = SCREEN_COLLECTION_CARDS }
                        )
                        else -> LauncherScreen(
                            onOpenCollections = {
                                collectionsReturnScreen = SCREEN_LAUNCHER
                                activeScreen = SCREEN_COLLECTIONS
                            },
                            onOpenCollectionCards = { activeScreen = SCREEN_COLLECTION_CARDS },
                            onOpenManageCards = { activeScreen = SCREEN_MANAGE_CARDS },
                            onBackToGames = { activeScreen = SCREEN_GAME_CHOICE }
                        )
                    }
                }
            }
        }
    }
}
