package com.texupdate.tcgcollection.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val description: String?,
    @ColumnInfo(name = "total_cards") val totalCards: Int,
    val serie: Int,
    @ColumnInfo(name = "folder_name") val folderName: String,
    val notes: String
)

@Entity(
    tableName = "cards",
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collection_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("collection_id")]
)
data class CardEntity(
    @PrimaryKey val id: Int,
    @ColumnInfo(name = "collection_id") val collectionId: Int,
    @ColumnInfo(name = "collection_number") val collectionNumber: Int,
    val name: String,
    @ColumnInfo(name = "tipo_origem") val tipoOrigem: String,
    val quantity: Int,
    val language: String,
    @ColumnInfo(name = "image_path") val imagePath: String?,
    val rarity: String?,
    @ColumnInfo(name = "set_name") val setName: String?,
    @ColumnInfo(name = "card_number") val cardNumber: String?,
    @ColumnInfo(name = "card_type") val cardType: String?,
    val condition: String?,
    val notes: String?,
    @ColumnInfo(name = "purchase_price") val purchasePrice: Double?,
    @ColumnInfo(name = "current_value") val currentValue: Double?
)

@Entity(tableName = "pokemon_sets")
data class PokemonSetEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "release_date") val releaseDate: String,
    val series: String?,
    @ColumnInfo(name = "total_cards") val totalCards: Int,
    @ColumnInfo(name = "logo_url") val logoUrl: String?
)

@Entity(
    tableName = "pokemon_cards",
    foreignKeys = [ForeignKey(entity = PokemonSetEntity::class, parentColumns = ["id"],
        childColumns = ["set_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("set_id")]
)
data class PokemonCardEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "set_id") val setId: String,
    @ColumnInfo(name = "local_id") val localId: String,
    val name: String,
    @ColumnInfo(name = "image_url") val imageUrl: String?,
    val position: Int,
    val quantity: Int,
    val notes: String,
    @ColumnInfo(name = "purchase_price") val purchasePrice: Double? = null,
    @ColumnInfo(name = "current_value") val currentValue: Double? = null
)
