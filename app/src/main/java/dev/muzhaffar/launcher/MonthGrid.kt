package dev.muzhaffar.launcher

import java.time.YearMonth

/** Kotak kalender satu bulan, minggu mulai Senin. null = kotak sebelum tanggal 1. */
fun monthCells(month: YearMonth): List<Int?> {
    val lead = month.atDay(1).dayOfWeek.value - 1
    return List(lead) { null } + (1..month.lengthOfMonth()).toList()
}
