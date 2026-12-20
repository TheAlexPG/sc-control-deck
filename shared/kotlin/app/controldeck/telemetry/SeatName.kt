package app.controldeck.telemetry

import app.controldeck.model.Ship
import app.controldeck.model.ShipKind

/**
 * For some vehicles the game names the seat but sends no vehicle data at all: a Tumbril Cyclone in
 * 5.0.205 is one. The seat id starts with the class name, such as "TMBL_Cyclone_SCItem_Seat_Driver_1234567890",
 * which is enough to know what the player is sitting in. Nothing else about the vehicle is known then.
 */
object SeatName {
    private val makers = mapOf(
        "RSI" to "RSI", "AEGS" to "Aegis", "ANVL" to "Anvil", "DRAK" to "Drake", "ORIG" to "Origin", "CRUS" to "Crusader",
        "MISC" to "MISC", "MRAI" to "Mirai", "ARGO" to "Argo", "CNOU" to "C.O.", "XIAN" to "Aopoa", "XNAA" to "Aopoa",
        "GAMA" to "Gatac", "ESPR" to "Esperia", "VNCL" to "Vanduul", "BANU" to "Banu", "GRIN" to "Greycat", "TMBL" to "Tumbril",
        "KRIG" to "Kruger",
    )
    private val groundOnly = setOf("TMBL", "GRIN")

    /** Null for a seat that is not in a known maker's vehicle, such as a chair in a bar. */
    fun vehicle(seat: String): Ship? {
        val className = seat.substringBefore("_SCItem", "").ifEmpty { return null }
        val prefix = className.substringBefore('_').uppercase()
        val maker = makers[prefix] ?: return null
        val model = className.substringAfter('_', "").replace('_', ' ')
        return Ship(
            name = "$maker $model".trim(),
            className = className,
            manufacturer = "",
            kind = if (prefix in groundOnly) ShipKind.Ground else ShipKind.Unknown,
            reported = false,
        )
    }
}
