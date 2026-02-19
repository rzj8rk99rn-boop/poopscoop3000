package de.schubladen.drawerdb.model

/**
 * Mapping von Schubladen (cols×rows) auf WLED-LED-Index.
 *
 * Vorgabe laut Nutzer:
 * - pro Schrank: LED-Matrix hat immer **1 Spalte mehr** als Schubladen (Boundary-LEDs links/rechts)
 * - Verdrahtung: **vertikale Serpentine** (spaltenweise hoch/runter)
 * - Start-LED:
 *   - Schrank A: unten rechts
 *   - Schrank B: unten links
 *   - Schrank C: unten links
 *
 * Drawer (row, col) bekommt 2 LEDs:
 * - links  = LED-Spalte (col-1)
 * - rechts = LED-Spalte (col)
 */
data class LedMapping(
    // Offsets der 3 Schränke innerhalb der langen Kette (WLED sieht alles als eine Kette ab LED 0)
    // Default passend zu:
    // A: 12x8 = 96 LEDs  -> OffsetA=0
    // B: 11x8 = 88 LEDs  -> OffsetB=96
    // C: 11x16=176 LEDs  -> OffsetC=184
    val offsetA: Int = 0,
    val offsetB: Int = 96,
    val offsetC: Int = 184,

    // Startspalte (true=Start rechts, false=Start links)
    val startRightA: Boolean = true,
    val startRightB: Boolean = false,
    val startRightC: Boolean = false,

    // Feintuning falls Verdrahtung/Koordinaten anders sind
    val reverseRows: Boolean = false,   // dreht oben/unten
    val reverseCols: Boolean = false,   // dreht links/rechts (LED-Spalten)
    val serpentine: Boolean = true      // vertikale Serpentine (jede 2. Spalte umgedreht)
) {
    fun indicesForDrawer(cabinet: CabinetSpec, row: Int, col: Int): Pair<Int, Int> {
        // LED-Matrix: eine Spalte mehr als Schubladen, gleiche Zeilenanzahl
        val ledCols = cabinet.cols + 1
        val ledRows = cabinet.rows

        // Drawer -> Boundary-LED-Spalten
        var leftLedCol = (col - 1).coerceIn(0, ledCols - 1)
        var rightLedCol = col.coerceIn(0, ledCols - 1)

        // Row 1 ist oben in der UI -> y = 0 oben
        var y = (row - 1).coerceIn(0, ledRows - 1)

        if (reverseRows) y = (ledRows - 1 - y)
        if (reverseCols) {
            leftLedCol = (ledCols - 1 - leftLedCol)
            rightLedCol = (ledCols - 1 - rightLedCol)
        }

        val startRight = when (cabinet) {
            CabinetSpec.A -> startRightA
            CabinetSpec.B -> startRightB
            CabinetSpec.C -> startRightC
        }

        val offset = when (cabinet) {
            CabinetSpec.A -> offsetA
            CabinetSpec.B -> offsetB
            CabinetSpec.C -> offsetC
        }

        val leftIdx = indexInMatrix(offset, ledCols, ledRows, startRight, leftLedCol, y)
        val rightIdx = indexInMatrix(offset, ledCols, ledRows, startRight, rightLedCol, y)

        return leftIdx to rightIdx
    }

    private fun indexInMatrix(
        offset: Int,
        ledCols: Int,
        ledRows: Int,
        startRight: Boolean,
        ledColLeftToRight: Int,
        yTopToBottom: Int
    ): Int {
        // Traversal-Spaltenindex: 0 ist Startspalte (links oder rechts)
        val traversalCol = if (startRight) (ledCols - 1 - ledColLeftToRight) else ledColLeftToRight
        val base = offset + traversalCol * ledRows

        val within = if (!serpentine) {
            // ohne Serpentine: immer bottom->top (Start ist unten)
            (ledRows - 1 - yTopToBottom)
        } else {
            // vertikale Serpentine:
            // traversalCol 0: bottom->top (Start unten), traversalCol 1: top->bottom, usw.
            if (traversalCol % 2 == 0) (ledRows - 1 - yTopToBottom) else yTopToBottom
        }

        return base + within
    }
}
