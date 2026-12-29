package com.texupdate.tcgcollection.data

import java.math.BigDecimal
import java.math.RoundingMode

/** Keep preserva; Set(null) limpa explicitamente. Valores sao por unidade, em BRL. */
sealed class MoneyUpdate {
    object Keep : MoneyUpdate()
    data class Set(val value: String?) : MoneyUpdate()
}

data class ManualTotal(val totalValue: BigDecimal, val unpricedQuantity: Long)

internal fun normalizeMoney(update: MoneyUpdate): Double? {
    if (update is MoneyUpdate.Keep) return null
    val raw = (update as MoneyUpdate.Set).value ?: return null
    val normalized = raw.trim().replace(',', '.')
    require(normalized.length <= 64 && normalized.matches(
        Regex("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]{1,2})?")))
    val value = try {
        BigDecimal(normalized)
    } catch (e: NumberFormatException) {
        throw IllegalArgumentException("Valor monetario invalido", e)
    }
    require(value.scale() in -12..12 && value >= BigDecimal.ZERO && value <= BigDecimal("999999999.99"))
    return value.setScale(2, RoundingMode.HALF_UP).toDouble()
}

internal fun manualTotal(rows: Iterable<Pair<Int, Double?>>): ManualTotal {
    var total = BigDecimal.ZERO.setScale(2)
    var missing = 0L
    for ((quantity, value) in rows) {
        if (value == null) missing += quantity.toLong()
        else total = total.add(BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP)
            .multiply(BigDecimal.valueOf(quantity.toLong())))
    }
    return ManualTotal(total, missing)
}
