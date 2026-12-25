package dev.muzhaffar.launcher

import android.content.Context
import android.content.SharedPreferences

/** Pengaturan launcher. Disimpan di SharedPreferences privat aplikasi. */
object Prefs {
    private const val FILE = "beranda"
    const val PANEL_ENABLED = "panel_enabled"

    fun get(context: Context): SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun panelEnabled(context: Context): Boolean = get(context).getBoolean(PANEL_ENABLED, true)

    fun setPanelEnabled(context: Context, enabled: Boolean) {
        get(context).edit().putBoolean(PANEL_ENABLED, enabled).apply()
    }
}
