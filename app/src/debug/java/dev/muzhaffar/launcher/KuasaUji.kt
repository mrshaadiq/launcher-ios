package dev.muzhaffar.launcher

import android.os.Binder

/** Menjalankan KuasaService sebagai shell tanpa Shizuku, untuk menguji pengamannya lewat adb (app_process). */
object KuasaUji {
    @JvmStatic
    fun main(args: Array<String>) {
        KuasaService().hold(Binder(), TakeoverFlags.EXPAND, TakeoverFlags.QUICK_SETTINGS)
        println("ditahan")
        Thread.sleep(60_000)
    }
}
