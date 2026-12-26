package dev.muzhaffar.launcher

import kotlin.math.abs

/** Akhir usapan dari tepi bawah layar. */
enum class GestureEnd { HOME, SWITCHER, OLDER, STAY }

/**
 * Jarak dalam dp, kecepatan dalam dp per detik. up positif ke atas, side positif ke kanan.
 * held: jari sempat berhenti di tengah jalan.
 */
fun gestureEnd(up: Float, side: Float, vUp: Float, vSide: Float, held: Boolean): GestureEnd = when {
    // Lebih mendatar daripada tegak: pindah app, dan hanya ke kanan yang punya tujuan.
    abs(side) > up && abs(side) > 24 -> if (side > 80 || side > 0 && vSide > 500) GestureEnd.OLDER else GestureEnd.STAY
    vUp < -200 -> GestureEnd.STAY
    held && vUp < 1200 -> GestureEnd.SWITCHER
    up > 90 || up > 20 && vUp > 400 -> GestureEnd.HOME
    else -> GestureEnd.STAY
}
