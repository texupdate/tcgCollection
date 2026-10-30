package com.texupdate.tcgcollection.data

import androidx.room.ColumnInfo

/**
 * Projecao somente-leitura de uma colecao com agregados calculados no SQLite.
 *
 * Regras (mesmas da versao web em static/book.js):
 * - cardCount: cartas cadastradas na colecao (linhas em `cards`).
 * - ownedCount: cartas distintas com quantity > 0.
 * - completionPercent: ownedCount / cardCount * 100 (0.0 se colecao vazia).
 * - totalQuantity: soma de quantity (copias fisicas).
 * - totalCards: total DECLARADO da colecao (`collections.total_cards`); pode
 *   diferir de cardCount quando nem todas as cartas foram cadastradas.
 * - folderName: pasta logica (equivalente a "tag" de agrupamento; o schema nao
 *   possui campo "tag" separado). serie tambem pode ser usada como agrupador.
 */
data class CollectionSummary(
    val id: Int,
    val name: String,
    val description: String?,
    val serie: Int,
    @ColumnInfo(name = "folderName") val folderName: String,
    @ColumnInfo(name = "totalCards") val totalCards: Int,
    @ColumnInfo(name = "cardCount") val cardCount: Int,
    @ColumnInfo(name = "ownedCount") val ownedCount: Int,
    @ColumnInfo(name = "totalQuantity") val totalQuantity: Int,
    @ColumnInfo(name = "completionPercent") val completionPercent: Double
)
