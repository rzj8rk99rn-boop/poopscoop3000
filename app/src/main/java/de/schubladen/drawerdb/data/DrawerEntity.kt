package de.schubladen.drawerdb.data

import androidx.room.Entity

@Entity(
    tableName = "drawers",
    primaryKeys = ["cabinet", "row", "col"]
)
data class DrawerEntity(
    val cabinet: String,
    val row: Int,
    val col: Int,
    val content: String = "",
    val notes: String = "",
    val tags: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)
