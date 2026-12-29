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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.texupdate.tcgcollection.R

@Composable
fun LauncherScreen(
    onOpenCollections: () -> Unit,
    onOpenCollectionCards: () -> Unit,
    onOpenManageCards: () -> Unit,
    onBackToGames: () -> Unit = {}
) {
    Scaffold(containerColor = Color.Transparent) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
            Image(painterResource(R.drawable.yugioh_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)))
            Column(
                Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    stringResource(R.string.launcher_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(Modifier.height(24.dp))
                LauncherButton(stringResource(R.string.launcher_collections), onOpenCollections)
                LauncherButton(stringResource(R.string.launcher_collection_cards), onOpenCollectionCards)
                LauncherButton(stringResource(R.string.launcher_manage_cards), onOpenManageCards)
                LauncherButton(stringResource(R.string.pokemon_collections_home), onBackToGames)
            }
        }
    }
}

@Composable
private fun LauncherButton(label: String, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().padding(vertical = 6.dp)) { Text(label) }
}
