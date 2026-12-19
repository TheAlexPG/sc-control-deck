package app.controldeck.ui

import app.controldeck.text.Strings

object ActionNames {
    private val preferred = listOf(
        "v_toggle_landing_system", "v_lights", "v_toggle_qdrive_engagement", "v_master_mode_cycle",
        "v_atc_request", "v_flightready", "v_invoke_ping",
    )
    private val shutdown = setOf("v_power_toggle", "v_power_set_off", "v_power_set_thrusters_off", "v_ifcs_core_off")

    fun label(id: String, strings: Strings): String = strings.action(id)
        ?: id.removePrefix("v_").replace('_', ' ').trim().replaceFirstChar { it.uppercase() }

    fun category(raw: String, strings: Strings): String = strings.category(raw)
        ?: raw.ifBlank { strings.otherActions }.replace('_', ' ').replaceFirstChar { it.uppercase() }

    fun needsConfirmation(id: String): Boolean =
        id in shutdown || "self_destruct" in id || "eject" in id || "emergency_exit" in id

    fun defaultPins(ids: List<String>): List<String> = preferred.filter { it in ids }
}
