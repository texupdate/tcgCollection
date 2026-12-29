package com.texupdate.tcgcollection.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.viewmodel.compose.viewModel
import com.texupdate.tcgcollection.data.MoneyUpdate
import com.texupdate.tcgcollection.data.SeedRepository
import com.texupdate.tcgcollection.data.TcgDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

@Composable
internal fun uiRepository(): SeedRepository {
    val context = LocalContext.current.applicationContext
    return remember(context) { SeedRepository(TcgDatabase.getInstance(context).tcgDao()) }
}

internal fun formatUnit(value: Double?): String = value?.let {
    NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(it)
} ?: "Não informado"

@Composable
internal fun ManualTotalText(game: String, collectionId: String? = null, color: Color = Color.Unspecified) {
    val repository = uiRepository()
    val vm: MainViewModel = viewModel()
    val seedStatus by vm.seedStatus.collectAsState()
    var label by remember(game, collectionId) { mutableStateOf("Carregando…") }
    LaunchedEffect(game, collectionId, seedStatus) {
        label = when (seedStatus) {
            SeedLoadStatus.LOADING -> "Carregando…"
            SeedLoadStatus.ERROR -> "Indisponível"
            SeedLoadStatus.READY -> "Carregando…"
        }
        if (seedStatus == SeedLoadStatus.READY) {
            try {
                val flow = when {
                    game == "yugioh" && collectionId != null -> repository.observeYugiohCollectionTotal(collectionId.toInt())
                    game == "yugioh" -> repository.observeYugiohTotal()
                    collectionId != null -> repository.observePokemonSetTotal(collectionId)
                    else -> repository.observePokemonTotal()
                }
                flow.collect { total ->
                    val amount = NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(total.totalValue)
                    label = amount + if (total.unpricedQuantity > 0) " (${total.unpricedQuantity} sem valor atual)" else ""
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                label = "Indisponível"
            }
        }
    }
    Text("Total conhecido: $label", color = color)
}

private fun editValue(value: Double?): String =
    value?.let {
        if (it.isFinite()) BigDecimal.valueOf(it).setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',')
        else it.toString()
    } ?: ""

internal fun parseValue(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    require(trimmed.matches(Regex("\\d{1,9}([,.]\\d{1,12})?"))) {
        "Informe valor de 0 a 999999999,99."
    }
    val value = BigDecimal(trimmed.replace(',', '.'))
    require(value <= BigDecimal("999999999.99")) { "O valor máximo é 999999999,99." }
    return value.setScale(2, RoundingMode.HALF_UP).toPlainString()
}

@Composable
internal fun ManualValuesDialog(
    id: String,
    name: String,
    purchasePrice: Double?,
    currentValue: Double?,
    onDismiss: () -> Unit,
    onSave: suspend (MoneyUpdate, MoneyUpdate) -> Unit
) {
    val initialPurchase = remember(id) { editValue(purchasePrice) }
    val initialCurrent = remember(id) { editValue(currentValue) }
    var purchase by rememberSaveable(id) { mutableStateOf(editValue(purchasePrice)) }
    var current by rememberSaveable(id) { mutableStateOf(editValue(currentValue)) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var saving by remember(id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Valores manuais — $name") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Valores unitários compartilhados por todas as cópias. Deixe vazio para não informar.")
                OutlinedTextField(
                    value = purchase, onValueChange = { purchase = it },
                    label = { Text("Compra por unidade (R$)") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = current, onValueChange = { current = it },
                    label = { Text("Valor atual por unidade (R$)") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                scope.launch {
                    try {
                        val purchaseUpdate = if (purchase == initialPurchase) MoneyUpdate.Keep else MoneyUpdate.Set(parseValue(purchase))
                        val currentUpdate = if (current == initialCurrent) MoneyUpdate.Keep else MoneyUpdate.Set(parseValue(current))
                        saving = true
                        error = null
                        if (purchaseUpdate != MoneyUpdate.Keep || currentUpdate != MoneyUpdate.Keep) {
                            onSave(purchaseUpdate, currentUpdate)
                        }
                        onDismiss()
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (exception: Exception) {
                        error = exception.message ?: "Não foi possível salvar. Tente novamente."
                    } finally {
                        saving = false
                    }
                }
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Cancelar") } }
    )
}
