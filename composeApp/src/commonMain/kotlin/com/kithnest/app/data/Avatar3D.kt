package com.kithnest.app.data

/**
 * The choices that make up a 3D avatar. Stored as a short text like "1|f|2|long|3|ranger_b|0|1|0".
 * Models are the free Quaternius CC0 character packs, pre-processed into androidApp/src/main/assets/avatar.
 */
data class Avatar3D(
    val body: String = "f",          // "m" or "f"
    val skin: Int = 1,               // index into SkinTones
    val hair: String = "long",       // key in HairStyles, or "none"
    val hairColor: Int = 1,          // index into HairColors
    val outfit: String = "peasant_a",
    val hood: Boolean = false,
    val shoulders: Boolean = false,
    val beard: Boolean = false,
) {
    fun encode(): String = listOf(
        "1", body, skin, hair, hairColor, outfit, hood.bit(), shoulders.bit(), beard.bit(),
    ).joinToString("|")

    /** The model files to show, each with which colour to tint it. */
    fun parts(): List<String> = buildList {
        add("${body}_head")
        add("${body}_outfit_$outfit")
        if (hair != "none" && !hood) add("${body}_hair_$hair")
        if (hood) add("${body}_hood")
        if (shoulders) add("${body}_pauldrons")
        if (beard && body == "m") add("m_hair_beard")
    }

    companion object {
        fun decode(text: String?): Avatar3D? {
            val p = text?.split("|") ?: return null
            if (p.size < 9 || p[0] != "1") return null
            return runCatching {
                Avatar3D(p[1], p[2].toInt(), p[3], p[4].toInt(), p[5], p[6] == "1", p[7] == "1", p[8] == "1")
            }.getOrNull()
        }

        val Bodies = listOf("f" to "Female", "m" to "Male")

        /** Multiplied over a light skin texture. sRGB 0..1. */
        val SkinTones = listOf(
            floatArrayOf(1.00f, 1.00f, 1.00f),
            floatArrayOf(0.95f, 0.86f, 0.78f),
            floatArrayOf(0.84f, 0.68f, 0.56f),
            floatArrayOf(0.66f, 0.48f, 0.36f),
            floatArrayOf(0.46f, 0.32f, 0.24f),
        )

        val HairStyles = listOf(
            "none" to "None", "buzzed" to "Buzzed", "buzzed_soft" to "Short", "parted" to "Parted",
            "long" to "Long", "buns" to "Buns",
        )

        /** Multiplied over a light grey hair texture. sRGB 0..1. */
        val HairColors = listOf(
            floatArrayOf(0.12f, 0.09f, 0.07f), // black
            floatArrayOf(0.35f, 0.22f, 0.13f), // brown
            floatArrayOf(0.62f, 0.42f, 0.24f), // light brown
            floatArrayOf(0.95f, 0.80f, 0.52f), // blonde
            floatArrayOf(0.72f, 0.30f, 0.14f), // ginger
            floatArrayOf(0.80f, 0.80f, 0.80f), // grey
        )

        val Outfits = listOf(
            "peasant_a" to "Casual", "peasant_b" to "Casual 2", "ranger_a" to "Ranger", "ranger_b" to "Ranger 2",
        )
    }
}

private fun Boolean.bit() = if (this) "1" else "0"

/** Lets the platform hand back a picture of the 3D avatar as it looks right now. */
class Avatar3DController {
    var snapshot: (() -> ByteArray?)? = null
}

/** Draws a 3D avatar. Supplied by the platform (Android uses Filament). */
interface Avatar3DRenderer {
    @androidx.compose.runtime.Composable
    fun View(spec: Avatar3D, controller: Avatar3DController, modifier: androidx.compose.ui.Modifier)
}
