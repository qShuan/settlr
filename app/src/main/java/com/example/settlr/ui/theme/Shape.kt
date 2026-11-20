package com.example.settlr.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** Corner radii shared by every screen, taken from the add-expense design. */
object SettlrShapes {
    /** Top-level section cards. */
    val Card = RoundedCornerShape(24.dp)

    /** Rows and tiles nested inside a card. */
    val Tile = RoundedCornerShape(16.dp)

    /** Text inputs and small containers. */
    val Input = RoundedCornerShape(12.dp)

    /** Buttons, chips and badges. */
    val Pill = CircleShape
}
