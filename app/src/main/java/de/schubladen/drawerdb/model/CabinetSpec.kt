package de.schubladen.drawerdb.model

enum class CabinetSpec(val id: String, val cols: Int, val rows: Int) {
    A("A", cols = 11, rows = 8),
    B("B", cols = 10, rows = 8),
    C("C", cols = 10, rows = 16);

    companion object {
        fun fromId(id: String): CabinetSpec =
            entries.firstOrNull { it.id == id } ?: A
    }
}
