package com.texupdate.tcgcollection

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.texupdate.tcgcollection.ui.CollectionsScreen
import com.texupdate.tcgcollection.ui.LauncherScreen
import com.texupdate.tcgcollection.ui.MainScreen
import com.texupdate.tcgcollection.ui.ManageCardsScreen

private const val SCREEN_LAUNCHER = "launcher"
private const val SCREEN_COLLECTION_CARDS = "collection_cards"
private const val SCREEN_MANAGE_CARDS = "manage_cards"
private const val SCREEN_COLLECTIONS = "collections"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface {
                    var activeScreen by rememberSaveable { mutableStateOf(SCREEN_LAUNCHER) }
                    var collectionsReturnScreen by rememberSaveable { mutableStateOf(SCREEN_COLLECTION_CARDS) }
                    BackHandler(enabled = activeScreen != SCREEN_LAUNCHER) {
                        activeScreen = if (activeScreen == SCREEN_COLLECTIONS) collectionsReturnScreen else SCREEN_LAUNCHER
                    }
                    when (activeScreen) {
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
                            onOpenManageCards = { activeScreen = SCREEN_MANAGE_CARDS }
                        )
                    }
                }
            }
        }
    }
}
