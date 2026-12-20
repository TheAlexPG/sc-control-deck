package app.controldeck.model

/**
 * The game action that switches each system, so a tile can be pressed as well as read. Show a tile
 * as pressable only when the game lists that action. The game offers on and off only: there is no
 * action, and no telemetry, for how much power a component gets.
 */
object SystemActions {
    private val toggles = mapOf(
        SystemId.PowerPlant to "v_power_toggle",
        SystemId.Engines to "v_power_toggle_thrusters",
        SystemId.Weapons to "v_power_toggle_weapons",
        SystemId.ShieldGenerators to "v_power_toggle_shields",
        SystemId.Coupled to "v_ifcs_vector_decoupling_toggle",
        SystemId.GSafe to "v_ifcs_toggle_gforce_safety",
        SystemId.Esp to "v_ifcs_toggle_esp",
        SystemId.GravityCompensation to "v_ifcs_gravity_compensation_toggle",
        SystemId.WindCompensation to "v_ifcs_wind_compensation_toggle",
        SystemId.SpeedLimiter to "v_ifcs_speed_limiter_toggle",
        SystemId.ProximityAssist to "v_ifcs_proximity_assist_toggle",
        SystemId.Stability to "v_ifcs_stability_toggle",
    )

    fun toggleFor(system: SystemId, offered: List<DeckAction>): DeckAction? =
        toggles[system]?.let { id -> offered.firstOrNull { it.id == id } }
}
