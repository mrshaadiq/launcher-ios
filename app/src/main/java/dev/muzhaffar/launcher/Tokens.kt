package dev.muzhaffar.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface

/** Satu sumber gaya, sama dengan design system di Figma (docs/design-system.md). */
object Tokens {
    val BLUE = Color.rgb(0, 136, 255)
    val RED = Color.rgb(255, 56, 60)
    val GREEN = Color.rgb(52, 199, 89)
    val ORANGE = Color.rgb(255, 141, 40)
    val YELLOW = Color.rgb(255, 204, 0)
    val INDIGO = Color.rgb(97, 85, 245)

    /** Alpha putih untuk kaca: bening 14%, sedang 24%, pekat 40%. */
    const val GLASS_CLEAR = 36
    const val GLASS_MEDIUM = 61
    const val GLASS_SOLID = 102

    const val ICON = 64
    const val RADIUS_CARD = 30
    const val RADIUS_DOCK = 38

    fun semibold(context: Context): Typeface = Typeface.create(context.resources.getFont(R.font.inter), 600, false)
}
