package com.texupdate.tcgcollection.data

data class PokemonSetSummary(
    val id: String,
    val name: String,
    val releaseDate: String,
    val totalCards: Int,
    val cardsCount: Int,
    val ownedCards: Int
)
