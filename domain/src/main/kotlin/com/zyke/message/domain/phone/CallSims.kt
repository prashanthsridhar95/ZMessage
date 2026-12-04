package com.zyke.message.domain.phone

/**
 * A SIM that can place a call: [id] is opaque (the phone's own account handle, spelled by `data/phone`), [label] is what the phone calls it
 * (usually the carrier, "Jio", "Airtel") and [slot] its place in the phone's list, from 0. Listing SIMs needs READ_PHONE_STATE; without it
 * there is no list and every call goes out on the phone's own choice.
 */
data class CallSim(val id: String, val label: String, val slot: Int)

/** The rules for choosing the SIM a call goes out on, kept pure so they are tested. */
object CallSims {
    const val PHONE_CHOICE = "Phone's choice"

    /** The SIM the person chose for calls when it is still in the phone; null when none was chosen or it was taken out. */
    fun chosen(sims: List<CallSim>, preferred: String?): CallSim? = preferred?.let { id -> sims.firstOrNull { it.id == id } }

    /** Two SIMs or more: the keypad shows a Call button for each. */
    fun several(sims: List<CallSim>): Boolean = sims.size >= 2

    /** "SIM 1 · Jio": the slot first, so two SIMs of one carrier still read apart. */
    fun name(sim: CallSim): String {
        val slot = "SIM ${sim.slot + 1}"
        val label = sim.label.trim()
        return if (label.isEmpty() || label.equals(slot, ignoreCase = true)) slot else "$slot · $label"
    }

    /** The short label of a keypad button: the carrier when the phone names it, else "SIM 2". */
    fun short(sim: CallSim): String = sim.label.trim().ifEmpty { "SIM ${sim.slot + 1}" }
}
