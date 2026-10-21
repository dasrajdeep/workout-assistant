package com.fiber.myworkout.data

import com.google.gson.annotations.SerializedName

data class EquipmentConfig(
    @SerializedName("hasResistanceBands") val hasResistanceBands: Boolean = true,
    @SerializedName("hasBaseBar") val hasBaseBar: Boolean = true,
    @SerializedName("hasBaseBlocks") val hasBaseBlocks: Boolean = true
) {
    fun toEquipmentDescription(): String {
        val list = mutableListOf<String>()
        if (hasResistanceBands) list.add("Resistance Bands")
        if (hasBaseBar) list.add("Base Bar (overhead pull-up bar and dip station)")
        if (hasBaseBlocks) list.add("Base Blocks (compact low elevation blocks / yoga blocks used for hands elevation in push-ups, deficits, or foot elevation)")
        return if (list.isEmpty()) {
            "Pure Bodyweight (Floor & Wall only, no equipment)"
        } else {
            list.joinToString(", ")
        }
    }
}
