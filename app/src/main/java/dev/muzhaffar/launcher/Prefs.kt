package dev.muzhaffar.launcher

import android.content.Context
import android.content.SharedPreferences

/** Pengaturan launcher. Disimpan di SharedPreferences privat aplikasi. */
object Prefs {
    private const val FILE = "beranda"
    const val PANEL_ENABLED = "panel_enabled"

    const val GLASS_TINT = "glass_tint"
    const val LOCK_ENABLED = "lock_enabled"

    /** Kepekatan kaca dalam persen, 0 (bening) sampai 60 (pekat). */
    fun glassTint(context: Context): Int = get(context).getInt(GLASS_TINT, 16)

    fun lockEnabled(context: Context): Boolean = get(context).getBoolean(LOCK_ENABLED, true)

    const val SWITCHER_ENABLED = "switcher_enabled"

    /** Pemindah aplikasi gaya iOS, menggantikan tampilan recents bawaan. */
    fun switcherEnabled(context: Context): Boolean = get(context).getBoolean(SWITCHER_ENABLED, true)

    /** Halaman penyiapan sudah pernah dibuka otomatis; setelah itu hanya lewat Pengaturan. */
    const val SETUP_SEEN = "setup_seen"

    const val APPEARANCE = "appearance"

    /** 0 = ikut sistem, 1 = terang, 2 = gelap. */
    fun appearance(context: Context): Int = get(context).getInt(APPEARANCE, 0)

    fun get(context: Context): SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun panelEnabled(context: Context): Boolean = get(context).getBoolean(PANEL_ENABLED, true)

    fun setPanelEnabled(context: Context, enabled: Boolean) {
        get(context).edit().putBoolean(PANEL_ENABLED, enabled).apply()
    }
}
