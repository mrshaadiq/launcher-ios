package dev.muzhaffar.launcher

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings

/** Yang perlu dinyalakan pengguna sekali di awal supaya semua fitur Beranda jalan. */
object Setup {
    fun isHome(context: Context): Boolean =
        context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)

    fun accessOn(context: Context) = listens(context, PanelService::class.java, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)

    /** Lewat Shizuku atau aksesibilitas, salah satu cukup. */
    fun panelOn(context: Context) = Panel.active || accessOn(context)
    fun notifOn(context: Context) = listens(context, NotifService::class.java, "enabled_notification_listeners")

    /** Izin mengubah setelan sistem tidak wajib, jadi tidak dihitung. */
    fun complete(context: Context) = isHome(context) && panelOn(context) && notifOn(context)

    fun listens(context: Context, service: Class<*>, key: String): Boolean {
        val me = ComponentName(context, service)
        return Settings.Secure.getString(context.contentResolver, key).orEmpty().split(':')
            .any { ComponentName.unflattenFromString(it) == me }
    }

    fun intent(context: Context): Intent =
        Intent(context, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, SettingPage.SETUP.name)

    /** Layar aksesibilitas Android dengan baris Beranda disorot, di HP yang mendukungnya. */
    fun accessibility(context: Context): Intent {
        val me = ComponentName(context, PanelService::class.java).flattenToString()
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .putExtra(":settings:fragment_args_key", me)
            .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", me) })
    }

    /** Langsung ke halaman izin notifikasi milik Beranda. */
    fun notifications(context: Context): Intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(context, NotifService::class.java).flattenToString())
}
